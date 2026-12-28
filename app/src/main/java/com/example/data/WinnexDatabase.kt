package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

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
