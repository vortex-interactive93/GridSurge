package com.example.gridsurge.ui.friends

import android.graphics.RuntimeShader
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.friends.data.FriendsRepository
import com.example.gridsurge.friends.model.CasualDuelRuleset
import com.example.gridsurge.friends.model.DailySparkDto
import com.example.gridsurge.friends.model.FriendDuelInviteDto
import com.example.gridsurge.friends.model.FriendDuelSessionHolder
import com.example.gridsurge.friends.model.FriendEntry
import com.example.gridsurge.friends.model.FriendRequestItem
import com.example.gridsurge.friends.model.FriendsOverviewState
import com.example.gridsurge.friends.model.HeadToHeadSummary
import com.example.gridsurge.friends.model.PresenceActivityStatus
import com.example.gridsurge.friends.model.TacticalPingType
import com.example.gridsurge.game.clash.model.ClashRankCalculator
import com.example.gridsurge.game.clash.network.ClashProfileDto
import com.example.gridsurge.game.render.shaders.CyberSkinShaders
import com.example.gridsurge.ui.dialogs.CyberAvatarRegistry
import com.example.gridsurge.ui.theme.ChakraPetchFontFamily
import com.example.gridsurge.ui.theme.OrbitronFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SquadCyan = Color(0xFF00E5FF)
private val SquadGold = Color(0xFFFFD600)
private val SquadCrimson = Color(0xFFFF1744)
private val SquadEmerald = Color(0xFF00E676)
private val SquadBackdrop = Color(0xF203060C)

private data class WaitingDuelSession(
    val inviteId: String,
    val rivalProfile: ClashProfileDto
)

