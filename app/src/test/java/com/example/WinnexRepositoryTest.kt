package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.MatchEntity
import com.example.data.PickSelectionInput
import com.example.data.UserEntity
import com.example.data.WinnexDatabase
import com.example.data.WinnexRepository
import com.example.domain.PasswordHasher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WinnexRepositoryTest {

    private lateinit var db: WinnexDatabase
    private lateinit var repo: WinnexRepository
    private val fixedNow = 1_800_000_000_000L

    @Before
    fun setup() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, WinnexDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = WinnexRepository(db, clockMs = { fixedNow })

        val dao = db.winnexDao()
        dao.insertUser(
            UserEntity(
                id = "u_admin",
                username = "admin",
                passwordHash = PasswordHasher.hash("admin123"),
                role = "admin",
                pointBalance = 0L,
                isActive = true,
                createdAt = fixedNow,
            ),
        )
        dao.insertUser(
            UserEntity(
                id = "u_player",
                username = "tester",
                passwordHash = PasswordHasher.hash("pass123"),
                role = "player",
                pointBalance = 10_000L,
                isActive = true,
                createdAt = fixedNow,
            ),
        )
        dao.insertMatch(
            MatchEntity(
                id = "m_1",
                league = "Premier League",
                homeTeam = "Arsenal",
                awayTeam = "Chelsea",
                kickoffAt = fixedNow + 3_600_000L,
                status = "scheduled",
                bodyLine = -0.75,
                mmOddsLabel = "1-80",
                ouLine = 2.75,
                overOdds = 1.90,
                underOdds = 1.90,
                homeOdds = 1.90,
                awayOdds = 1.90,
                baseMaxCap = 25_000L,
                createdAt = fixedNow,
            ),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `placePickAtomic is idempotent with same idempotencyKey`() = runTest {
        val leg = PickSelectionInput(
            matchId = "m_1",
            matchLabel = "Arsenal vs Chelsea",
            marketType = "body",
            selection = "home",
            lockedLine = -0.75,
            lockedOdds = 1.90,
        )
        val first = repo.placePickAtomic(
            userId = "u_player",
            betType = "body",
            stakePoints = 1_000L,
            legs = listOf(leg),
            idempotencyKey = "idem-slip-1",
        )
        val second = repo.placePickAtomic(
            userId = "u_player",
            betType = "body",
            stakePoints = 1_000L,
            legs = listOf(leg),
            idempotencyKey = "idem-slip-1",
        )

        assertTrue(first.success)
        assertFalse(first.wasDuplicate)
        assertTrue(second.success)
        assertTrue(second.wasDuplicate)
        assertEquals(9_000L, repo.getUserById("u_player")!!.pointBalance)
    }

    @Test
    fun `resettleMatchAtomic is idempotent and posts compensating delta`() = runTest {
        val leg = PickSelectionInput(
            matchId = "m_1",
            matchLabel = "Arsenal vs Chelsea",
            marketType = "body",
            selection = "home",
            lockedLine = -0.75,
            lockedOdds = 1.90,
        )
        repo.placePickAtomic("u_player", "body", 1_000L, legs = listOf(leg), idempotencyKey = "slip-r1")
        // Balance = 9_000

        // Settle FT 2-1 -> half_win on -0.75 => payout = 1_450 -> balance = 10_450
        val settled = repo.settleMatchAtomic("u_admin", "m_1", 2, 1, idempotencyKey = "settle-k1")
        assertTrue(settled.success)
        assertEquals(10_450L, repo.getUserById("u_player")!!.pointBalance)

        // Re-settle to FT 1-1 -> full_loss => payout = 0, delta = -1_450 -> balance = 9_000
        val res1 = repo.resettleMatchAtomic("u_admin", "m_1", 1, 1, "VAR correction", idempotencyKey = "resettle-k1")
        val res2 = repo.resettleMatchAtomic("u_admin", "m_1", 1, 1, "VAR correction", idempotencyKey = "resettle-k1")

        assertTrue(res1.success)
        assertFalse(res1.wasDuplicate)
        assertTrue(res2.success)
        assertTrue(res2.wasDuplicate)
        assertEquals(9_000L, repo.getUserById("u_player")!!.pointBalance)
    }

    @Test
    fun `voidMatchAtomic refunds single stake cleanly`() = runTest {
        val leg = PickSelectionInput(
            matchId = "m_1",
            matchLabel = "Arsenal vs Chelsea",
            marketType = "ou",
            selection = "over",
            lockedLine = 2.75,
            lockedOdds = 1.90,
        )
        repo.placePickAtomic("u_player", "ou", 2_000L, legs = listOf(leg), idempotencyKey = "slip-v1")
        assertEquals(8_000L, repo.getUserById("u_player")!!.pointBalance)

        val voided = repo.voidMatchAtomic("u_admin", "m_1", "Heavy storm", idempotencyKey = "void-k1")
        assertTrue(voided.success)
        assertEquals(10_000L, repo.getUserById("u_player")!!.pointBalance)
    }

    @Test
    fun `batch settlement accumulates multiple slips for same user and enforces audit idempotency`() = runTest {
        val bodyLeg = PickSelectionInput(
            matchId = "m_1",
            matchLabel = "Arsenal vs Chelsea",
            marketType = "body",
            selection = "home",
            lockedLine = -0.75,
            lockedOdds = 1.90,
        )
        val ouLeg = PickSelectionInput(
            matchId = "m_1",
            matchLabel = "Arsenal vs Chelsea",
            marketType = "ou",
            selection = "over",
            lockedLine = 2.75,
            lockedOdds = 1.90,
        )

        repo.placePickAtomic("u_player", "body", 1_000L, legs = listOf(bodyLeg), idempotencyKey = "batch-body-1")
        repo.placePickAtomic("u_player", "ou", 2_000L, legs = listOf(ouLeg), idempotencyKey = "batch-ou-1")
        // Balance = 10_000 - 1_000 - 2_000 = 7_000

        // FT 2-1 => Body (-0.75 home) half_win = 1_450; O/U (2.75 over, total 3) half_win = 2_900
        // Expected final balance = 7_000 + 1_450 + 2_900 = 11_350
        val first = repo.settleMatchAtomic("u_admin", "m_1", 2, 1, idempotencyKey = "batch-settle-k1")
        val duplicate = repo.settleMatchAtomic("u_admin", "m_1", 2, 1, idempotencyKey = "batch-settle-k1")

        assertTrue(first.success)
        assertFalse(first.wasDuplicate)
        assertTrue(duplicate.success)
        assertTrue(duplicate.wasDuplicate)
        assertEquals(11_350L, repo.getUserById("u_player")!!.pointBalance)
    }

    @Test
    fun `migrations 1 to 2 to 3 pass Room schema validation with all indexes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migration_1_to_3.db"
        context.deleteDatabase(dbName)

        // Build exact v1 tables manually (without v2/v3 indexes or admin_audit_logs.idempotency_key)
        val rawDb = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(dbName), null)
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `app_users` (`id` TEXT NOT NULL, `username` TEXT NOT NULL, `password_hash` TEXT NOT NULL, `role` TEXT NOT NULL, `point_balance` INTEGER NOT NULL, `is_active` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        rawDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_app_users_username` ON `app_users` (`username`)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `matches` (`id` TEXT NOT NULL, `league` TEXT NOT NULL, `home_team` TEXT NOT NULL, `away_team` TEXT NOT NULL, `kickoff_at` INTEGER NOT NULL, `status` TEXT NOT NULL, `home_score` INTEGER, `away_score` INTEGER, `settlement_version` INTEGER NOT NULL, `body_line` REAL NOT NULL, `mm_odds_label` TEXT NOT NULL, `ou_line` REAL NOT NULL, `over_odds` REAL NOT NULL, `under_odds` REAL NOT NULL, `home_odds` REAL NOT NULL, `away_odds` REAL NOT NULL, `base_max_cap` INTEGER NOT NULL, `home_exposure` INTEGER NOT NULL, `away_exposure` INTEGER NOT NULL, `over_exposure` INTEGER NOT NULL, `under_exposure` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `bet_slips` (`id` TEXT NOT NULL, `user_id` TEXT NOT NULL, `bet_type` TEXT NOT NULL, `stake_points` INTEGER NOT NULL, `locked_multiplier` REAL NOT NULL, `max_payout_cap` INTEGER NOT NULL, `potential_payout` INTEGER NOT NULL, `actual_payout` INTEGER NOT NULL, `status` TEXT NOT NULL, `idempotency_key` TEXT NOT NULL, `created_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`user_id`) REFERENCES `app_users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
        rawDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_bet_slips_idempotency_key` ON `bet_slips` (`idempotency_key`)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `bet_legs` (`id` TEXT NOT NULL, `slip_id` TEXT NOT NULL, `match_id` TEXT NOT NULL, `market_type` TEXT NOT NULL, `selection` TEXT NOT NULL, `locked_line` REAL NOT NULL, `locked_odds` REAL NOT NULL, `leg_outcome` TEXT NOT NULL, `match_label` TEXT NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`slip_id`) REFERENCES `bet_slips`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`match_id`) REFERENCES `matches`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
        rawDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_bet_legs_slip_id_match_id` ON `bet_legs` (`slip_id`, `match_id`)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_bet_legs_match_id` ON `bet_legs` (`match_id`)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `point_ledger` (`id` TEXT NOT NULL, `user_id` TEXT NOT NULL, `entry_type` TEXT NOT NULL, `delta_points` INTEGER NOT NULL, `ref_id` TEXT, `note` TEXT, `idempotency_key` TEXT NOT NULL, `created_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`user_id`) REFERENCES `app_users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
        rawDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_point_ledger_idempotency_key` ON `point_ledger` (`idempotency_key`)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `admin_audit_logs` (`id` TEXT NOT NULL, `admin_user_id` TEXT NOT NULL, `action` TEXT NOT NULL, `target_id` TEXT, `payload` TEXT NOT NULL, `created_at` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        rawDb.version = 1
        rawDb.close()

        val migrated = Room.databaseBuilder(context, WinnexDatabase::class.java, dbName)
            .addMigrations(WinnexDatabase.MIGRATION_1_2, WinnexDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()

        // Forces Room to run MIGRATION_1_2 -> MIGRATION_2_3 and validate every table, column, and index
        val cursor = migrated.openHelper.writableDatabase.query("SELECT COUNT(*) FROM matches")
        assertTrue(cursor.moveToFirst())
        assertEquals(0, cursor.getInt(0))
        cursor.close()
        migrated.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `bootstrapOwnerAdmin creates owner once on empty db and blocks overwrite`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val emptyDb = Room.inMemoryDatabaseBuilder(context, WinnexDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val freshRepo = WinnexRepository(emptyDb, clockMs = { fixedNow })

        assertFalse(freshRepo.hasAnyUsers())
        val first = freshRepo.bootstrapOwnerAdmin("clubowner", "StrongPass99")
        val second = freshRepo.bootstrapOwnerAdmin("attacker", "AnotherPass99")

        assertTrue(first.success)
        assertEquals("admin", first.data!!.role)
        assertTrue(freshRepo.hasAnyUsers())
        assertFalse(second.success)

        emptyDb.close()
    }

    @Test
    fun `changeOwnPassword verifies current password and updates hash`() = runTest {
        val wrong = repo.changeOwnPassword("u_player", "wrongpass", "newpass123")
        assertFalse(wrong.success)

        val changed = repo.changeOwnPassword("u_player", "pass123", "newpass123")
        assertTrue(changed.success)

        assertFalse(repo.authenticate("tester", "pass123").success)
        assertTrue(repo.authenticate("tester", "newpass123").success)
    }

    @Test
    fun `deleteMatchIfNoSlips deletes empty match and blocks match with locked slip`() = runTest {
        val emptyMatch = MatchEntity(
            id = "m_empty",
            league = "Premier League",
            homeTeam = "Liverpool",
            awayTeam = "Everton",
            kickoffAt = fixedNow + 7_200_000L,
            status = "scheduled",
            createdAt = fixedNow,
        )
        repo.createMatch("u_admin", emptyMatch)
        val deleted = repo.deleteMatchIfNoSlips("u_admin", "m_empty")
        assertTrue(deleted.success)

        val leg = PickSelectionInput(
            matchId = "m_1",
            matchLabel = "Arsenal vs Chelsea",
            marketType = "body",
            selection = "home",
            lockedLine = -0.75,
            lockedOdds = 1.90,
        )
        repo.placePickAtomic("u_player", "body", 500L, legs = listOf(leg), idempotencyKey = "lock-del-1")
        val blocked = repo.deleteMatchIfNoSlips("u_admin", "m_1")
        assertFalse(blocked.success)
    }
}
