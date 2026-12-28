package com.example.domain

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class Outcome5(val wireName: String) {
    FULL_WIN("full_win"),
    HALF_WIN("half_win"),
    PUSH("push"),
    HALF_LOSS("half_loss"),
    FULL_LOSS("full_loss"),
}

enum class LegOutcome(val wireName: String) {
    PENDING("pending"),
    FULL_WIN("full_win"),
    HALF_WIN("half_win"),
    PUSH("push"),
    HALF_LOSS("half_loss"),
    FULL_LOSS("full_loss"),
    VOID("void"),
    ;

    companion object {
        fun fromOutcome5(outcome: Outcome5): LegOutcome = when (outcome) {
            Outcome5.FULL_WIN -> FULL_WIN
            Outcome5.HALF_WIN -> HALF_WIN
            Outcome5.PUSH -> PUSH
            Outcome5.HALF_LOSS -> HALF_LOSS
            Outcome5.FULL_LOSS -> FULL_LOSS
        }

        fun fromWire(value: String): LegOutcome =
            entries.firstOrNull { it.wireName == value } ?: PENDING
    }
}

enum class MyanmarOddsMode(val wireName: String) {
    MINUS("minus"),
    PLUS("plus"),
}

data class ParsedMyanmarOdds(
    val baseGoal: Int,
    val vigRate: Double,
    val mode: MyanmarOddsMode,
)

enum class BodyPick(val wireName: String) {
    HOME("home"),
    AWAY("away"),
}

enum class OverUnderPick(val wireName: String) {
    OVER("over"),
    UNDER("under"),
}

data class MixLegInput(
    val lockedOdds: Double,
    val outcome: LegOutcome,
)

data class MixSettlementResult(
    val payout: Long,
    val allVoid: Boolean,
    val lost: Boolean,
    val multiplier: Double,
    val status: String,
)

data class SingleSettlementResult(
    val payout: Long,
    val status: String,
)

data class MarginGuardResult(
    val impliedSum: Double,
    val marginPercent: Double,
    val isNegativeMargin: Boolean,
    val isHighRisk: Boolean,
    val message: String,
)

object Settlement {
    const val DEFAULT_MAX_PAYOUT_CAP: Long = 500_000L
    const val MIN_DYNAMIC_CAP: Long = 1_000L
    const val IMBALANCE_RATIO_THRESHOLD: Double = 0.68
    const val IMBALANCE_MIN_VOLUME: Long = 8_000L

    private val plusRegex = Regex("""^(\d+)\+(\d+)$""")
    private val minusRegex = Regex("""^(\d+)-(\d+)$""")

    fun parseMyanmarOdds(label: String): ParsedMyanmarOdds {
        val trimmed = label.trim()
        plusRegex.matchEntire(trimmed)?.let { match ->
            return ParsedMyanmarOdds(
                baseGoal = match.groupValues[1].toInt(),
                vigRate = match.groupValues[2].toInt() / 100.0,
                mode = MyanmarOddsMode.PLUS,
            )
        }
        minusRegex.matchEntire(trimmed)?.let { match ->
            return ParsedMyanmarOdds(
                baseGoal = match.groupValues[1].toInt(),
                vigRate = match.groupValues[2].toInt() / 100.0,
                mode = MyanmarOddsMode.MINUS,
            )
        }
        return ParsedMyanmarOdds(baseGoal = 0, vigRate = 0.90, mode = MyanmarOddsMode.MINUS)
    }

    fun isValidMyanmarOddsLabel(label: String): Boolean {
        val trimmed = label.trim()
        return plusRegex.matches(trimmed) || minusRegex.matches(trimmed)
    }

    fun evaluateBodyOutcome(
        homeScore: Int,
        awayScore: Int,
        bodyLine: Double,
        pick: BodyPick,
    ): Outcome5 {
        val rawDiff = homeScore + bodyLine - awayScore
        val diff = if (pick == BodyPick.HOME) rawDiff else -rawDiff
        return diffToOutcome5(diff)
    }

