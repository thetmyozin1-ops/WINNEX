package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WinnexDao {
    // Users
    @Query("SELECT * FROM app_users ORDER BY role ASC, username ASC")
    fun observeAllUsers(): Flow<List<UserEntity>>

    @Query("SELECT * FROM app_users WHERE id = :userId LIMIT 1")
    fun observeUserById(userId: String): Flow<UserEntity?>

    @Query("SELECT * FROM app_users WHERE id = :userId LIMIT 1")
    suspend fun getUserById(userId: String): UserEntity?

    @Query("SELECT * FROM app_users WHERE LOWER(username) = LOWER(:username) LIMIT 1")
    suspend fun getUserByUsername(username: String): UserEntity?

    @Query("SELECT COUNT(*) FROM app_users")
    suspend fun getUserCount(): Int

    @Query("SELECT COUNT(*) FROM app_users")
    fun observeUserCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertUser(user: UserEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertUsersIgnore(users: List<UserEntity>)

    @Query("SELECT * FROM app_users WHERE id IN (:userIds)")
    suspend fun getUsersByIds(userIds: List<String>): List<UserEntity>

    @Update
    suspend fun updateUser(user: UserEntity)

    @Update
    suspend fun updateUsers(users: List<UserEntity>)

    // Matches
    @Query("SELECT * FROM matches ORDER BY kickoff_at ASC")
    fun observeAllMatches(): Flow<List<MatchEntity>>

    @Query("SELECT * FROM matches WHERE id = :matchId LIMIT 1")
    suspend fun getMatchById(matchId: String): MatchEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMatch(match: MatchEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMatchesIgnore(matches: List<MatchEntity>)

    @Query("SELECT * FROM matches WHERE id IN (:matchIds)")
    suspend fun getMatchesByIds(matchIds: List<String>): List<MatchEntity>

    @Update
    suspend fun updateMatch(match: MatchEntity)

    @Update
    suspend fun updateMatches(matches: List<MatchEntity>)

    @Query("DELETE FROM matches WHERE id = :matchId")
    suspend fun deleteMatchById(matchId: String)

    @Query("SELECT COUNT(*) FROM bet_legs WHERE match_id = :matchId")
    suspend fun getLegCountForMatch(matchId: String): Int

    // Slips & Legs
    @Transaction
    @Query("SELECT * FROM bet_slips WHERE user_id = :userId ORDER BY created_at DESC")
    fun observeSlipsForUser(userId: String): Flow<List<SlipWithLegs>>

    @Transaction
    @Query("SELECT * FROM bet_slips ORDER BY created_at DESC")
    fun observeAllSlips(): Flow<List<SlipWithLegs>>

    @Query("SELECT * FROM bet_slips WHERE idempotency_key = :idempotencyKey LIMIT 1")
    suspend fun getSlipByIdempotencyKey(idempotencyKey: String): PickSlipEntity?

    @Query("SELECT * FROM bet_slips WHERE id = :slipId LIMIT 1")
    suspend fun getSlipById(slipId: String): PickSlipEntity?

    @Query("SELECT * FROM bet_slips WHERE id IN (:slipIds)")
    suspend fun getSlipsByIds(slipIds: List<String>): List<PickSlipEntity>

    @Query("SELECT * FROM bet_legs WHERE slip_id = :slipId")
    suspend fun getLegsForSlip(slipId: String): List<PickLegEntity>

    @Query("SELECT * FROM bet_legs WHERE slip_id IN (:slipIds)")
    suspend fun getLegsForSlips(slipIds: List<String>): List<PickLegEntity>

    @Query("SELECT * FROM bet_legs WHERE match_id = :matchId")
    suspend fun getLegsForMatch(matchId: String): List<PickLegEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSlip(slip: PickSlipEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSlipsIgnore(slips: List<PickSlipEntity>)

    @Update
    suspend fun updateSlip(slip: PickSlipEntity)

    @Update
    suspend fun updateSlips(slips: List<PickSlipEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLegs(legs: List<PickLegEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLegsIgnore(legs: List<PickLegEntity>)

    @Update
    suspend fun updateLeg(leg: PickLegEntity)

    @Update
    suspend fun updateLegs(legs: List<PickLegEntity>)

    // Ledger
    @Query("SELECT * FROM point_ledger WHERE user_id = :userId ORDER BY created_at DESC")
    fun observeLedgerForUser(userId: String): Flow<List<PointLedgerEntity>>

    @Query("SELECT * FROM point_ledger ORDER BY created_at DESC")
    fun observeAllLedger(): Flow<List<PointLedgerEntity>>

    @Query("SELECT * FROM point_ledger WHERE idempotency_key = :idempotencyKey LIMIT 1")
    suspend fun getLedgerByIdempotencyKey(idempotencyKey: String): PointLedgerEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLedgerEntry(entry: PointLedgerEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLedgerEntries(entries: List<PointLedgerEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLedgerIgnore(entries: List<PointLedgerEntity>)

    // Audit Logs
    @Query("SELECT * FROM admin_audit_logs ORDER BY created_at DESC LIMIT 100")
    fun observeAuditLogs(): Flow<List<AdminAuditLogEntity>>

    @Query("SELECT * FROM admin_audit_logs WHERE action = :action AND idempotency_key = :idempotencyKey LIMIT 1")
    suspend fun findAuditByActionAndIdempotencyKey(action: String, idempotencyKey: String): AdminAuditLogEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAuditLog(log: AdminAuditLogEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAuditLogsIgnore(logs: List<AdminAuditLogEntity>)
}
