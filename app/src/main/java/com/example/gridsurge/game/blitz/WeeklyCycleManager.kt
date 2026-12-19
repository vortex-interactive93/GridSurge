package com.example.gridsurge.game.blitz

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters
import java.util.Locale

object WeeklyCycleManager {

    @Volatile
    private var serverTimeOffsetMs: Long = 0L

    @Volatile
    private var hasServerCalibration: Boolean = false

    fun calibrateServerTime(serverEpochMs: Long) {
        if (serverEpochMs > 1_700_000_000_000L) {
            serverTimeOffsetMs = serverEpochMs - System.currentTimeMillis()
            hasServerCalibration = true
        }
    }

    /**
     * Computes current ZonedDateTime in ZoneOffset.UTC (calibrated when server time is known).
     */
    fun nowUtc(): ZonedDateTime {
        val nowMs = System.currentTimeMillis() + if (hasServerCalibration) serverTimeOffsetMs else 0L
        return Instant.ofEpochMilli(nowMs).atZone(ZoneOffset.UTC)
    }

    /**
     * Returns active ISO week ID formatted as YYYY-Www (e.g. 2026-W18),
     * where each ISO week runs Monday 00:00:00 UTC through Sunday 23:59:59.999 UTC.
     */
    fun getCurrentWeekKey(): String {
        val now = nowUtc()
        val weekYear = now.get(IsoFields.WEEK_BASED_YEAR)
        val weekNumber = now.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
        return String.format(Locale.US, "%04d-W%02d", weekYear, weekNumber)
    }

    /**
     * Returns week key for N weeks prior to active week.
     */
    fun getWeekKeyWeeksAgo(weeksAgo: Int): String {
        val past = nowUtc().minusWeeks(weeksAgo.toLong())
        val weekYear = past.get(IsoFields.WEEK_BASED_YEAR)
        val weekNumber = past.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
        return String.format(Locale.US, "%04d-W%02d", weekYear, weekNumber)
    }

    /**
     * Returns a list of past N completed ISO week keys for settlement checks.
     */
    fun getPastWeekKeys(weeksBack: Int = 4): List<String> {
        val list = mutableListOf<String>()
        for (i in 1..weeksBack) {
            list.add(getWeekKeyWeeksAgo(i))
        }
        return list
    }

    /**
     * Returns exact next Monday 00:00:00 UTC ZonedDateTime instant.
     */
    fun getNextRolloverInstant(): ZonedDateTime {
        val now = nowUtc()
        var nextMonday = now.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
            .withHour(0)
            .withMinute(0)
            .withSecond(0)
            .withNano(0)

        if (now.dayOfWeek == DayOfWeek.MONDAY && now.hour == 0 && now.minute == 0 && now.second == 0) {
            nextMonday = now
        }
        return nextMonday
    }

    /**
     * Returns live remaining Duration until the next Monday 00:00:00 UTC.
     */
    fun getDurationUntilWeeklyReset(): Duration {
        val now = nowUtc()
        val nextRollover = getNextRolloverInstant()
        val duration = Duration.between(now, nextRollover)
        return if (duration.isNegative) Duration.ZERO else duration
    }

    /**
     * Returns milliseconds remaining until the next Monday 00:00:00 UTC.
     */
    fun getMillisUntilWeeklyReset(): Long {
        return getDurationUntilWeeklyReset().toMillis()
    }

    /**
     * Formats duration into "4D 12H 30M".
     */
    fun formatDurationDhm(duration: Duration): String {
        val seconds = duration.seconds.coerceAtLeast(0L)
        val days = seconds / (24 * 3600L)
        val hours = (seconds % (24 * 3600L)) / 3600L
        val minutes = (seconds % 3600L) / 60L
        return String.format(Locale.US, "%dD %02dH %02dM", days, hours, minutes)
    }

    fun formatDurationDhm(millis: Long): String {
        return formatDurationDhm(Duration.ofMillis(millis))
    }

    /**
     * Returns formatted header string for UI, e.g. "WEEKLY CYCLE // 2026-W18".
     */
    fun getWeeklyCycleHeader(): String {
        return "WEEKLY CYCLE // ${getCurrentWeekKey()}"
    }

    fun createWeeklyTickerFlow(): Flow<Pair<Long, String>> = flow {
        while (true) {
            val duration = getDurationUntilWeeklyReset()
            val millis = duration.toMillis()
            val formatted = formatDurationDhm(duration)
            emit(millis to formatted)
            delay(10000L)
        }
    }
}
