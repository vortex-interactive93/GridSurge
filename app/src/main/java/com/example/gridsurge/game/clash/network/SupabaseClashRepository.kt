package com.example.gridsurge.game.clash.network

import android.util.Log
import com.example.gridsurge.game.clash.network.model.LiveCombatPacket
import com.example.gridsurge.game.clash.network.model.MatchFindResponse
import com.example.gridsurge.network.SupabaseClientProvider
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.realtime.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import org.json.JSONObject

class SupabaseClashRepository(
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
) {
    private val tag = "CLASH_TELEMETRY"
    private var combatChannel: RealtimeChannel? = null
    private var packetCollectorJob: Job? = null
    private var statusCollectorJob: Job? = null
    private var emoteCollectorJob: Job? = null
    private var handshakeCollectorJob: Job? = null
    private var opponentWatchdogJob: Job? = null
    private var heartbeatSenderJob: Job? = null

    @Volatile private var isChannelReady = false
    @Volatile private var currentLocalUserId = ""
    @Volatile private var pendingMovePacket: JsonObject? = null
    @Volatile private var pendingHandshakePacket: JsonObject? = null
    @Volatile private var lastRemoteActivityMs = 0L
    @Volatile private var hasReceivedRemoteSignal = false
    @Volatile private var hasReportedOpponentDrop = false

    var onRemoteCombatReceived: ((LiveCombatPacket) -> Unit)? = null
    var onRemoteEmoteReceived: ((emoteId: String) -> Unit)? = null
    var onRemoteHandshakeReceived: ((avatarKey: String, equippedBadgesStr: String) -> Unit)? = null
    var onOpponentDropped: (() -> Unit)? = null

    /**
     * Polls Supabase matchmaking procedure and pre-warms the WebSocket transport.
     */
    suspend fun findMatch(
        userId: String,
        callsign: String,
        currentMmr: Int,
        avatarKey: String = "avatar_caucasian_male",
        equippedBadges: String = "",
        onSearching: (searchWindow: Int, elapsedSec: Int) -> Unit
    ): MatchFindResponse = withContext(Dispatchers.IO) {
        var elapsedSec = 0
        var searchWindow = 60

        val cleanUserId = userId.ifBlank { "OPERATOR_${System.currentTimeMillis() % 10000}" }
        val cleanCallsign = callsign.ifBlank { "OPERATOR" }

        // Pre-warm WebSocket transport during queue search
        scope.launch(Dispatchers.IO) {
            try {
                Log.d(tag, ">>> Pre-warming Realtime WebSocket transport...")
                SupabaseClientProvider.client.realtime.connect()
            } catch (e: Throwable) {
                Log.w(tag, "Realtime pre-warm warning: ${e.message}")
            }
        }

        Log.d(tag, ">>> Match search: user=$cleanUserId, callsign=$cleanCallsign, mmr=$currentMmr, avatar=$avatarKey")

        try {
            while (isActive) {
                val rawData = SupabaseClientProvider.client.postgrest.rpc(
                    function = "find_or_create_clash_match",
                    parameters = buildJsonObject {
                        put("p_player_id", cleanUserId)
                        put("p_callsign", cleanCallsign)
                        put("p_mmr", currentMmr)
                        put("p_search_window", searchWindow)
                    }
                ).data

                val json = JSONObject(rawData)
                val status = json.optString("status")

                if (status == "MATCH_FOUND") {
                    val roomId = json.optString("room_id")
                    val sharedSeed = json.optLong("shared_seed")
                    val startEpochMs = json.optLong("start_epoch_ms")
                    val serverNowMs = json.optLong("server_now_ms", 0L)
                    if (serverNowMs > 0L) {
                        com.example.gridsurge.game.blitz.WeeklyCycleManager.calibrateServerTime(serverNowMs)
                    }
                    val rivalId = json.optString("rival_id")
                    val rivalCallsign = json.optString("rival_callsign")
                    val rivalMmr = json.optInt("rival_mmr", currentMmr)
                    val rivalAvatarKey = json.optString("rival_avatar_key")
                    val rivalEquippedBadges = json.optString("rival_equipped_badges")

                    Log.d(tag, ">>> MATCH FOUND: room=$roomId, rival=$rivalCallsign, serverNow=$serverNowMs, startEpoch=$startEpochMs")
                    return@withContext MatchFindResponse(
                        status = "MATCH_FOUND",
                        room_id = roomId,
                        shared_seed = sharedSeed,
                        start_epoch_ms = startEpochMs,
                        server_now_ms = serverNowMs,
                        rival_id = rivalId,
                        rival_callsign = rivalCallsign,
                        rival_mmr = rivalMmr,
                        rival_avatar_key = rivalAvatarKey.ifBlank { null },
                        rival_equipped_badges = rivalEquippedBadges.ifBlank { null }
                    )
                }

                withContext(Dispatchers.Main) { onSearching(searchWindow, elapsedSec) }
                delay(1000L)
                elapsedSec += 1
                searchWindow = (60 + (elapsedSec * 6.0).toInt()).coerceAtMost(400)
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable + Dispatchers.IO) {
                cancelQueue(cleanUserId)
            }
            throw e
        }

        withContext(NonCancellable + Dispatchers.IO) {
            cancelQueue(cleanUserId)
        }
        throw CancellationException("Matchmaking search aborted.")
    }

    /**
     * Connects to the room channel using non-blocking subscription and reactive status observing.
     */
    suspend fun joinMatchRoom(roomId: String, userId: String) = withContext(Dispatchers.IO) {
        try {
            currentLocalUserId = userId
            isChannelReady = false
            pendingMovePacket = null
            pendingHandshakePacket = null
            lastRemoteActivityMs = System.currentTimeMillis()
            hasReceivedRemoteSignal = false
            hasReportedOpponentDrop = false

            val realtime = SupabaseClientProvider.client.realtime

            // Clean up previous channel if exists
            combatChannel?.let {
                try { realtime.removeChannel(it) } catch (_: Throwable) {}
            }

            // Connect socket asynchronously (non-blocking)
            realtime.connect()

            val channelName = "clash_room:$roomId"
            Log.d(tag, ">>> Configuring channel: $channelName with broadcast enabled")

            val channel = realtime.channel(channelName) {
                broadcast {
                    receiveOwnBroadcasts = false
                }
            }
            combatChannel = channel

            // Status Observer: Activates broadcast capability as soon as Phoenix ACKs the join
            statusCollectorJob?.cancel()
            statusCollectorJob = scope.launch(Dispatchers.IO) {
                channel.status.collect { status ->
                    Log.d(tag, ">>> Realtime Channel Status -> $status on $channelName")
                    if (status == RealtimeChannel.Status.SUBSCRIBED) {
                        isChannelReady = true
                        Log.d(tag, ">>> Realtime Broadcast channel ACTIVE!")

                        pendingMovePacket?.let { buffered ->
                            pendingMovePacket = null
                            Log.d(tag, ">>> [FLUSHING BUFFERED MOVE]: $buffered")
                            try {
                                channel.broadcast(event = "COMBAT_SYNC", message = buffered)
                            } catch (e: Throwable) {
                                Log.e(tag, "Failed flushing buffered packet: ${e.message}")
                            }
                        }
                        pendingHandshakePacket?.let { bufferedHs ->
                            pendingHandshakePacket = null
                            Log.d(tag, ">>> [FLUSHING BUFFERED HANDSHAKE]: $bufferedHs")
                            try {
                                channel.broadcast(event = "HANDSHAKE_SYNC", message = bufferedHs)
                            } catch (e: Throwable) {
                                Log.e(tag, "Failed flushing buffered handshake: ${e.message}")
                            }
                        }
                    } else {
                        isChannelReady = false
                    }
                }
            }

            // Register all broadcast flows synchronously BEFORE channel.subscribe(...)
            val combatFlow = channel.broadcastFlow<JsonObject>("COMBAT_SYNC")
            val emoteFlow = channel.broadcastFlow<JsonObject>("EMOTE_SYNC")
            val handshakeFlow = channel.broadcastFlow<JsonObject>("HANDSHAKE_SYNC")

            // Inbound Packet Collector (Raw JsonObject)
            packetCollectorJob?.cancel()
            packetCollectorJob = scope.launch(Dispatchers.IO) {
                try {
                    Log.d(tag, ">>> Listening for COMBAT_SYNC broadcasts on $channelName...")
                    combatFlow.collect { rawJson ->
                        Log.d(tag, ">>> [RAW BYTES RECEIVED]: $rawJson")
                        val senderId = rawJson["sender_id"]?.jsonPrimitive?.contentOrNull ?: ""
                        if (senderId == currentLocalUserId) {
                            return@collect
                        }

                        lastRemoteActivityMs = System.currentTimeMillis()
                        hasReceivedRemoteSignal = true

                        if (rawJson["disconnect"]?.jsonPrimitive?.booleanOrNull == true) {
                            if (!hasReportedOpponentDrop) {
                                hasReportedOpponentDrop = true
                                withContext(Dispatchers.Main) {
                                    onOpponentDropped?.invoke()
                                }
                            }
                            return@collect
                        }

                        if (rawJson["heartbeat"]?.jsonPrimitive?.booleanOrNull == true) {
                            return@collect
                        }

                        val score = rawJson["score"]?.jsonPrimitive?.longOrNull ?: 0L
                        val lines = rawJson["lines"]?.jsonPrimitive?.intOrNull ?: 0
                        val combo = rawJson["combo"]?.jsonPrimitive?.intOrNull ?: 0
                        val fever = rawJson["fever"]?.jsonPrimitive?.booleanOrNull ?: false
                        val tko = rawJson["tko"]?.jsonPrimitive?.booleanOrNull ?: false
                        val apm = rawJson["apm"]?.jsonPrimitive?.intOrNull ?: 0
                        val flushes = rawJson["flushes"]?.jsonPrimitive?.intOrNull ?: 0
                        val occ = rawJson["occ"]?.jsonPrimitive?.floatOrNull ?: 0f
                        val mask = rawJson["mask"]?.jsonPrimitive?.longOrNull ?: 0L

                        Log.d(tag, ">>> [PACKET RECEIVED] Sender: $senderId, Score:$score, Lines: $lines, APM:$apm, Flushes:$flushes")
                        withContext(Dispatchers.Main) {
                            onRemoteCombatReceived?.invoke(
                                LiveCombatPacket(senderId, score, lines, combo, fever, tko, apm, flushes, occ, mask)
                            )
                        }
                    }
                } catch (e: CancellationException) {
                    Log.d(tag, ">>> Packet collector closed.")
                } catch (e: Throwable) {
                    Log.e(tag, ">>> [CRITICAL] Packet collector crashed: ${e.message}")
                }
            }

            // Inbound Emote Listener
            emoteCollectorJob?.cancel()
            emoteCollectorJob = scope.launch(Dispatchers.IO) {
                try {
                    emoteFlow.collect { rawJson ->
                        val senderId = rawJson["sender_id"]?.jsonPrimitive?.contentOrNull ?: ""
                        if (senderId == currentLocalUserId) return@collect // Ignore echo
                        lastRemoteActivityMs = System.currentTimeMillis()
                        hasReceivedRemoteSignal = true

                        val emoteId = rawJson["emote_id"]?.jsonPrimitive?.contentOrNull ?: ""
                        if (emoteId.isNotBlank()) {
                            withContext(Dispatchers.Main) {
                                onRemoteEmoteReceived?.invoke(emoteId)
                            }
                        }
                    }
                } catch (_: CancellationException) {
                } catch (e: Throwable) {
                    Log.e(tag, "Emote collector crashed: ${e.message}")
                }
            }

            // Inbound Handshake Listener
            handshakeCollectorJob?.cancel()
            handshakeCollectorJob = scope.launch(Dispatchers.IO) {
                try {
                    handshakeFlow.collect { rawJson ->
                        val senderId = rawJson["sender_id"]?.jsonPrimitive?.contentOrNull ?: ""
                        if (senderId == currentLocalUserId) return@collect // Ignore echo
                        lastRemoteActivityMs = System.currentTimeMillis()
                        hasReceivedRemoteSignal = true

                        val rivalAvatarKey = rawJson["avatar_key"]?.jsonPrimitive?.contentOrNull ?: ""
                        val rivalBadgesStr = rawJson["equipped_badges"]?.jsonPrimitive?.contentOrNull ?: ""

                        if (rivalAvatarKey.isNotBlank()) {
                            Log.d(tag, ">>> [HANDSHAKE RECEIVED] Sender:$senderId, Avatar:$rivalAvatarKey, Badges:$rivalBadgesStr")
                            withContext(Dispatchers.Main) {
                                onRemoteHandshakeReceived?.invoke(rivalAvatarKey, rivalBadgesStr)
                            }
                        }
                    }
                } catch (_: CancellationException) {
                } catch (e: Throwable) {
                    Log.e(tag, "Handshake collector crashed: ${e.message}")
                }
            }

            // Heartbeat / Opponent Drop Watchdog
            opponentWatchdogJob?.cancel()
            opponentWatchdogJob = scope.launch(Dispatchers.IO) {
                try {
                    while (isActive && !hasReportedOpponentDrop) {
                        delay(4000L)
                        val silenceMs = System.currentTimeMillis() - lastRemoteActivityMs
                        if (isChannelReady && hasReceivedRemoteSignal && silenceMs > 18_000L) {
                            hasReportedOpponentDrop = true
                            withContext(Dispatchers.Main) {
                                onOpponentDropped?.invoke()
                            }
                            break
                        }
                    }
                } catch (_: CancellationException) {}
            }

            heartbeatSenderJob?.cancel()
            heartbeatSenderJob = scope.launch(Dispatchers.IO) {
                try {
                    while (isActive && !hasReportedOpponentDrop) {
                        delay(5000L)
                        if (isChannelReady && currentLocalUserId.isNotBlank()) {
                            try {
                                channel.broadcast(
                                    event = "COMBAT_SYNC",
                                    message = buildJsonObject {
                                        put("sender_id", currentLocalUserId)
                                        put("heartbeat", true)
                                    }
                                )
                            } catch (_: Throwable) {}
                        }
                    }
                } catch (_: CancellationException) {}
            }

            // Non-blocking subscribe: never throws 10,000ms timeout!
            Log.d(tag, ">>> Calling channel.subscribe(blockUntilSubscribed = false)...")
            channel.subscribe(blockUntilSubscribed = false)

        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.e(tag, ">>> Error joining Realtime channel: ${e.message}", e)
        }
    }

    /**
     * Broadcasts local player profile handshake over WebSockets.
     */
    fun broadcastHandshake(avatarKey: String, equippedBadgesStr: String) {
        val payload = buildJsonObject {
            put("sender_id", currentLocalUserId)
            put("avatar_key", avatarKey)
            put("equipped_badges", equippedBadgesStr)
        }
        if (!isChannelReady) {
            Log.w(tag, ">>> [HANDSHAKE BUFFERED] Channel not yet SUBSCRIBED. Storing payload.")
            pendingHandshakePacket = payload
            return
        }
        val channel = combatChannel ?: return
        scope.launch(Dispatchers.IO) {
            try {
                channel.broadcast(event = "HANDSHAKE_SYNC", message = payload)
                Log.d(tag, ">>> [HANDSHAKE BROADCAST SENT]: avatar=$avatarKey, badges=$equippedBadgesStr")
            } catch (e: Throwable) {
                Log.w(tag, "Failed sending handshake broadcast: ${e.message}")
            }
        }
    }

    /**
     * Broadcasts local piece drop telemetry over WebSockets.
     */
    fun broadcastMove(
        score: Long,
        lines: Int,
        combo: Int,
        isFever: Boolean,
        isTko: Boolean = false,
        apm: Int = 0,
        flushes: Int = 0,
        boardOccupancy: Float = 0f,
        boardMask: Long = 0L
    ) {
        val channel = combatChannel
        if (channel == null) {
            Log.w(tag, ">>> [BROADCAST ABORTED] combatChannel is null!")
            return
        }

        scope.launch(Dispatchers.IO) {
            try {
                val payload = buildJsonObject {
                    put("sender_id", currentLocalUserId)
                    put("score", score)
                    put("lines", lines)
                    put("combo", combo)
                    put("fever", isFever)
                    put("tko", isTko)
                    put("apm", apm)
                    put("flushes", flushes)
                    put("occ", boardOccupancy)
                    put("mask", boardMask)
                }

                if (!isChannelReady) {
                    Log.w(tag, ">>> [BROADCAST BUFFERED] Channel not yet SUBSCRIBED. Storing score: $score")
                    pendingMovePacket = payload
                    return@launch
                }

                Log.d(tag, ">>> [BROADCASTING MOVE] Sender: $currentLocalUserId, Score:$score, Lines: $lines, TKO:$isTko")
                channel.broadcast(
                    event = "COMBAT_SYNC",
                    message = payload
                )
            } catch (e: Throwable) {
                Log.e(tag, ">>> Broadcast failed: ${e.message}", e)
            }
        }
    }

    /**
     * Broadcasts live emote to the rival device.
     */
    fun broadcastEmote(emoteId: String) {
        val channel = combatChannel ?: return
        scope.launch(Dispatchers.IO) {
            try {
                val payload = buildJsonObject {
                    put("sender_id", currentLocalUserId)
                    put("emote_id", emoteId)
                    put("ts", System.currentTimeMillis())
                }
                channel.broadcast(event = "EMOTE_SYNC", message = payload)
            } catch (e: Throwable) {
                Log.e(tag, "Failed broadcasting emote: ${e.message}")
            }
        }
    }

    suspend fun concludeMatch(
        roomId: String,
        winnerId: String,
        pScore: Long,
        rScore: Long,
        isPlayerA: Boolean = true
    ) = withContext(Dispatchers.IO) {
        try {
            val scoreA = if (isPlayerA) pScore else rScore
            val scoreB = if (isPlayerA) rScore else pScore
            SupabaseClientProvider.client.postgrest.rpc(
                "conclude_clash_match",
                buildJsonObject {
                    put("p_room_id", roomId)
                    put("p_winner_id", winnerId)
                    put("p_player_a_score", scoreA)
                    put("p_player_b_score", scoreB)
                }
            )
            Log.d(tag, ">>> Concluded match $roomId on database.")
        } catch (e: Throwable) {
            Log.e(tag, ">>> Failed concluding match: ${e.message}")
        }
    }

    suspend fun cancelQueue(userId: String) = withContext(Dispatchers.IO) {
        try {
            SupabaseClientProvider.client.postgrest.from("clash_queue").delete {
                filter { eq("user_id", userId) }
            }
        } catch (e: Throwable) {}
    }

    suspend fun disconnectRoom() = withContext(Dispatchers.IO) {
        try {
            val channel = combatChannel
            if (channel != null && isChannelReady && currentLocalUserId.isNotBlank()) {
                try {
                    channel.broadcast(
                        event = "COMBAT_SYNC",
                        message = buildJsonObject {
                            put("sender_id", currentLocalUserId)
                            put("disconnect", true)
                        }
                    )
                } catch (_: Throwable) {}
            }
            isChannelReady = false
            pendingMovePacket = null
            pendingHandshakePacket = null
            statusCollectorJob?.cancel()
            packetCollectorJob?.cancel()
            emoteCollectorJob?.cancel()
            handshakeCollectorJob?.cancel()
            opponentWatchdogJob?.cancel()
            heartbeatSenderJob?.cancel()

            channel?.let {
                SupabaseClientProvider.client.realtime.removeChannel(it)
            }
            combatChannel = null

            Log.d(tag, ">>> Disconnected from Realtime room.")
        } catch (e: Throwable) {
            Log.e(tag, ">>> Error disconnecting room: ${e.message}")
        }
    }
}
