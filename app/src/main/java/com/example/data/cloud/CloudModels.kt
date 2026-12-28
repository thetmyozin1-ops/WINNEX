package com.example.data.cloud

import androidx.annotation.Keep
import com.example.data.AdminAuditLogEntity
import com.example.data.MatchEntity
import com.example.data.PickLegEntity
import com.example.data.PickSlipEntity
import com.example.data.PointLedgerEntity
import com.example.data.SlipWithLegs
import com.example.data.UserEntity
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

val BOOTSTRAPPED_ADMIN_EMAILS = setOf(
    "thetmyozin1@gmail.com",
    "osai2552@gmail.com",
)

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class CloudUser(
    @DocumentId val id: String = "",
    val displayName: String = "",
    val email: String = "",
    val role: String = "player",
    val pointBalance: Long = 0L,
    val active: Boolean = true,
    val lastSlipId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toEntity(): UserEntity = UserEntity(
        id = id,
        username = displayName.ifBlank { email.substringBefore("@").ifBlank { id.take(8) } },
        passwordHash = "",
        role = role,
        pointBalance = pointBalance,
        isActive = active,
        createdAt = createdAt?.toDate()?.time ?: 0L,
    )
}

@Keep
@IgnoreExtraProperties
data class CloudMatch(
    @DocumentId val id: String = "",
    val league: String = "",
    val homeTeam: String = "",
    val awayTeam: String = "",
    val kickoffAt: Long = 0L,
    val status: String = "scheduled",
    val homeScore: Int? = null,
    val awayScore: Int? = null,
    val settlementVersion: Int = 0,
    val bodyLine: Double = 0.0,
    val mmOddsLabel: String = "0-90",
    val ouLine: Double = 2.5,
    val overOdds: Double = 1.90,
    val underOdds: Double = 1.90,
    val homeOdds: Double = 1.90,
    val awayOdds: Double = 1.90,
    val baseMaxCap: Long = 25_000L,
    val homeExposure: Long = 0L,
    val awayExposure: Long = 0L,
    val overExposure: Long = 0L,
    val underExposure: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toEntity(): MatchEntity = MatchEntity(
        id = id,
        league = league,
        homeTeam = homeTeam,
        awayTeam = awayTeam,
        kickoffAt = kickoffAt,
        status = status,
        homeScore = homeScore,
        awayScore = awayScore,
        settlementVersion = settlementVersion,
        bodyLine = bodyLine,
        mmOddsLabel = mmOddsLabel,
        ouLine = ouLine,
        overOdds = overOdds,
        underOdds = underOdds,
        homeOdds = homeOdds,
        awayOdds = awayOdds,
        baseMaxCap = baseMaxCap,
        homeExposure = homeExposure,
        awayExposure = awayExposure,
        overExposure = overExposure,
        underExposure = underExposure,
        createdAt = createdAt?.toDate()?.time ?: 0L,
    )
}

@Keep
@IgnoreExtraProperties
data class CloudSlipLeg(
    val id: String = "",
    val matchId: String = "",
    val marketType: String = "body",
    val selection: String = "home",
    val lockedLine: Double = 0.0,
    val lockedOdds: Double = 1.90,
    val legOutcome: String = "pending",
    val matchLabel: String = "",
) {
    fun toMap(): Map<String, Any> = mapOf(
        "id" to id,
        "matchId" to matchId,
        "marketType" to marketType,
        "selection" to selection,
        "lockedLine" to lockedLine,
        "lockedOdds" to lockedOdds,
        "legOutcome" to legOutcome,
        "matchLabel" to matchLabel,
    )

    fun toEntity(slipId: String): PickLegEntity = PickLegEntity(
        id = id.ifBlank { "$slipId-$matchId" },
        slipId = slipId,
        matchId = matchId,
        marketType = marketType,
        selection = selection,
        lockedLine = lockedLine,
        lockedOdds = lockedOdds,
        legOutcome = legOutcome,
        matchLabel = matchLabel,
    )
}

@Keep
@IgnoreExtraProperties
data class CloudSlip(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userDisplayName: String = "",
    val betType: String = "body",
    val stakePoints: Long = 0L,
    val lockedMultiplier: Double = 1.0,
    val maxPayoutCap: Long = 500_000L,
    val potentialPayout: Long = 0L,
    val actualPayout: Long = 0L,
    val status: String = "pending",
    val idempotencyKey: String = "",
    val matchIds: List<String> = emptyList(),
    val legs: List<Map<String, Any?>> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun parsedLegs(): List<CloudSlipLeg> = legs.mapIndexed { idx, raw ->
        CloudSlipLeg(
            id = (raw["id"] as? String).orEmpty().ifBlank { "${id}_leg_$idx" },
            matchId = (raw["matchId"] as? String).orEmpty(),
            marketType = (raw["marketType"] as? String).orEmpty().ifBlank { "body" },
            selection = (raw["selection"] as? String).orEmpty().ifBlank { "home" },
            lockedLine = (raw["lockedLine"] as? Number)?.toDouble() ?: 0.0,
            lockedOdds = (raw["lockedOdds"] as? Number)?.toDouble() ?: 1.90,
            legOutcome = (raw["legOutcome"] as? String).orEmpty().ifBlank { "pending" },
            matchLabel = (raw["matchLabel"] as? String).orEmpty(),
        )
    }

    fun toSlipWithLegs(): SlipWithLegs {
        val slipEntity = PickSlipEntity(
            id = id,
            userId = userId,
            betType = betType,
            stakePoints = stakePoints,
            lockedMultiplier = lockedMultiplier,
            maxPayoutCap = maxPayoutCap,
            potentialPayout = potentialPayout,
            actualPayout = actualPayout,
            status = status,
            idempotencyKey = idempotencyKey,
            createdAt = createdAt?.toDate()?.time ?: 0L,
        )
        val legEntities = parsedLegs().map { it.toEntity(id) }
        return SlipWithLegs(slip = slipEntity, legs = legEntities)
    }
}

@Keep
@IgnoreExtraProperties
data class CloudLedgerEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val entryType: String = "adjustment",
    val deltaPoints: Long = 0L,
    val refId: String? = null,
    val note: String? = null,
    val idempotencyKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    fun toEntity(): PointLedgerEntity = PointLedgerEntity(
        id = id,
        userId = userId,
        entryType = entryType,
        deltaPoints = deltaPoints,
        refId = refId,
        note = note,
        idempotencyKey = idempotencyKey,
        createdAt = createdAt?.toDate()?.time ?: 0L,
    )
}

@Keep
@IgnoreExtraProperties
data class CloudAuditLog(
    @DocumentId val id: String = "",
    val adminUserId: String = "",
    val action: String = "",
    val targetId: String? = null,
    val idempotencyKey: String? = null,
    val payload: String = "{}",
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    fun toEntity(): AdminAuditLogEntity = AdminAuditLogEntity(
        id = id,
        adminUserId = adminUserId,
        action = action,
        targetId = targetId,
        idempotencyKey = idempotencyKey,
        payload = payload,
        createdAt = createdAt?.toDate()?.time ?: 0L,
    )
}