@Composable
fun SquadFriendsDialog(
    myUserId: String,
    myCallsign: String,
    myTerminalId: String,
    myMmr: Int,
    myAvatarKey: String,
    myClassicBest: Long = 0L,
    myBlitzBest: Long = 0L,
    myGlitchBest: Long = 0L,
    myClashBest: Long = 0L,
    myEquippedSkinId: String = "glass",
    initialSearchCode: String? = null,
    initialOverview: FriendsOverviewState,
    onOverviewUpdated: (FriendsOverviewState) -> Unit,
    onStarsClaimed: (Int) -> Unit = {},
    onLaunchCasualDuel: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val repository = remember { FriendsRepository() }

    var selectedTab by remember { mutableIntStateOf(if (!initialSearchCode.isNullOrBlank()) 1 else 0) }
    var overview by remember { mutableStateOf(initialOverview) }
    var isRefreshing by remember { mutableStateOf(false) }

    var selectedRuleset by remember { mutableStateOf(CasualDuelRuleset.STANDARD) }
    var showQrDialog by remember { mutableStateOf(false) }
    var inspectedFriend by remember { mutableStateOf<FriendEntry?>(null) }

    var searchQuery by remember { mutableStateOf(initialSearchCode.orEmpty()) }
    var searchResults by remember { mutableStateOf<List<ClashProfileDto>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }
    var sentTargetIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var busyIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var statusNotice by remember { mutableStateOf<String?>(null) }
    var statusNoticeIsSuccess by remember { mutableStateOf(false) }

    var waitingDuel by remember { mutableStateOf<WaitingDuelSession?>(null) }
    var waitSecondsElapsed by remember { mutableIntStateOf(0) }

    suspend fun refreshSquad() {
        isRefreshing = true
        repository.fetchFriendsOverview(myUserId).onSuccess { fresh ->
            overview = fresh
            onOverviewUpdated(fresh)
        }
        isRefreshing = false
    }

    LaunchedEffect(Unit) {
        repository.updatePresenceHeartbeat(
            activityStatus = PresenceActivityStatus.IN_HUB.wireValue,
            equippedSkinId = myEquippedSkinId
        )
        refreshSquad()
    }

    // Live 2.5s auto-sync while Squad dialog is open so new friend requests, accepts & duel invites appear live
    LaunchedEffect(myUserId) {
        while (true) {
            delay(2500L)
            repository.fetchFriendsOverview(myUserId).onSuccess { fresh ->
                val prevIncomingCount = overview.incomingRequests.size + overview.incomingDuelInvites.size
                val nextIncomingCount = fresh.incomingRequests.size + fresh.incomingDuelInvites.size
                if (nextIncomingCount > prevIncomingCount) {
                    SfxManager.playSfx(SfxType.UI_CONFIRM)
                }
                overview = fresh
                onOverviewUpdated(fresh)
            }
        }
    }

    // Quiet refresh whenever switching between MY SQUAD and ADD / REQUESTS tabs
    LaunchedEffect(selectedTab) {
        repository.fetchFriendsOverview(myUserId).onSuccess { fresh ->
            overview = fresh
            onOverviewUpdated(fresh)
        }
    }

    // Live auto-search when typing 2+ chars on ADD / REQUESTS tab (without stealing keyboard until SEARCH pressed)
    LaunchedEffect(selectedTab, searchQuery) {
        if (selectedTab != 1) return@LaunchedEffect
        val clean = searchQuery.trim()
        if (clean.length < 2) return@LaunchedEffect
        delay(350L)
        isSearching = true
        hasSearched = true
        repository.searchOperatives(clean, myUserId)
            .onSuccess { searchResults = it }
            .onFailure { err ->
                statusNoticeIsSuccess = false
                statusNotice = FriendsRepository.sanitizeErrorMessage(err, "Search failed — uplink offline.")
            }
        isSearching = false
    }

    // Active outgoing duel invite polling loop (max 35s)
    LaunchedEffect(waitingDuel?.inviteId) {
        val active = waitingDuel ?: return@LaunchedEffect
        waitSecondsElapsed = 0
        val startMs = System.currentTimeMillis()
        while (waitingDuel?.inviteId == active.inviteId) {
            val elapsedSec = ((System.currentTimeMillis() - startMs) / 1000L).toInt()
            waitSecondsElapsed = elapsedSec
            if (elapsedSec >= 35) {
                repository.updateDuelInviteStatus(active.inviteId, "expired")
                waitingDuel = null
                statusNoticeIsSuccess = false
                statusNotice = "Challenge to ${active.rivalProfile.callsign} timed out."
                break
            }

            val pollResult = repository.pollDuelInviteStatus(active.inviteId, active.rivalProfile)
            val pair = pollResult.getOrNull()
            if (pair != null) {
                val (status, cfg) = pair
                if (status == "accepted" && cfg != null) {
                    waitingDuel = null
                    FriendDuelSessionHolder.stage(cfg)
                    SfxManager.playSfx(SfxType.MODE_LOCK_IN)
                    onLaunchCasualDuel()
                    break
                } else if (status == "declined" || status == "cancelled" || status == "expired") {
                    waitingDuel = null
                    statusNoticeIsSuccess = false
                    statusNotice = "${active.rivalProfile.callsign} ${if (status == "declined") "declined the casual duel." else "unavailable ($status)."}"
                    break
                }
            }
            delay(600L)
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "squadModalLoop")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "squadBorderPulse"
    )
    val nebulaTimeSec by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 62.8318f,
        animationSpec = infiniteRepeatable(
            animation = tween(14000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "squadNebulaTime"
    )
    val nebulaShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(CyberSkinShaders.GLITCH_MODAL_NEBULA_AGSL) }.getOrNull()
        } else null
    }
    val nebulaBrush = remember(nebulaShader) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && nebulaShader != null) {
            ShaderBrush(nebulaShader)
        } else null
    }

    Dialog(
        onDismissRequest = {
            if (waitingDuel == null) onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(SquadBackdrop)
                .safeDrawingPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .widthIn(max = 480.dp)
                    .fillMaxHeight(0.92f)
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val w = size.width
                    val h = size.height
                    val cut = 20.dp.toPx()

                    val framePath = Path().apply {
                        moveTo(cut, 0f)
                        lineTo(w - cut, 0f)
                        lineTo(w, cut)
                        lineTo(w, h - cut)
                        lineTo(w - cut, h)
                        lineTo(cut, h)
                        lineTo(0f, h - cut)
                        lineTo(0f, cut)
                        close()
                    }

                    drawPath(
                        path = framePath,
                        brush = Brush.verticalGradient(
                            colors = listOf(Color(0xFF071624), Color(0xFF050812))
                        )
                    )

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        nebulaShader != null &&
                        nebulaBrush != null &&
                        w > 1f &&
                        h > 1f
                    ) {
                        nebulaShader.setFloatUniform("uResolution", w, h)
                        nebulaShader.setFloatUniform("uTime", nebulaTimeSec)
                        nebulaShader.setFloatUniform("uPrimaryColor", SquadCyan.red, SquadCyan.green, SquadCyan.blue)
                        nebulaShader.setFloatUniform("uSecondaryColor", SquadGold.red, SquadGold.green, SquadGold.blue)
                        clipPath(framePath) {
                            drawRect(brush = nebulaBrush)
                        }
                    }

                    drawPath(
                        path = framePath,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                SquadCyan.copy(alpha = pulseAlpha),
                                SquadGold.copy(alpha = 0.72f),
                                SquadCyan.copy(alpha = pulseAlpha)
                            )
                        ),
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {
                    // Header with operative callsign + copiable Terminal ID
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "SQUAD UPLINK // CASUAL DUEL NET",
                                color = SquadGold,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.3.sp
                            )
                            Text(
                                text = "OPERATIVE SQUAD",
                                color = Color.White,
                                fontSize = 20.sp,
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.1.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(end = 8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(Color(0x660B1829))
                                        .border(1.dp, SquadCyan.copy(alpha = 0.35f), RoundedCornerShape(7.dp))
                                        .clickable {
                                            val shareText = myTerminalId.ifBlank { myCallsign }
                                            clipboard.setText(AnnotatedString(shareText))
                                            Toast.makeText(context, "Copied ID: $shareText", Toast.LENGTH_SHORT).show()
                                        }
                                        .padding(horizontal = 9.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = "$myCallsign • ${myTerminalId.ifBlank { "#GS-LOCAL" }}",
                                        color = SquadCyan,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Text(
                                        text = "COPY",
                                        color = SquadGold,
                                        fontSize = 9.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Black
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(Color(0x33FFD600))
                                        .border(1.dp, SquadGold.copy(alpha = 0.7f), RoundedCornerShape(7.dp))
                                        .clickable {
                                            SfxManager.playSfx(SfxType.UI_CONFIRM)
                                            showQrDialog = true
                                        }
                                        .padding(horizontal = 11.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = "QR / SHARE",
                                        color = SquadGold,
                                        fontSize = 9.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0x660E182B))
                                .border(1.dp, Color(0xFF284266), RoundedCornerShape(8.dp))
                                .clickable {
                                    SfxManager.playBackAction()
                                    onDismiss()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "✕",
                                color = Color(0xFFA9BDD8),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Incoming Casual Duel Invites banner
                    if (overview.incomingDuelInvites.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            overview.incomingDuelInvites.forEach { invite ->
                                IncomingDuelBannerCard(
                                    invite = invite,
                                    isBusy = invite.id in busyIds,
                                    onAccept = {
                                        scope.launch {
                                            busyIds = busyIds + invite.id
                                            repository.acceptDuelInvite(invite).onSuccess { cfg ->
                                                FriendDuelSessionHolder.stage(cfg)
                                                SfxManager.playSfx(SfxType.MODE_LOCK_IN)
                                                onLaunchCasualDuel()
                                            }.onFailure { err ->
                                                statusNoticeIsSuccess = false
                                                statusNotice = FriendsRepository.sanitizeErrorMessage(err, "Invite expired.")
                                                refreshSquad()
                                            }
                                            busyIds = busyIds - invite.id
                                        }
                                    },
                                    onDecline = {
                                        scope.launch {
                                            busyIds = busyIds + invite.id
                                            repository.updateDuelInviteStatus(invite.id, "declined")
                                            refreshSquad()
                                            busyIds = busyIds - invite.id
                                        }
                                    }
                                )
                            }
                        }
                    }

                    // Mode Tabs: MY SQUAD | ADD / REQUESTS
                    val requestBadgeCount = overview.incomingRequests.size
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SquadTabButton(
                            modifier = Modifier.weight(1f),
                            label = "MY SQUAD (${overview.friends.size})",
                            selected = selectedTab == 0,
                            accent = SquadCyan,
                            onClick = {
                                SfxManager.playSfx(SfxType.SNAP_TICK)
                                selectedTab = 0
                            }
                        )
                        SquadTabButton(
                            modifier = Modifier.weight(1f),
                            label = if (requestBadgeCount > 0) "ADD / REQ ($requestBadgeCount)" else "ADD / REQUESTS",
                            selected = selectedTab == 1,
                            accent = SquadGold,
                            onClick = {
                                SfxManager.playSfx(SfxType.SNAP_TICK)
                                selectedTab = 1
                            }
                        )
                    }

                    if (!statusNotice.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        val noticeAccent = if (statusNoticeIsSuccess) SquadEmerald else SquadGold
                        val noticeBg = if (statusNoticeIsSuccess) Color(0x44062614) else Color(0x55221604)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(noticeBg)
                                .border(1.dp, noticeAccent.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = statusNotice.orEmpty(),
                                color = noticeAccent,
                                fontSize = 11.sp,
                                fontFamily = ChakraPetchFontFamily,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "✕",
                                color = noticeAccent.copy(alpha = 0.8f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable { statusNotice = null }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Tab Body
                    Box(modifier = Modifier.weight(1f)) {
                        if (selectedTab == 0) {
                            MySquadTabContent(
                                friends = overview.friends,
                                h2hByFriendId = overview.h2hByFriendId,
                                unclaimedSparksBySenderId = overview.unclaimedSparksBySenderId,
                                sentSparkReceiverIdsToday = overview.sentSparkReceiverIdsToday,
                                selectedRuleset = selectedRuleset,
                                onSelectRuleset = {
                                    SfxManager.playSfx(SfxType.SNAP_TICK)
                                    selectedRuleset = it
                                },
                                isRefreshing = isRefreshing,
                                busyIds = busyIds,
                                onRefresh = { scope.launch { refreshSquad() } },
                                onOpenDossier = { friend ->
                                    SfxManager.playSfx(SfxType.UI_CONFIRM)
                                    inspectedFriend = friend
                                },
                                onClaimSpark = { friend, spark ->
                                    scope.launch {
                                        busyIds = busyIds + spark.id
                                        repository.claimDailySpark(spark.id)
                                            .onSuccess { granted ->
                                                onStarsClaimed(granted)
                                                statusNoticeIsSuccess = true
                                                statusNotice = "★ Claimed +$granted Stars from ${friend.profile.callsign}!"
                                                SfxManager.playSfx(SfxType.UI_CONFIRM)
                                                refreshSquad()
                                            }
                                            .onFailure { err ->
                                                statusNoticeIsSuccess = false
                                                statusNotice = FriendsRepository.sanitizeErrorMessage(err, "Unable to claim Spark.")
                                            }
                                        busyIds = busyIds - spark.id
                                    }
                                },
                                onSendSpark = { friend ->
                                    scope.launch {
                                        busyIds = busyIds + "spark_${friend.profile.userId}"
                                        repository.sendDailySpark(friend.profile.userId)
                                            .onSuccess {
                                                statusNoticeIsSuccess = true
                                                statusNotice = "★ Daily Spark gifted to ${friend.profile.callsign}!"
                                                SfxManager.playSfx(SfxType.UI_CONFIRM)
                                                refreshSquad()
                                            }
                                            .onFailure { err ->
                                                statusNoticeIsSuccess = false
                                                statusNotice = FriendsRepository.sanitizeErrorMessage(err, "Unable to gift Spark.")
                                            }
                                        busyIds = busyIds - "spark_${friend.profile.userId}"
                                    }
                                },
                                onDuel = { friend ->
                                    scope.launch {
                                        busyIds = busyIds + friend.profile.userId
                                        statusNotice = null
                                        repository.sendDuelInvite(
                                            senderCallsign = myCallsign,
                                            senderMmr = myMmr,
                                            senderAvatarKey = myAvatarKey,
                                            receiverId = friend.profile.userId,
                                            ruleset = selectedRuleset
                                        ).onSuccess { invite ->
                                            waitingDuel = WaitingDuelSession(
                                                inviteId = invite.id,
                                                rivalProfile = friend.profile
                                            )
                                        }.onFailure { err ->
                                            statusNoticeIsSuccess = false
                                            statusNotice = FriendsRepository.sanitizeErrorMessage(err, "Unable to dispatch casual invite.")
                                        }
                                        busyIds = busyIds - friend.profile.userId
                                    }
                                },
                                onRemove = { friend ->
                                    scope.launch {
                                        busyIds = busyIds + friend.friendshipId
                                        repository.removeOrDeclineFriendship(friend.friendshipId)
                                        refreshSquad()
                                        busyIds = busyIds - friend.friendshipId
                                    }
                                }
                            )
                        } else {
                            AddAndRequestsTabContent(
                                searchQuery = searchQuery,
                                onQueryChange = { searchQuery = it },
                                isSearching = isSearching,
                                hasSearched = hasSearched,
                                searchResults = searchResults,
                                friendIds = overview.friendUserIds,
                                pendingIds = buildSet {
                                    addAll(sentTargetIds)
                                    overview.incomingRequests.forEach { add(it.profile.userId) }
                                    overview.outgoingRequests.forEach { add(it.profile.userId) }
                                },
                                incomingRequests = overview.incomingRequests,
                                outgoingRequests = overview.outgoingRequests,
                                busyIds = busyIds,
                                onExecuteSearch = {
                                    keyboardController?.hide()
                                    focusManager.clearFocus()
                                    val clean = searchQuery.trim()
                                    if (clean.length < 2) {
                                        statusNoticeIsSuccess = false
                                        statusNotice = "Enter at least 2 characters (Callsign or #GS-ID)."
                                    } else {
                                        scope.launch {
                                            isSearching = true
                                            hasSearched = true
                                            statusNotice = null
                                            repository.searchOperatives(clean, myUserId)
                                                .onSuccess { searchResults = it }
                                                .onFailure { err ->
                                                    statusNoticeIsSuccess = false
                                                    statusNotice = FriendsRepository.sanitizeErrorMessage(err, "Search failed — uplink offline.")
                                                }
                                            isSearching = false
                                        }
                                    }
                                },
                                onAddFriend = { target ->
                                    keyboardController?.hide()
                                    focusManager.clearFocus()
                                    scope.launch {
                                        busyIds = busyIds + target.userId
                                        repository.sendFriendRequest(myUserId, target.userId)
                                            .onSuccess {
                                                sentTargetIds = sentTargetIds + target.userId
                                                statusNoticeIsSuccess = true
                                                statusNotice = "✓ Friend request sent to ${target.callsign}!"
                                                SfxManager.playSfx(SfxType.UI_CONFIRM)
                                                refreshSquad()
                                            }
                                            .onFailure { err ->
                                                statusNoticeIsSuccess = false
                                                statusNotice = FriendsRepository.sanitizeErrorMessage(err, "Unable to send friend request.")
                                            }
                                        busyIds = busyIds - target.userId
                                    }
                                },
                                onAcceptRequest = { req ->
                                    scope.launch {
                                        busyIds = busyIds + req.friendshipId
                                        val wasLastIncoming = overview.incomingRequests.size <= 1
                                        repository.acceptFriendRequest(req.friendshipId)
                                            .onSuccess {
                                                statusNoticeIsSuccess = true
                                                statusNotice = "✓ ${req.profile.callsign} joined your Squad!"
                                                SfxManager.playSfx(SfxType.UI_CONFIRM)
                                                refreshSquad()
                                                if (wasLastIncoming) {
                                                    selectedTab = 0
                                                }
                                            }
                                            .onFailure { err ->
                                                statusNoticeIsSuccess = false
                                                statusNotice = FriendsRepository.sanitizeErrorMessage(err, "Unable to accept request.")
                                            }
                                        busyIds = busyIds - req.friendshipId
                                    }
                                },
                                onDeclineOrCancel = { req ->
                                    scope.launch {
                                        busyIds = busyIds + req.friendshipId
                                        repository.removeOrDeclineFriendship(req.friendshipId)
                                        refreshSquad()
                                        busyIds = busyIds - req.friendshipId
                                    }
                                }
                            )
                        }
                    }

                    // Casual Duel Disclaimer Footer
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0x55081422))
                            .border(1.dp, SquadCyan.copy(alpha = 0.28f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "FRIEND DUELS ARE CASUAL (UNRANKED) • ZERO MMR / CLASH LEADERBOARD CHANGE",
                            color = Color(0xFF8AA8C7),
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (showQrDialog) {
                SquadShareQrDialog(
                    callsign = myCallsign,
                    terminalId = myTerminalId,
                    onPasteFriendCode = { extractedCode ->
                        showQrDialog = false
                        selectedTab = 1
                        searchQuery = extractedCode
                    },
                    onDismiss = { showQrDialog = false }
                )
            }

            inspectedFriend?.let { friend ->
                val targetId = friend.profile.userId
                OperativeDossierDialog(
                    profile = friend.profile,
                    isFriend = true,
                    h2hSummary = overview.h2hByFriendId[targetId],
                    myUserId = myUserId,
                    myClassicBest = myClassicBest,
                    myBlitzBest = myBlitzBest,
                    myGlitchBest = myGlitchBest,
                    myClashBest = myClashBest,
                    canSendSparkToday = targetId !in overview.sentSparkReceiverIdsToday,
                    onDuel = {
                        inspectedFriend = null
                        scope.launch {
                            busyIds = busyIds + targetId
                            repository.sendDuelInvite(
                                senderCallsign = myCallsign,
                                senderMmr = myMmr,
                                senderAvatarKey = myAvatarKey,
                                receiverId = targetId,
                                ruleset = selectedRuleset
                            ).onSuccess { invite ->
                                waitingDuel = WaitingDuelSession(invite.id, friend.profile)
                            }.onFailure { err ->
                                statusNoticeIsSuccess = false
                                statusNotice = FriendsRepository.sanitizeErrorMessage(err, "Unable to dispatch invite.")
                            }
                            busyIds = busyIds - targetId
                        }
                    },
                    onSendSpark = {
                        scope.launch {
                            repository.sendDailySpark(targetId).onSuccess {
                                statusNoticeIsSuccess = true
                                statusNotice = "★ Daily Spark gifted to ${friend.profile.callsign}!"
                                refreshSquad()
                            }
                        }
                    },
                    onSendPing = { pingType ->
                        scope.launch {
                            repository.sendTacticalPing(myCallsign, targetId, pingType).onSuccess {
                                statusNoticeIsSuccess = true
                                statusNotice = "${pingType.icon} Pinged ${friend.profile.callsign}!"
                            }
                        }
                    },
                    onDismiss = { inspectedFriend = null }
                )
            }

            // Waiting for Friend Duel acceptance overlay
            waitingDuel?.let { session ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xCC02050A))
                        .clickable(enabled = false) {},
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth(0.84f)
                            .widthIn(max = 360.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF0A1424))
                            .border(1.5.dp, SquadCyan, RoundedCornerShape(14.dp))
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "CASUAL 1V1 // PRIVATE ROOM",
                            color = SquadGold,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.2.sp
                        )
                        Text(
                            text = "CHALLENGING ${session.rivalProfile.callsign}",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontFamily = OrbitronFontFamily,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        CircularProgressIndicator(
                            color = SquadCyan,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = "Waiting for rival to accept (${waitSecondsElapsed}s / 35s)...",
                            color = Color(0xFF9EB4CE),
                            fontSize = 12.sp,
                            fontFamily = ChakraPetchFontFamily
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0x33FF1744))
                                .border(1.dp, SquadCrimson.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                                .clickable {
                                    scope.launch {
                                        repository.updateDuelInviteStatus(session.inviteId, "cancelled")
                                        waitingDuel = null
                                    }
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "CANCEL CHALLENGE",
                                color = Color(0xFFFF8A9D),
                                fontSize = 11.sp,
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IncomingDuelBannerCard(
    invite: FriendDuelInviteDto,
    isBusy: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xAA0C1E2E))
            .border(1.3.dp, SquadGold, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "⚔ CASUAL 1V1 INVITE // UNRANKED",
                color = SquadGold,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Black
            )
            Text(
                text = "${invite.senderCallsign} (${invite.senderMmr} MMR)",
                color = Color.White,
                fontSize = 13.sp,
                fontFamily = OrbitronFontFamily,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(SquadEmerald.copy(alpha = 0.22f))
                    .border(1.dp, SquadEmerald, RoundedCornerShape(6.dp))
                    .clickable(enabled = !isBusy) { onAccept() }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (isBusy) "..." else "ACCEPT",
                    color = SquadEmerald,
                    fontSize = 10.sp,
                    fontFamily = OrbitronFontFamily,
                    fontWeight = FontWeight.Black
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0x33FF1744))
                    .border(1.dp, SquadCrimson.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                    .clickable(enabled = !isBusy) { onDecline() }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "✕",
                    color = Color(0xFFFF8A9D),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black
                )
            }
        }
    }
}

