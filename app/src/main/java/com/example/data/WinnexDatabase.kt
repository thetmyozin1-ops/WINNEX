package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.domain.PasswordHasher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

@Database(
    entities = [
        UserEntity::class,
        MatchEntity::class,
        PickSlipEntity::class,
        PickLegEntity::class,
        PointLedgerEntity::class,
        AdminAuditLogEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class WinnexDatabase : RoomDatabase() {
    abstract fun winnexDao(): WinnexDao

    companion object {
        @Volatile
        private var INSTANCE: WinnexDatabase? = null

        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_matches_status_kickoff_at ON matches (status, kickoff_at)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_matches_kickoff_at ON matches (kickoff_at)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_bet_slips_user_id_created_at ON bet_slips (user_id, created_at)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_bet_slips_status ON bet_slips (status)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_point_ledger_user_id_created_at ON point_ledger (user_id, created_at)")
                db.execSQL("ALTER TABLE admin_audit_logs ADD COLUMN idempotency_key TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_admin_audit_logs_admin_user_id ON admin_audit_logs (admin_user_id)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_admin_audit_logs_created_at ON admin_audit_logs (created_at)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_admin_audit_logs_action_idempotency_key ON admin_audit_logs (action, idempotency_key)")
            }
        }

        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Users: role/status filter & sorted listing
                db.execSQL("CREATE INDEX IF NOT EXISTS index_app_users_role_is_active_username ON app_users (role, is_active, username)")

                // Slips: replace narrow status index with status+created_at, add created_at sort index
                db.execSQL("DROP INDEX IF EXISTS index_bet_slips_status")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_bet_slips_status_created_at ON bet_slips (status, created_at)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_bet_slips_created_at ON bet_slips (created_at)")

                // Legs: replace narrow match_id index with match_id+leg_outcome, add leg_outcome index
                db.execSQL("DROP INDEX IF EXISTS index_bet_legs_match_id")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_bet_legs_match_id_leg_outcome ON bet_legs (match_id, leg_outcome)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_bet_legs_leg_outcome ON bet_legs (leg_outcome)")

                // Ledger: entry_type+created_at, ref_id lookup, and global created_at sort
                db.execSQL("CREATE INDEX IF NOT EXISTS index_point_ledger_entry_type_created_at ON point_ledger (entry_type, created_at)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_point_ledger_ref_id ON point_ledger (ref_id)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_point_ledger_created_at ON point_ledger (created_at)")

                // Audit logs: defensive admin_user_id index (for DBs migrated on earlier v2) + target_id lookup
                db.execSQL("CREATE INDEX IF NOT EXISTS index_admin_audit_logs_admin_user_id ON admin_audit_logs (admin_user_id)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_admin_audit_logs_target_id ON admin_audit_logs (target_id)")
            }
        }

        fun getInstance(context: Context): WinnexDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    WinnexDatabase::class.java,
                    "winnex_predictor.db",
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

object SeedData {
    const val DEMO_PLAYER_ID = "user_player_demo"
    const val DEMO_PLAYER_USERNAME = "koko"
    const val DEMO_PLAYER_PASS = "winnex123"

    const val DEMO_PLAYER2_ID = "user_player_aye"
    const val DEMO_PLAYER2_USERNAME = "ayemin"
    const val DEMO_PLAYER2_PASS = "winnex123"

    const val DEMO_ADMIN_ID = "user_admin_demo"
    const val DEMO_ADMIN_USERNAME = "admin"
    const val DEMO_ADMIN_PASS = "admin123"

