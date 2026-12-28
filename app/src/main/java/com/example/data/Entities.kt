package com.example.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(
    tableName = "app_users",
    indices = [
        Index(value = ["username"], unique = true),
        Index(value = ["role", "is_active", "username"]),
    ],
)
data class UserEntity(
    @PrimaryKey val id: String,
    val username: String,
    @ColumnInfo(name = "password_hash") val passwordHash: String,
    val role: String, // "player" | "admin"
    @ColumnInfo(name = "point_balance") val pointBalance: Long,
    @ColumnInfo(name = "is_active") val isActive: Boolean = true,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
    tableName = "matches",
    indices = [
        Index(value = ["status", "kickoff_at"]),
        Index(value = ["kickoff_at"]),
    ],
)
data class MatchEntity(
    @PrimaryKey val id: String,
    val league: String,
    @ColumnInfo(name = "home_team") val homeTeam: String,
    @ColumnInfo(name = "away_team") val awayTeam: String,
    @ColumnInfo(name = "kickoff_at") val kickoffAt: Long,
    val status: String, // "scheduled" | "live" | "finished" | "void"
    @ColumnInfo(name = "home_score") val homeScore: Int? = null,
    @ColumnInfo(name = "away_score") val awayScore: Int? = null,
    @ColumnInfo(name = "settlement_version") val settlementVersion: Int = 0,
    @ColumnInfo(name = "body_line") val bodyLine: Double = 0.0,
    @ColumnInfo(name = "mm_odds_label") val mmOddsLabel: String = "0-90",
    @ColumnInfo(name = "ou_line") val ouLine: Double = 2.5,
    @ColumnInfo(name = "over_odds") val overOdds: Double = 1.90,
    @ColumnInfo(name = "under_odds") val underOdds: Double = 1.90,
    @ColumnInfo(name = "home_odds") val homeOdds: Double = 1.90,
    @ColumnInfo(name = "away_odds") val awayOdds: Double = 1.90,
    @ColumnInfo(name = "base_max_cap") val baseMaxCap: Long = 25_000L,
    @ColumnInfo(name = "home_exposure") val homeExposure: Long = 0L,
    @ColumnInfo(name = "away_exposure") val awayExposure: Long = 0L,
    @ColumnInfo(name = "over_exposure") val overExposure: Long = 0L,
    @ColumnInfo(name = "under_exposure") val underExposure: Long = 0L,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
    tableName = "bet_slips",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["user_id", "created_at"]),
        Index(value = ["status", "created_at"]),
        Index(value = ["created_at"]),
        Index(value = ["idempotency_key"], unique = true),
    ],
)
data class PickSlipEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "bet_type") val betType: String, // "body" | "ou" | "mix"
    @ColumnInfo(name = "stake_points") val stakePoints: Long,
    @ColumnInfo(name = "locked_multiplier") val lockedMultiplier: Double,
    @ColumnInfo(name = "max_payout_cap") val maxPayoutCap: Long = 500_000L,
    @ColumnInfo(name = "potential_payout") val potentialPayout: Long,
    @ColumnInfo(name = "actual_payout") val actualPayout: Long = 0L,
    val status: String, // "pending" | "won" | "half_won" | "lost" | "half_lost" | "refund" | "void" | "flagged"
    @ColumnInfo(name = "idempotency_key") val idempotencyKey: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
    tableName = "bet_legs",
    foreignKeys = [
        ForeignKey(
            entity = PickSlipEntity::class,
            parentColumns = ["id"],
            childColumns = ["slip_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = MatchEntity::class,
            parentColumns = ["id"],
            childColumns = ["match_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["slip_id", "match_id"], unique = true),
        Index(value = ["match_id", "leg_outcome"]),
        Index(value = ["leg_outcome"]),
    ],
)
data class PickLegEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "slip_id") val slipId: String,
    @ColumnInfo(name = "match_id") val matchId: String,
    @ColumnInfo(name = "market_type") val marketType: String, // "body" | "ou"
    val selection: String, // "home" | "away" | "over" | "under"
    @ColumnInfo(name = "locked_line") val lockedLine: Double,
    @ColumnInfo(name = "locked_odds") val lockedOdds: Double,
    @ColumnInfo(name = "leg_outcome") val legOutcome: String = "pending",
    @ColumnInfo(name = "match_label") val matchLabel: String = "",
)

@Entity(
    tableName = "point_ledger",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["user_id", "created_at"]),
        Index(value = ["entry_type", "created_at"]),
        Index(value = ["ref_id"]),
        Index(value = ["created_at"]),
        Index(value = ["idempotency_key"], unique = true),
    ],
)
data class PointLedgerEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "entry_type") val entryType: String, // "admin_grant" | "admin_deduct" | "pick_entry" | "pick_return" | "refund" | "adjustment"
    @ColumnInfo(name = "delta_points") val deltaPoints: Long,
    @ColumnInfo(name = "ref_id") val refId: String? = null,
    val note: String? = null,
    @ColumnInfo(name = "idempotency_key") val idempotencyKey: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
    tableName = "admin_audit_logs",
    indices = [
        Index(value = ["admin_user_id"]),
        Index(value = ["target_id"]),
        Index(value = ["created_at"]),
        Index(value = ["action", "idempotency_key"], unique = true),
    ],
)
data class AdminAuditLogEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "admin_user_id") val adminUserId: String,
    val action: String,
    @ColumnInfo(name = "target_id") val targetId: String? = null,
    @ColumnInfo(name = "idempotency_key") val idempotencyKey: String? = null,
    val payload: String = "{}",
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

data class SlipWithLegs(
    @Embedded val slip: PickSlipEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "slip_id",
    )
    val legs: List<PickLegEntity>,
)

data class PickSelectionInput(
    val matchId: String,
    val matchLabel: String,
    val marketType: String, // "body" | "ou"
    val selection: String, // "home" | "away" | "over" | "under"
    val lockedLine: Double,
    val lockedOdds: Double,
    val mmOddsLabel: String = "",
)

data class AtomicResult<T>(
    val success: Boolean,
    val data: T? = null,
    val message: String,
    val wasDuplicate: Boolean = false,
)
