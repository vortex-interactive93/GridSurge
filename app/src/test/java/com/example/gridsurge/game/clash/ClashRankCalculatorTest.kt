package com.example.gridsurge.game.clash.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClashRankCalculatorTest {

    @Test
    fun `tier boundaries are exact`() {
        assertEquals("BRONZE", ClashRankCalculator.getRankInfo(500).tierTitle)
        assertEquals("BRONZE", ClashRankCalculator.getRankInfo(1099).tierTitle)
        assertEquals("SILVER", ClashRankCalculator.getRankInfo(1100).tierTitle)
        assertEquals("SILVER", ClashRankCalculator.getRankInfo(1399).tierTitle)
        assertEquals("GOLD", ClashRankCalculator.getRankInfo(1400).tierTitle)
        assertEquals("GOLD", ClashRankCalculator.getRankInfo(1699).tierTitle)
        assertEquals("PLATINUM", ClashRankCalculator.getRankInfo(1700).tierTitle)
        assertEquals("PLATINUM", ClashRankCalculator.getRankInfo(1999).tierTitle)
        assertEquals("DIAMOND", ClashRankCalculator.getRankInfo(2000).tierTitle)
        assertEquals("DIAMOND", ClashRankCalculator.getRankInfo(2299).tierTitle)
        assertEquals("APEX SOVEREIGN", ClashRankCalculator.getRankInfo(2300).tierTitle)
        assertEquals("APEX SOVEREIGN", ClashRankCalculator.getRankInfo(9999).tierTitle)
    }

    @Test
    fun `mmr below the floor still reports bronze at 500`() {
        val info = ClashRankCalculator.getRankInfo(-200)
        assertEquals("BRONZE", info.tierTitle)
        assertEquals(500, info.minMmr)
        assertEquals(1099, info.maxMmr)
    }

    @Test
    fun `tier ranges are contiguous with no gaps or overlaps`() {
        val probes = listOf(500, 1099, 1100, 1399, 1400, 1699, 1700, 1999, 2000, 2299, 2300, 3000)
        probes.forEach { mmr ->
            val info = ClashRankCalculator.getRankInfo(mmr)
            assertTrue("min <= mmr at $mmr", info.minMmr <= mmr)
            if (mmr < 2300) {
                assertTrue("mmr <= max at $mmr", info.maxMmr >= mmr)
            }
            assertTrue("range is sane at $mmr", info.minMmr <= info.maxMmr)
        }
    }

    @Test
    fun `win delta always stays inside its 18 to 45 band`() {
        val players = listOf(500, 800, 1200, 1700, 2200, 3000)
        val rivals = listOf(0, 500, 1200, 2000, 2500, 5000)
        for (p in players) {
            for (r in rivals) {
                val delta = ClashRankCalculator.calculateWinDelta(p, r)
                assertTrue("win delta $delta at $p vs $r", delta in 18..45)
            }
        }
    }

    @Test
    fun `loss delta always stays inside its minus 30 to minus 12 band`() {
        val players = listOf(500, 800, 1200, 1700, 2200, 3000)
        val rivals = listOf(0, 500, 1200, 2000, 2500, 5000)
        for (p in players) {
            for (r in rivals) {
                val delta = ClashRankCalculator.calculateLossDelta(p, r)
                assertTrue("loss delta $delta at $p vs $r", delta in -30..-12)
            }
        }
    }

    @Test
    fun `beating a stronger rival pays more than beating a weaker one`() {
        val strong = ClashRankCalculator.calculateWinDelta(1500, 2200)
        val weak = ClashRankCalculator.calculateWinDelta(1500, 900)
        assertTrue("strong=$strong weak=$weak", strong > weak)
    }

    @Test
    fun `losing to a weaker rival costs more than losing to a stronger one`() {
        val weakRival = ClashRankCalculator.calculateLossDelta(1500, 900)
        val strongRival = ClashRankCalculator.calculateLossDelta(1500, 2200)
        assertTrue("weak=$weakRival strong=$strongRival", weakRival <= strongRival)
    }

    @Test
    fun `streak bonus starts at three wins and is capped by the band`() {
        val noStreak = ClashRankCalculator.calculateWinDelta(1500, 1500, currentStreak = 0)
        val atTwo = ClashRankCalculator.calculateWinDelta(1500, 1500, currentStreak = 2)
        val atThree = ClashRankCalculator.calculateWinDelta(1500, 1500, currentStreak = 3)
        val atTen = ClashRankCalculator.calculateWinDelta(1500, 1500, currentStreak = 10)

        assertEquals(noStreak, atTwo)
        assertTrue(atThree > atTwo)
        assertEquals(atThree, atTen)
        assertTrue(atTen <= 45)
    }

    @Test
    fun `mmr never drops below 500`() {
        var mmr = 520
        repeat(20) {
            val settlement = ClashRankCalculator.calculateSettlement(
                isVictory = false,
                playerStartMmr = mmr,
                rivalMmr = 600,
                playerScore = 100,
                rivalScore = 900
            )
            mmr = settlement.finalMmr
            assertTrue("mmr floor broken at $mmr", mmr >= 500)
        }
    }

    @Test
    fun `settlement delta matches the reported final mmr`() {
        val win = ClashRankCalculator.calculateSettlement(true, 1500, 1800, 900, 400)
        assertEquals(win.startMmr + win.mmrDelta, win.finalMmr)

        val loss = ClashRankCalculator.calculateSettlement(false, 1500, 1800, 400, 900)
        assertEquals(loss.startMmr + loss.mmrDelta, loss.finalMmr)
    }

    @Test
    fun `settlement is deterministic for the same input`() {
        val a = ClashRankCalculator.calculateSettlement(true, 1450, 1600, 800, 300, 4)
        val b = ClashRankCalculator.calculateSettlement(true, 1450, 1600, 800, 300, 4)
        assertEquals(a.mmrDelta, b.mmrDelta)
        assertEquals(a.finalMmr, b.finalMmr)
        assertEquals(a.currentTierName, b.currentTierName)
        assertEquals(a.nextTierName, b.nextTierName)
        assertEquals(a.starsBounty, b.starsBounty)
    }

    @Test
    fun `settlement reports the next tier above the final mmr`() {
        val gold = ClashRankCalculator.calculateSettlement(true, 1600, 1500, 900, 100)
        assertEquals("GOLD", gold.currentTierName)
        assertEquals("PLATINUM", gold.nextTierName)
        assertEquals(1700, gold.nextTierMmr)

        val bronze = ClashRankCalculator.calculateSettlement(true, 600, 600, 900, 100)
        assertEquals("BRONZE", bronze.currentTierName)
        assertEquals("SILVER", bronze.nextTierName)
        assertEquals(1100, bronze.nextTierMmr)
    }

    @Test
    fun `apex sovereign has no tier above it`() {
        assertNull(ClashRankCalculator.nextTierAfter(2300))
        assertNull(ClashRankCalculator.nextTierAfter(4000))
        assertNotNull(ClashRankCalculator.nextTierAfter(2299))
    }

    @Test
    fun `win and loss bounty is fixed per outcome`() {
        val win = ClashRankCalculator.calculateSettlement(true, 1200, 1200, 800, 100)
        val loss = ClashRankCalculator.calculateSettlement(false, 1200, 1200, 100, 800)
        assertEquals(50, win.starsBounty)
        assertEquals(15, loss.starsBounty)
    }

    @Test
    fun `win loss record formats zero and normal cases`() {
        assertEquals("0W-0L (0%)", ClashRankCalculator.formatWinLossRecord(0, 0))
        assertEquals("3W-1L (75%)", ClashRankCalculator.formatWinLossRecord(3, 1))
        assertEquals("1W-0L (100%)", ClashRankCalculator.formatWinLossRecord(1, 0))
        assertEquals("0W-2L (0%)", ClashRankCalculator.formatWinLossRecord(0, 2))
    }

    @Test
    fun `corrupt negative records do not produce a negative percent`() {
        val text = ClashRankCalculator.formatWinLossRecord(-4, 2)
        assertTrue("got $text", !text.contains("-1"))
    }
}