    suspend fun ensureSeeded(db: WinnexDatabase, nowMs: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        val dao = db.winnexDao()
        if (dao.getUserCount() > 0) return@withContext

        // Hash passwords off the DB transaction lock and in parallel (unique salt per user)
        val (adminHash, player1Hash, player2Hash) = coroutineScope {
            val a = async(Dispatchers.Default) { PasswordHasher.hash(DEMO_ADMIN_PASS) }
            val p1 = async(Dispatchers.Default) { PasswordHasher.hash(DEMO_PLAYER_PASS) }
            val p2 = async(Dispatchers.Default) { PasswordHasher.hash(DEMO_PLAYER2_PASS) }
            Triple(a.await(), p1.await(), p2.await())
        }

        val hour = 60L * 60L * 1000L
        db.withTransaction {
            if (dao.getUserCount() > 0) return@withTransaction
            val users = listOf(
                UserEntity(
                    id = DEMO_ADMIN_ID,
                    username = DEMO_ADMIN_USERNAME,
                    passwordHash = adminHash,
                    role = "admin",
                    pointBalance = 0L,
                    isActive = true,
                    createdAt = nowMs - 14 * 24 * hour,
                ),
                UserEntity(
                    id = DEMO_PLAYER_ID,
                    username = DEMO_PLAYER_USERNAME,
                    passwordHash = player1Hash,
                    role = "player",
                    pointBalance = 48_500L,
                    isActive = true,
                    createdAt = nowMs - 10 * 24 * hour,
                ),
                UserEntity(
                    id = DEMO_PLAYER2_ID,
                    username = DEMO_PLAYER2_USERNAME,
                    passwordHash = player2Hash,
                    role = "player",
                    pointBalance = 32_000L,
                    isActive = true,
                    createdAt = nowMs - 7 * 24 * hour,
                ),
            )
            dao.insertUsersIgnore(users)

            val matches = listOf(
                MatchEntity(
                    id = "m_epl_ars_che",
                    league = "Premier League",
                    homeTeam = "Arsenal",
                    awayTeam = "Chelsea",
                    kickoffAt = nowMs + 3 * hour,
                    status = "scheduled",
                    bodyLine = -0.75,
                    mmOddsLabel = "1-80",
                    ouLine = 2.75,
                    overOdds = 1.92,
                    underOdds = 1.90,
                    homeOdds = 1.94,
                    awayOdds = 1.88,
                    baseMaxCap = 30_000L,
                    homeExposure = 18_500L,
                    awayExposure = 6_200L,
                    overExposure = 9_400L,
                    underExposure = 7_800L,
                    createdAt = nowMs - 24 * hour,
                ),
                MatchEntity(
                    id = "m_epl_liv_mci",
                    league = "Premier League",
                    homeTeam = "Liverpool",
                    awayTeam = "Man City",
                    kickoffAt = nowMs + 6 * hour,
                    status = "scheduled",
                    bodyLine = -0.25,
                    mmOddsLabel = "0-90",
                    ouLine = 3.0,
                    overOdds = 1.95,
                    underOdds = 1.87,
                    homeOdds = 1.91,
                    awayOdds = 1.91,
                    baseMaxCap = 35_000L,
                    homeExposure = 11_000L,
                    awayExposure = 10_500L,
                    overExposure = 14_200L,
                    underExposure = 5_100L,
                    createdAt = nowMs - 22 * hour,
                ),
                MatchEntity(
                    id = "m_mnl_ygn_shn",
                    league = "Myanmar National League",
                    homeTeam = "Yangon Utd",
                    awayTeam = "Shan Utd",
                    kickoffAt = nowMs + 9 * hour,
                    status = "scheduled",
                    bodyLine = 0.0,
                    mmOddsLabel = "0+50",
                    ouLine = 2.5,
                    overOdds = 1.88,
                    underOdds = 1.94,
                    homeOdds = 1.90,
                    awayOdds = 1.92,
                    baseMaxCap = 20_000L,
                    homeExposure = 6_000L,
                    awayExposure = 5_800L,
                    overExposure = 4_200L,
                    underExposure = 3_900L,
                    createdAt = nowMs - 20 * hour,
                ),
                MatchEntity(
                    id = "m_lal_rma_bar",
                    league = "La Liga",
                    homeTeam = "Real Madrid",
                    awayTeam = "Barcelona",
                    kickoffAt = nowMs + 18 * hour,
                    status = "scheduled",
                    bodyLine = -0.5,
                    mmOddsLabel = "1+50",
                    ouLine = 2.75,
                    overOdds = 1.89,
                    underOdds = 1.93,
                    homeOdds = 1.93,
                    awayOdds = 1.89,
                    baseMaxCap = 40_000L,
                    homeExposure = 22_000L,
                    awayExposure = 19_000L,
                    overExposure = 12_500L,
                    underExposure = 11_000L,
                    createdAt = nowMs - 18 * hour,
                ),
                MatchEntity(
                    id = "m_ucl_bay_int",
                    league = "UEFA Champions League",
                    homeTeam = "Bayern Munich",
                    awayTeam = "Inter Milan",
                    kickoffAt = nowMs + 28 * hour,
                    status = "scheduled",
                    bodyLine = -1.25,
                    mmOddsLabel = "2-80",
                    ouLine = 3.0,
                    overOdds = 1.92,
                    underOdds = 1.90,
                    homeOdds = 1.95,
                    awayOdds = 1.87,
                    baseMaxCap = 30_000L,
                    homeExposure = 16_000L,
                    awayExposure = 4_500L,
                    overExposure = 7_500L,
                    underExposure = 6_900L,
                    createdAt = nowMs - 16 * hour,
                ),
                MatchEntity(
                    id = "m_ser_mil_juv",
                    league = "Serie A",
                    homeTeam = "AC Milan",
                    awayTeam = "Juventus",
                    kickoffAt = nowMs - 1 * hour,
                    status = "scheduled",
                    bodyLine = -0.25,
                    mmOddsLabel = "0-85",
                    ouLine = 2.25,
                    overOdds = 1.91,
                    underOdds = 1.91,
                    homeOdds = 1.90,
                    awayOdds = 1.92,
                    baseMaxCap = 25_000L,
                    homeExposure = 7_000L,
                    awayExposure = 6_500L,
                    overExposure = 5_000L,
                    underExposure = 4_800L,
                    createdAt = nowMs - 30 * hour,
                ),
                MatchEntity(
                    id = "m_epl_tot_new",
                    league = "Premier League",
                    homeTeam = "Tottenham",
                    awayTeam = "Newcastle",
                    kickoffAt = nowMs - 14 * hour,
                    status = "finished",
                    homeScore = 2,
                    awayScore = 1,
                    settlementVersion = 1,
                    bodyLine = -0.75,
                    mmOddsLabel = "1-80",
                    ouLine = 2.75,
                    overOdds = 1.90,
                    underOdds = 1.92,
                    homeOdds = 1.92,
                    awayOdds = 1.90,
                    baseMaxCap = 25_000L,
                    homeExposure = 8_000L,
                    awayExposure = 7_200L,
                    overExposure = 9_100L,
                    underExposure = 4_300L,
                    createdAt = nowMs - 48 * hour,
                ),
            )
            dao.insertMatchesIgnore(matches)

            val slips = listOf(
                PickSlipEntity(
                    id = "slip_seed_settled_1",
                    userId = DEMO_PLAYER_ID,
                    betType = "body",
                    stakePoints = 2_000L,
                    lockedMultiplier = 1.92,
                    maxPayoutCap = 500_000L,
                    potentialPayout = 3_840L,
                    actualPayout = 2_920L,
                    status = "half_won",
                    idempotencyKey = "seed-slip-1",
                    createdAt = nowMs - 16 * hour,
                ),
                PickSlipEntity(
                    id = "slip_seed_pending_2",
                    userId = DEMO_PLAYER_ID,
                    betType = "mix",
                    stakePoints = 1_500L,
                    lockedMultiplier = 1.94 * 1.95,
                    maxPayoutCap = 500_000L,
                    potentialPayout = 5_675L,
                    actualPayout = 0L,
                    status = "pending",
                    idempotencyKey = "seed-slip-2",
                    createdAt = nowMs - 2 * hour,
                ),
                PickSlipEntity(
                    id = "slip_seed_aye_1",
                    userId = DEMO_PLAYER2_ID,
                    betType = "ou",
                    stakePoints = 3_000L,
                    lockedMultiplier = 1.90,
                    maxPayoutCap = 500_000L,
                    potentialPayout = 5_700L,
                    actualPayout = 4_350L,
                    status = "half_won",
                    idempotencyKey = "seed-slip-aye-1",
                    createdAt = nowMs - 15 * hour,
                ),
            )
            dao.insertSlipsIgnore(slips)

            val legs = listOf(
                PickLegEntity(
                    id = "leg_seed_1",
                    slipId = "slip_seed_settled_1",
                    matchId = "m_epl_tot_new",
                    marketType = "body",
                    selection = "home",
                    lockedLine = -0.75,
                    lockedOdds = 1.92,
                    legOutcome = "half_win",
                    matchLabel = "Tottenham vs Newcastle",
                ),
                PickLegEntity(
                    id = "leg_seed_2a",
                    slipId = "slip_seed_pending_2",
                    matchId = "m_epl_ars_che",
                    marketType = "body",
                    selection = "home",
                    lockedLine = -0.75,
                    lockedOdds = 1.94,
                    legOutcome = "pending",
                    matchLabel = "Arsenal vs Chelsea",
                ),
                PickLegEntity(
                    id = "leg_seed_2b",
                    slipId = "slip_seed_pending_2",
                    matchId = "m_epl_liv_mci",
                    marketType = "ou",
                    selection = "over",
                    lockedLine = 3.0,
                    lockedOdds = 1.95,
                    legOutcome = "pending",
                    matchLabel = "Liverpool vs Man City",
                ),
                PickLegEntity(
                    id = "leg_seed_aye_1",
                    slipId = "slip_seed_aye_1",
                    matchId = "m_epl_tot_new",
                    marketType = "ou",
                    selection = "over",
                    lockedLine = 2.75,
                    lockedOdds = 1.90,
                    legOutcome = "half_win",
                    matchLabel = "Tottenham vs Newcastle",
                ),
            )
            dao.insertLegsIgnore(legs)

            val ledger = listOf(
                PointLedgerEntity(
                    id = "ldg_seed_1",
                    userId = DEMO_PLAYER_ID,
                    entryType = "admin_grant",
                    deltaPoints = 50_000L,
                    refId = "INIT-CLUB-01",
                    note = "Initial virtual club points",
                    idempotencyKey = "seed-ldg-1",
                    createdAt = nowMs - 10 * 24 * hour,
                ),
                PointLedgerEntity(
                    id = "ldg_seed_2",
                    userId = DEMO_PLAYER_ID,
                    entryType = "pick_entry",
                    deltaPoints = -2_000L,
                    refId = "slip_seed_settled_1",
                    note = "Body pick: Tottenham (-0.75)",
                    idempotencyKey = "seed-ldg-2",
                    createdAt = nowMs - 16 * hour,
                ),
                PointLedgerEntity(
                    id = "ldg_seed_3",
                    userId = DEMO_PLAYER_ID,
                    entryType = "pick_return",
                    deltaPoints = 2_920L,
                    refId = "slip_seed_settled_1",
                    note = "Settled half_won (FT 2-1)",
                    idempotencyKey = "seed-ldg-3",
                    createdAt = nowMs - 12 * hour,
                ),
                PointLedgerEntity(
                    id = "ldg_seed_4",
                    userId = DEMO_PLAYER_ID,
                    entryType = "pick_entry",
                    deltaPoints = -1_500L,
                    refId = "slip_seed_pending_2",
                    note = "Mix slip (2 legs)",
                    idempotencyKey = "seed-ldg-4",
                    createdAt = nowMs - 2 * hour,
                ),
                PointLedgerEntity(
                    id = "ldg_seed_5",
                    userId = DEMO_PLAYER_ID,
                    entryType = "admin_deduct",
                    deltaPoints = -920L,
                    refId = "CLUB-RESET-02",
                    note = "Monthly club rebalance",
                    idempotencyKey = "seed-ldg-5",
                    createdAt = nowMs - 1 * hour,
                ),
                PointLedgerEntity(
                    id = "ldg_seed_aye_1",
                    userId = DEMO_PLAYER2_ID,
                    entryType = "admin_grant",
                    deltaPoints = 30_650L,
                    refId = "INIT-CLUB-02",
                    note = "Initial virtual club points",
                    idempotencyKey = "seed-ldg-aye-1",
                    createdAt = nowMs - 7 * 24 * hour,
                ),
                PointLedgerEntity(
                    id = "ldg_seed_aye_2",
                    userId = DEMO_PLAYER2_ID,
                    entryType = "pick_entry",
                    deltaPoints = -3_000L,
                    refId = "slip_seed_aye_1",
                    note = "O/U pick: Over 2.75",
                    idempotencyKey = "seed-ldg-aye-2",
                    createdAt = nowMs - 15 * hour,
                ),
                PointLedgerEntity(
                    id = "ldg_seed_aye_3",
                    userId = DEMO_PLAYER2_ID,
                    entryType = "pick_return",
                    deltaPoints = 4_350L,
                    refId = "slip_seed_aye_1",
                    note = "Settled half_won (FT 2-1)",
                    idempotencyKey = "seed-ldg-aye-3",
                    createdAt = nowMs - 12 * hour,
                ),
            )
            dao.insertLedgerIgnore(ledger)

            val audits = listOf(
                AdminAuditLogEntity(
                    id = "aud_seed_1",
                    adminUserId = DEMO_ADMIN_ID,
                    action = "SETTLE_MATCH",
                    targetId = "m_epl_tot_new",
                    payload = """{"score":"2-1","version":1,"slips":2}""",
                    createdAt = nowMs - 12 * hour,
                ),
            )
            dao.insertAuditLogsIgnore(audits)
        }
    }
}