    fun evaluateOverUnderOutcome(
        homeScore: Int,
        awayScore: Int,
        ouLine: Double,
        pick: OverUnderPick,
    ): Outcome5 {
        val total = homeScore + awayScore
        val rawDiff = total - ouLine
        val diff = if (pick == OverUnderPick.OVER) rawDiff else -rawDiff
        return diffToOutcome5(diff)
    }

    private fun diffToOutcome5(diff: Double): Outcome5 {
        val quarters = (diff * 4.0).roundToInt()
        return when {
            quarters >= 2 -> Outcome5.FULL_WIN
            quarters == 1 -> Outcome5.HALF_WIN
            quarters == 0 -> Outcome5.PUSH
            quarters == -1 -> Outcome5.HALF_LOSS
            else -> Outcome5.FULL_LOSS
        }
    }

    fun settleSingleSlip(
        lockedOdds: Double,
        outcome: LegOutcome,
        stakePoints: Long,
        maxPayoutCap: Long = DEFAULT_MAX_PAYOUT_CAP,
    ): SingleSettlementResult = when (outcome) {
        LegOutcome.FULL_WIN -> SingleSettlementResult(
            payout = min((stakePoints * lockedOdds).roundToLong(), maxPayoutCap),
            status = "won",
        )
        LegOutcome.HALF_WIN -> {
            val mult = 1.0 + 0.5 * (lockedOdds - 1.0)
            SingleSettlementResult(
                payout = min((stakePoints * mult).roundToLong(), maxPayoutCap),
                status = "half_won",
            )
        }
        LegOutcome.PUSH -> SingleSettlementResult(payout = stakePoints, status = "refund")
        LegOutcome.VOID -> SingleSettlementResult(payout = stakePoints, status = "void")
        LegOutcome.HALF_LOSS -> SingleSettlementResult(
            payout = (stakePoints * 0.5).roundToLong(),
            status = "half_lost",
        )
        LegOutcome.FULL_LOSS -> SingleSettlementResult(payout = 0L, status = "lost")
        LegOutcome.PENDING -> SingleSettlementResult(payout = 0L, status = "pending")
    }

    fun settleMixSlip(
        legs: List<MixLegInput>,
        stakePoints: Long,
        maxPayoutCap: Long = DEFAULT_MAX_PAYOUT_CAP,
    ): MixSettlementResult {
        if (legs.isEmpty()) {
            return MixSettlementResult(
                payout = 0L,
                allVoid = false,
                lost = true,
                multiplier = 0.0,
                status = "lost",
            )
        }
        if (legs.any { it.outcome == LegOutcome.FULL_LOSS }) {
            return MixSettlementResult(
                payout = 0L,
                allVoid = false,
                lost = true,
                multiplier = 0.0,
                status = "lost",
            )
        }
        if (legs.all { it.outcome == LegOutcome.VOID }) {
            return MixSettlementResult(
                payout = stakePoints,
                allVoid = true,
                lost = false,
                multiplier = 1.0,
                status = "void",
            )
        }
        if (legs.any { it.outcome == LegOutcome.PENDING }) {
            return MixSettlementResult(
                payout = 0L,
                allVoid = false,
                lost = false,
                multiplier = legs.fold(1.0) { acc, leg ->
                    if (leg.outcome == LegOutcome.VOID || leg.outcome == LegOutcome.PUSH) acc else acc * leg.lockedOdds
                },
                status = "pending",
            )
        }

        var multiplier = 1.0
        for (leg in legs) {
            multiplier *= when (leg.outcome) {
                LegOutcome.VOID, LegOutcome.PUSH -> 1.0
                LegOutcome.FULL_WIN -> leg.lockedOdds
                LegOutcome.HALF_WIN -> 1.0 + 0.5 * (leg.lockedOdds - 1.0)
                LegOutcome.HALF_LOSS -> 0.5
                LegOutcome.FULL_LOSS -> 0.0
                LegOutcome.PENDING -> 1.0
            }
        }

        val clamped = min((stakePoints * multiplier).roundToLong(), maxPayoutCap)
        val status = when {
            legs.all { it.outcome == LegOutcome.PUSH || it.outcome == LegOutcome.VOID } -> "refund"
            clamped > stakePoints -> if (legs.any { it.outcome == LegOutcome.HALF_WIN }) "half_won" else "won"
            clamped == stakePoints -> "refund"
            clamped > 0L -> "half_lost"
            else -> "lost"
        }
        return MixSettlementResult(
            payout = clamped,
            allVoid = false,
            lost = false,
            multiplier = multiplier,
            status = status,
        )
    }