@Composable
private fun SquadTabButton(
    modifier: Modifier = Modifier,
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) accent.copy(alpha = 0.2f) else Color(0x550A1220))
            .border(1.dp, if (selected) accent else Color(0xFF20324D), RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) accent else Color(0xFF8FA3BF),
            fontSize = 11.sp,
            fontFamily = OrbitronFontFamily,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MySquadTabContent(
    friends: List<FriendEntry>,
    h2hByFriendId: Map<String, HeadToHeadSummary>,
    unclaimedSparksBySenderId: Map<String, DailySparkDto>,
    sentSparkReceiverIdsToday: Set<String>,
    selectedRuleset: CasualDuelRuleset,
    onSelectRuleset: (CasualDuelRuleset) -> Unit,
    isRefreshing: Boolean,
    busyIds: Set<String>,
    onRefresh: () -> Unit,
    onOpenDossier: (FriendEntry) -> Unit,
    onClaimSpark: (FriendEntry, DailySparkDto) -> Unit,
    onSendSpark: (FriendEntry) -> Unit,
    onDuel: (FriendEntry) -> Unit,
    onRemove: (FriendEntry) -> Unit
) {
    if (friends.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = if (isRefreshing) "SYNCING SQUAD..." else "NO SQUAD OPERATIVES LINKED",
                color = SquadCyan,
                fontSize = 14.sp,
                fontFamily = OrbitronFontFamily,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Search Callsign or #GS-XXXX in the ADD / REQUESTS tab, or add rivals right after any Blitz Clash match.",
                color = Color(0xFF8FA6C4),
                fontSize = 12.sp,
                fontFamily = ChakraPetchFontFamily
            )
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0x3300E5FF))
                    .border(1.dp, SquadCyan.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .clickable { onRefresh() }
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "REFRESH UPLINK",
                    color = SquadCyan,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Custom Casual Duel Ruleset Selector Card + Live Explanation
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0x6608111E))
                .border(1.dp, SquadCyan.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "CASUAL DUEL RULESET",
                color = SquadCyan,
                fontSize = 8.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CasualDuelRuleset.entries.forEach { ruleset ->
                    val isSelected = selectedRuleset == ruleset
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (isSelected) Color(0x33FFD600) else Color(0x55091220))
                            .border(
                                1.dp,
                                if (isSelected) SquadGold else Color(0xFF1F3554),
                                RoundedCornerShape(7.dp)
                            )
                            .clickable { onSelectRuleset(ruleset) }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = ruleset.shortBadge,
                            color = if (isSelected) SquadGold else Color(0xFF7D95B2),
                            fontSize = 9.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Black,
                            maxLines = 1
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${selectedRuleset.label}:",
                    color = SquadGold,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black
                )
                Text(
                    text = selectedRuleset.description,
                    color = Color(0xFFB5CCE6),
                    fontSize = 10.5.sp,
                    fontFamily = ChakraPetchFontFamily,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 8.dp)
        ) {
            items(friends, key = { it.friendshipId }) { entry ->
                val rankInfo = remember(entry.profile.ratingMmr) {
                    ClashRankCalculator.getRankInfo(entry.profile.ratingMmr)
                }
                val avatarPreset = remember(entry.profile.avatarId) {
                    CyberAvatarRegistry.getPresetById(entry.profile.avatarId)
                }
                val presence = remember(entry.profile.lastSeenMs, entry.profile.activityStatus) {
                    FriendsRepository.resolvePresenceStatus(entry.profile.lastSeenMs, entry.profile.activityStatus)
                }
                val h2h = h2hByFriendId[entry.profile.userId]
                val unclaimedSpark = unclaimedSparksBySenderId[entry.profile.userId]
                val sparkAlreadySent = entry.profile.userId in sentSparkReceiverIdsToday
                val isBusy = entry.profile.userId in busyIds || entry.friendshipId in busyIds

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x880B1424))
                        .border(1.dp, Color(0xFF1F3554), RoundedCornerShape(10.dp))
                        .clickable { onOpenDossier(entry) }
                        .padding(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(id = avatarPreset.iconRes),
                            contentDescription = entry.profile.callsign,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .border(1.dp, SquadCyan.copy(alpha = 0.7f), CircleShape)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = entry.profile.callsign.ifBlank { "OPERATIVE" },
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontFamily = OrbitronFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Image(
                                    painter = painterResource(id = rankInfo.badgeCrestResId),
                                    contentDescription = rankInfo.tierTitle,
                                    modifier = Modifier.size(16.dp)
                                )
                                PresenceBadgePill(status = presence)
                            }
                            Text(
                                text = "${entry.profile.terminalId.ifBlank { "#GS" }} • ${entry.profile.ratingMmr} MMR • TAP FOR DOSSIER",
                                color = Color(0xFF8CA5C2),
                                fontSize = 9.5.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "CL ${FriendsRepository.formatCompactScore(entry.profile.highScore.toLong())} • TB ${FriendsRepository.formatCompactScore(entry.profile.blitzHighScore)} • VS ${FriendsRepository.formatCompactScore(entry.profile.bestClashHighScore)}",
                            color = Color(0xFF7B95B5),
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (h2h != null && (h2h.wins + h2h.losses) > 0) {
                            Text(
                                text = "DUELS ${h2h.wins}W-${h2h.losses}L" + if (h2h.currentWinStreak >= 2) " ${h2h.currentWinStreak}🔥" else "",
                                color = SquadGold,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(7.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (unclaimedSpark != null) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(SquadGold.copy(alpha = 0.25f))
                                        .border(1.dp, SquadGold, RoundedCornerShape(6.dp))
                                        .clickable(enabled = unclaimedSpark.id !in busyIds) {
                                            onClaimSpark(entry, unclaimedSpark)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = "★ +10",
                                        color = SquadGold,
                                        fontSize = 9.sp,
                                        fontFamily = OrbitronFontFamily,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (!sparkAlreadySent) Color(0x22FFD600) else Color(0x221E2D44))
                                        .border(
                                            1.dp,
                                            if (!sparkAlreadySent) SquadGold.copy(alpha = 0.7f) else Color(0xFF283A52),
                                            RoundedCornerShape(6.dp)
                                        )
                                        .clickable(enabled = !sparkAlreadySent && ("spark_${entry.profile.userId}" !in busyIds)) {
                                            onSendSpark(entry)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = if (!sparkAlreadySent) "★ GIFT" else "SENT ✓",
                                        color = if (!sparkAlreadySent) SquadGold else Color(0xFF6B84A3),
                                        fontSize = 9.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (presence.isInMatch) Color(0x22FF6D00) else Color(0x3300E5FF))
                                    .border(
                                        1.dp,
                                        if (presence.isInMatch) Color(0xFFFF6D00).copy(alpha = 0.65f) else SquadCyan,
                                        RoundedCornerShape(6.dp)
                                    )
                                    .clickable(enabled = !isBusy) { onDuel(entry) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = if (presence.isInMatch) "IN MATCH" else "⚔ DUEL",
                                    color = if (presence.isInMatch) Color(0xFFFFAB40) else SquadCyan,
                                    fontSize = 9.5.sp,
                                    fontFamily = OrbitronFontFamily,
                                    fontWeight = FontWeight.Black
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0x22FF1744))
                                    .border(1.dp, SquadCrimson.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                    .clickable(enabled = !isBusy) { onRemove(entry) }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "✕",
                                    color = Color(0xFFFF8A9D),
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddAndRequestsTabContent(
    searchQuery: String,
    onQueryChange: (String) -> Unit,
    isSearching: Boolean,
    hasSearched: Boolean,
    searchResults: List<ClashProfileDto>,
    friendIds: Set<String>,
    pendingIds: Set<String>,
    incomingRequests: List<FriendRequestItem>,
    outgoingRequests: List<FriendRequestItem>,
    busyIds: Set<String>,
    onExecuteSearch: () -> Unit,
    onAddFriend: (ClashProfileDto) -> Unit,
    onAcceptRequest: (FriendRequestItem) -> Unit,
    onDeclineOrCancel: (FriendRequestItem) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Search Box Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xAA07101C))
                    .border(1.dp, SquadCyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 9.dp)
            ) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = "Callsign or #GS-XXXX...",
                        color = Color(0xFF56708E),
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = Color.White,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    ),
                    cursorBrush = SolidColor(SquadCyan),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onExecuteSearch() }),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(SquadCyan.copy(alpha = 0.2f))
                    .border(1.dp, SquadCyan, RoundedCornerShape(8.dp))
                    .clickable(enabled = !isSearching) { onExecuteSearch() }
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Text(
                    text = if (isSearching) "..." else "SEARCH",
                    color = SquadCyan,
                    fontSize = 11.sp,
                    fontFamily = OrbitronFontFamily,
                    fontWeight = FontWeight.Black
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 8.dp)
        ) {
            if (hasSearched) {
                item {
                    Text(
                        text = "SEARCH RESULTS (${searchResults.size})",
                        color = SquadCyan,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (searchResults.isEmpty() && !isSearching) {
                    item {
                        Text(
                            text = "No operatives matched \"$searchQuery\".",
                            color = Color(0xFF7D95B2),
                            fontSize = 11.sp,
                            fontFamily = ChakraPetchFontFamily
                        )
                    }
                } else {
                    items(searchResults, key = { "sr_${it.userId}" }) { profile ->
                        val isFriend = profile.userId in friendIds
                        val isPending = profile.userId in pendingIds
                        val isBusy = profile.userId in busyIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(9.dp))
                                .background(Color(0x880B1424))
                                .border(1.dp, Color(0xFF1F3554), RoundedCornerShape(9.dp))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.callsign.ifBlank { "OPERATIVE" },
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontFamily = OrbitronFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${profile.terminalId.ifBlank { "#GS" }} • ${profile.ratingMmr} MMR",
                                    color = Color(0xFF8CA5C2),
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            when {
                                isFriend -> Text(
                                    text = "IN SQUAD",
                                    color = SquadEmerald,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                                isPending -> Text(
                                    text = "PENDING",
                                    color = SquadGold,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                                else -> Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0x3300E5FF))
                                        .border(1.dp, SquadCyan, RoundedCornerShape(6.dp))
                                        .clickable(enabled = !isBusy) { onAddFriend(profile) }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = if (isBusy) "..." else "+ ADD",
                                        color = SquadCyan,
                                        fontSize = 10.sp,
                                        fontFamily = OrbitronFontFamily,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (incomingRequests.isNotEmpty()) {
                item {
                    Text(
                        text = "INCOMING REQUESTS (${incomingRequests.size})",
                        color = SquadGold,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                items(incomingRequests, key = { "in_${it.friendshipId}" }) { req ->
                    val isBusy = req.friendshipId in busyIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(Color(0x88141E2E))
                            .border(1.dp, SquadGold.copy(alpha = 0.45f), RoundedCornerShape(9.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = req.profile.callsign,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${req.profile.terminalId.ifBlank { "#GS" }} • ${req.profile.ratingMmr} MMR",
                                color = Color(0xFF9EB5CF),
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(SquadEmerald.copy(alpha = 0.2f))
                                    .border(1.dp, SquadEmerald, RoundedCornerShape(6.dp))
                                    .clickable(enabled = !isBusy) { onAcceptRequest(req) }
                                    .padding(horizontal = 9.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "ACCEPT",
                                    color = SquadEmerald,
                                    fontSize = 10.sp,
                                    fontFamily = OrbitronFontFamily,
                                    fontWeight = FontWeight.Black
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0x22FF1744))
                                    .border(1.dp, SquadCrimson.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                    .clickable(enabled = !isBusy) { onDeclineOrCancel(req) }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "✕",
                                    color = Color(0xFFFF8A9D),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }
                }
            }

            if (outgoingRequests.isNotEmpty()) {
                item {
                    Text(
                        text = "OUTGOING REQUESTS (${outgoingRequests.size})",
                        color = Color(0xFF7E96B5),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                items(outgoingRequests, key = { "out_${it.friendshipId}" }) { req ->
                    val isBusy = req.friendshipId in busyIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(Color(0x660B1424))
                            .border(1.dp, Color(0xFF1F3554), RoundedCornerShape(9.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = req.profile.callsign,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Awaiting response...",
                                color = Color(0xFF7E96B5),
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0x22FF1744))
                                .border(1.dp, SquadCrimson.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                                .clickable(enabled = !isBusy) { onDeclineOrCancel(req) }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "CANCEL",
                                color = Color(0xFFFF8A9D),
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
