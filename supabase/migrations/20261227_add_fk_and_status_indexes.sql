-- Winnex Supabase (PostgreSQL) Index Migration
-- Adds indexes for foreign keys, frequently queried status/type columns,
-- and hot sorting/partial-filter paths matching the app schema.
-- Safe to run multiple times (idempotent via IF NOT EXISTS).

-- ---------------------------------------------------------------------------
-- 1. app_users
-- ---------------------------------------------------------------------------
CREATE INDEX IF NOT EXISTS idx_app_users_role_is_active_username
    ON app_users (role, is_active, username);

CREATE INDEX IF NOT EXISTS idx_app_users_active_players
    ON app_users (username)
    WHERE is_active = true AND role = 'player';

-- ---------------------------------------------------------------------------
-- 2. matches
-- ---------------------------------------------------------------------------
CREATE INDEX IF NOT EXISTS idx_matches_status_kickoff_at
    ON matches (status, kickoff_at ASC);

CREATE INDEX IF NOT EXISTS idx_matches_kickoff_at
    ON matches (kickoff_at ASC);

-- Hot path: open/scheduled matches awaiting kickoff lock or settlement
CREATE INDEX IF NOT EXISTS idx_matches_scheduled_kickoff_at
    ON matches (kickoff_at ASC)
    WHERE status = 'scheduled';

-- ---------------------------------------------------------------------------
-- 3. bet_slips (FK: user_id -> app_users.id)
-- ---------------------------------------------------------------------------
CREATE INDEX IF NOT EXISTS idx_bet_slips_user_id_created_at
    ON bet_slips (user_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_bet_slips_status_created_at
    ON bet_slips (status, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_bet_slips_created_at
    ON bet_slips (created_at DESC);

-- Hot path: admin exposure and pending settlement scans
CREATE INDEX IF NOT EXISTS idx_bet_slips_pending_created_at
    ON bet_slips (created_at DESC)
    WHERE status = 'pending';

-- ---------------------------------------------------------------------------
-- 4. bet_legs (FKs: slip_id -> bet_slips.id, match_id -> matches.id)
-- Note: UNIQUE (slip_id, match_id) already indexes slip_id as leading column.
-- ---------------------------------------------------------------------------
CREATE INDEX IF NOT EXISTS idx_bet_legs_match_id_leg_outcome
    ON bet_legs (match_id, leg_outcome);

CREATE INDEX IF NOT EXISTS idx_bet_legs_leg_outcome
    ON bet_legs (leg_outcome);

-- Hot path: settling or voiding all pending legs for a specific match
CREATE INDEX IF NOT EXISTS idx_bet_legs_pending_match_id
    ON bet_legs (match_id)
    WHERE leg_outcome = 'pending';

-- ---------------------------------------------------------------------------
-- 5. point_ledger (FK: user_id -> app_users.id)
-- ---------------------------------------------------------------------------
CREATE INDEX IF NOT EXISTS idx_point_ledger_user_id_created_at
    ON point_ledger (user_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_point_ledger_entry_type_created_at
    ON point_ledger (entry_type, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_point_ledger_ref_id
    ON point_ledger (ref_id)
    WHERE ref_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_point_ledger_created_at
    ON point_ledger (created_at DESC);

-- ---------------------------------------------------------------------------
-- 6. admin_audit_logs (FK: admin_user_id -> app_users.id)
-- ---------------------------------------------------------------------------
CREATE INDEX IF NOT EXISTS idx_admin_audit_logs_admin_user_id
    ON admin_audit_logs (admin_user_id);

CREATE INDEX IF NOT EXISTS idx_admin_audit_logs_target_id
    ON admin_audit_logs (target_id)
    WHERE target_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_admin_audit_logs_created_at
    ON admin_audit_logs (created_at DESC);

CREATE UNIQUE INDEX IF NOT EXISTS idx_admin_audit_logs_action_idempotency_key
    ON admin_audit_logs (action, idempotency_key)
    WHERE idempotency_key IS NOT NULL;