    /**
     * Checks two-way decimal odds for negative margin / arbitrage exposure.
     * Healthy sportsbook/simulator markets keep impliedSum >= 1.02 (margin >= 2%).
     */
    fun computeMarginGuard(oddsA: Double, oddsB: Double, label: String): MarginGuardResult {
        if (oddsA <= 1.0 || oddsB <= 1.0) {
            return MarginGuardResult(
                impliedSum = 0.0,
                marginPercent = -100.0,
                isNegativeMargin = true,
                isHighRisk = true,
                message = "$label odds must both be greater than 1.00.",
            )
        }
        val impliedSum = (1.0 / oddsA) + (1.0 / oddsB)
        val marginPercent = (impliedSum - 1.0) * 100.0
        val isNegative = impliedSum < 1.0
        val isThin = impliedSum in 1.0..1.02
        val message = when {
            isNegative -> "$label arbitrage alert: margin is ${formatSignedPercent(marginPercent)} (blocked)"
            isThin -> "$label thin margin: ${formatSignedPercent(marginPercent)}"
            else -> "$label healthy margin: ${formatSignedPercent(marginPercent)}"
        }
        return MarginGuardResult(
            impliedSum = impliedSum,
            marginPercent = marginPercent,
            isNegativeMargin = isNegative,
            isHighRisk = isNegative || isThin,
            message = message,
        )
    }

    /**
     * Dynamic risk cap throttles the heavily backed side when exposure becomes imbalanced.
     */
    fun computeDynamicRiskCap(
        baseMaxCap: Long,
        selectedSideExposure: Long,
        oppositeSideExposure: Long,
    ): Long {
        val excess = max(0L, selectedSideExposure - oppositeSideExposure)
        val throttleRatio = (excess.toDouble() / max(1L, baseMaxCap).toDouble()).coerceIn(0.0, 0.90)
        val dynamicRemaining = (baseMaxCap * (1.0 - throttleRatio * 0.75)).roundToLong()
        val rawCap = min(baseMaxCap, dynamicRemaining)
        return max(MIN_DYNAMIC_CAP, rawCap)
    }

    fun isExposureImbalanced(sideA: Long, sideB: Long): Boolean {
        val total = sideA + sideB
        if (total < IMBALANCE_MIN_VOLUME) return false
        val dominant = max(sideA, sideB).toDouble() / total.toDouble()
        return dominant >= IMBALANCE_RATIO_THRESHOLD
    }

    fun formatLine(line: Double): String {
        val sign = if (line > 0) "+" else ""
        val formatted = if (abs(line - line.roundToInt()) < 0.001) {
            line.roundToInt().toString()
        } else if (abs(line * 2 - (line * 2).roundToInt()) < 0.001) {
            String.format(java.util.Locale.US, "%.1f", line)
        } else {
            String.format(java.util.Locale.US, "%.2f", line)
        }
        return "$sign$formatted"
    }

    fun formatUnsignedLine(line: Double): String =
        if (abs(line - line.roundToInt()) < 0.001) {
            line.roundToInt().toString()
        } else if (abs(line * 2 - (line * 2).roundToInt()) < 0.001) {
            String.format(java.util.Locale.US, "%.1f", line)
        } else {
            String.format(java.util.Locale.US, "%.2f", line)
        }

    private fun formatSignedPercent(value: Double): String {
        val sign = if (value >= 0) "+" else ""
        return "$sign${String.format(java.util.Locale.US, "%.2f", value)}%"
    }
}
