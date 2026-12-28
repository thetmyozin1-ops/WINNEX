package com.example

import com.example.domain.BodyPick
import com.example.domain.LegOutcome
import com.example.domain.MixLegInput
import com.example.domain.MyanmarOddsMode
import com.example.domain.Outcome5
import com.example.domain.OverUnderPick
import com.example.domain.Settlement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WinnexSettlementTest {

    @Test
    fun `parseMyanmarOdds handles minus and plus formats`() {
        val minus = Settlement.parseMyanmarOdds("2-80")
        assertEquals(2, minus.baseGoal)
        assertEquals(0.80, minus.vigRate, 0.0001)
        assertEquals(MyanmarOddsMode.MINUS, minus.mode)

        val plus = Settlement.parseMyanmarOdds("1+50")
        assertEquals(1, plus.baseGoal)
        assertEquals(0.50, plus.vigRate, 0.0001)
        assertEquals(MyanmarOddsMode.PLUS, plus.mode)
    }

    @Test
    fun `evaluateBodyOutcome handles quarter lines accurately`() {
        assertEquals(
            Outcome5.HALF_WIN,
            Settlement.evaluateBodyOutcome(homeScore = 2, awayScore = 1, bodyLine = -0.75, pick = BodyPick.HOME),
        )
        assertEquals(
            Outcome5.HALF_LOSS,
            Settlement.evaluateBodyOutcome(homeScore = 2, awayScore = 1, bodyLine = -1.25, pick = BodyPick.HOME),
        )
        assertEquals(
            Outcome5.PUSH,
            Settlement.evaluateBodyOutcome(homeScore = 2, awayScore = 1, bodyLine = -1.0, pick = BodyPick.HOME),
        )
        assertEquals(
            Outcome5.HALF_LOSS,
            Settlement.evaluateBodyOutcome(homeScore = 2, awayScore = 1, bodyLine = -0.75, pick = BodyPick.AWAY),
        )
    }

    @Test
    fun `evaluateOverUnderOutcome handles quarter and whole lines`() {
        assertEquals(
            Outcome5.HALF_WIN,
            Settlement.evaluateOverUnderOutcome(homeScore = 1, awayScore = 2, ouLine = 2.75, pick = OverUnderPick.OVER),
        )
        assertEquals(
            Outcome5.PUSH,
            Settlement.evaluateOverUnderOutcome(homeScore = 1, awayScore = 1, ouLine = 2.0, pick = OverUnderPick.UNDER),
        )
        assertEquals(
            Outcome5.FULL_LOSS,
            Settlement.evaluateOverUnderOutcome(homeScore = 3, awayScore = 1, ouLine = 2.5, pick = OverUnderPick.UNDER),
        )
    }

    @Test
    fun `settleMixSlip handles void plus half_win and all-void refund`() {
        val mixed = Settlement.settleMixSlip(
            legs = listOf(
                MixLegInput(lockedOdds = 1.90, outcome = LegOutcome.VOID),
                MixLegInput(lockedOdds = 1.90, outcome = LegOutcome.HALF_WIN),
            ),
            stakePoints = 1_000L,
            maxPayoutCap = 500_000L,
        )
        assertFalse(mixed.allVoid)
        assertFalse(mixed.lost)
        assertEquals(1.45, mixed.multiplier, 0.0001)
        assertEquals(1_450L, mixed.payout)

        val allVoid = Settlement.settleMixSlip(
            legs = listOf(
                MixLegInput(lockedOdds = 1.92, outcome = LegOutcome.VOID),
                MixLegInput(lockedOdds = 1.88, outcome = LegOutcome.VOID),
            ),
            stakePoints = 2_500L,
            maxPayoutCap = 500_000L,
        )
        assertTrue(allVoid.allVoid)
        assertFalse(allVoid.lost)
        assertEquals(2_500L, allVoid.payout)
        assertEquals(1.0, allVoid.multiplier, 0.0001)
    }

    @Test
    fun `margin guard flags arbitrage odds`() {
        val arb = Settlement.computeMarginGuard(oddsA = 2.10, oddsB = 2.10, label = "Body")
        assertTrue(arb.isNegativeMargin)

        val healthy = Settlement.computeMarginGuard(oddsA = 1.90, oddsB = 1.92, label = "O/U")
        assertFalse(healthy.isNegativeMargin)
    }
}
