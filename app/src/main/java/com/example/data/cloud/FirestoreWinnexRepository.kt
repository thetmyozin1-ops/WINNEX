package com.example.data.cloud

import android.content.Context
import com.example.R
import com.example.data.AdminAuditLogEntity
import com.example.data.AtomicResult
import com.example.data.MatchEntity
import com.example.data.PickSelectionInput
import com.example.data.PointLedgerEntity
import com.example.data.SlipWithLegs
import com.example.data.UserEntity
import com.example.domain.BodyPick
import com.example.domain.LegOutcome
import com.example.domain.MixLegInput
import com.example.domain.OverUnderPick
import com.example.domain.Settlement
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import java.util.UUID
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Multi-device cloud repository backed by Firebase Firestore (Enterprise named database).
 * All balance changes, slip placements, settlements, voids, and re-settlements execute in
 * atomic Firestore transactions guarded by zero-trust security rules.
 */
class FirestoreWinnexRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id),
        ),
    )

    private val usersCol get() = db.collection("users")
    private val adminsCol get() = db.collection("admins")
    private val matchesCol get() = db.collection("matches")
    private val slipsCol get() = db.collection("slips")
    private val ledgerCol get() = db.collection("ledger")
    private val auditCol get() = db.collection("auditLogs")

    fun observeUser(userId: String): Flow<UserEntity?> =
        usersCol.document(userId)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null
                else snapshot.toObject(CloudUser::class.java, ServerTimestampBehavior.ESTIMATE)?.toEntity()
            }

    fun observeAllUsers(): Flow<List<UserEntity>> =
        usersCol.snapshots()
            .map { snapshot ->
                snapshot.toObjects(CloudUser::class.java, ServerTimestampBehavior.ESTIMATE)
                    .map { it.toEntity() }
                    .sortedWith(compareBy<UserEntity> { if (it.role == "admin") 0 else 1 }.thenBy { it.username.lowercase() })
            }

    fun observeMatches(): Flow<List<MatchEntity>> =
        matchesCol.snapshots()
            .map { snapshot ->
                snapshot.toObjects(CloudMatch::class.java, ServerTimestampBehavior.ESTIMATE)
                    .map { it.toEntity() }
                    .sortedBy { it.kickoffAt }
            }

    fun observeSlipsForUser(userId: String): Flow<List<SlipWithLegs>> =
        slipsCol.whereEqualTo("userId", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(CloudSlip::class.java, ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    .map { it.toSlipWithLegs() }
            }

    fun observeAllSlips(): Flow<List<SlipWithLegs>> =
        slipsCol.snapshots()
            .map { snapshot ->
                snapshot.toObjects(CloudSlip::class.java, ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    .map { it.toSlipWithLegs() }
            }

    fun observeLedgerForUser(userId: String): Flow<List<PointLedgerEntity>> =
        ledgerCol.whereEqualTo("userId", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(CloudLedgerEntry::class.java, ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    .map { it.toEntity() }
            }

    fun observeAuditLogs(): Flow<List<AdminAuditLogEntity>> =
        auditCol.snapshots()
            .map { snapshot ->
                snapshot.toObjects(CloudAuditLog::class.java, ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    .map { it.toEntity() }
            }

    /**
     * Ensures the signed-in Google user has a Firestore profile document.
     * Bootstrapped owner email (`thetmyozin1@gmail.com`, verified) is automatically granted admin.
     * All other new accounts start strictly as `player` with `0` virtual points until Admin grants points.
     */
    suspend fun ensureProfileForCurrentUser(firebaseUser: FirebaseUser): Result<Unit> =
        try {
            val uid = firebaseUser.uid
            val email = firebaseUser.email.orEmpty().trim().lowercase()
            val safeEmail = email.ifBlank { "$uid@google.user" }
            val fallbackName = safeEmail.substringBefore("@").ifBlank { "Member" }
            val displayName = firebaseUser.displayName.orEmpty().trim().ifBlank { fallbackName }.take(80)
            val isBootstrappedOwner =
                email == BOOTSTRAPPED_ADMIN_EMAIL.lowercase() && firebaseUser.isEmailVerified

            val userRef = usersCol.document(uid)
            val existing = userRef.get().await()
            if (!existing.exists()) {
                val role = if (isBootstrappedOwner) "admin" else "player"
                val data = mapOf(
                    "displayName" to displayName,
                    "email" to safeEmail,
                    "role" to role,
                    "pointBalance" to 0L,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                userRef.set(data).await()
            } else if (isBootstrappedOwner && existing.getString("role") != "admin") {
                userRef.update(
                    mapOf(
                        "role" to "admin",
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }

            if (isBootstrappedOwner) {
                val adminRef = adminsCol.document(uid)
                val adminSnap = adminRef.get().await()
                if (!adminSnap.exists()) {
                    adminRef.set(
                        mapOf(
                            "email" to safeEmail,
                            "grantedBy" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                        ),
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/${firebaseUser.uid}")
            Result.failure(e)
        }

    suspend fun placePickAtomic(
        userId: String,
        userDisplayName: String,
        betType: String,
        stakePoints: Long,
        legs: List<PickSelectionInput>,
        idempotencyKey: String,
        maxPayoutCap: Long = Settlement.DEFAULT_MAX_PAYOUT_CAP,
    ): AtomicResult<String> {
        if (stakePoints <= 0L) return AtomicResult(false, message = "Stake points must be greater than zero.")
        if (legs.isEmpty()) return AtomicResult(false, message = "Add at least one selection.")
        if (legs.size > 10) return AtomicResult(false, message = "Maximum 10 legs per Mix slip.")
        if (legs.map { it.matchId }.toSet().size != legs.size) {
            return AtomicResult(false, message = "Only one leg per match is allowed in a slip.")
        }
        val uid = auth.currentUser?.uid
        if (uid == null || uid != userId) {
            return AtomicResult(false, message = "Session expired. Please sign in again.")
        }

        val slipId = "slip-${UUID.randomUUID()}"
        val slipRef = slipsCol.document(slipId)
        val userRef = usersCol.document(userId)
        val ledgerRef = ledgerCol.document("led-${UUID.randomUUID()}")

        return try {
            val nowMs = System.currentTimeMillis()
            db.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                val user = userSnap.toObject(CloudUser::class.java, ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Member profile not found.")
                if (!user.active) throw IllegalStateException("Your account is suspended.")
                if (user.pointBalance < stakePoints) {
                    throw IllegalStateException("Insufficient virtual points (${user.pointBalance} pts available).")
                }

                // Read all matches first (Firestore requires all reads before writes)
                val matchSnaps = legs.map { input ->
                    val ref = matchesCol.document(input.matchId)
                    ref to tx.get(ref)
                }

                var multiplier = 1.0
                val legMaps = ArrayList<Map<String, Any>>(legs.size)
                val matchIds = ArrayList<String>(legs.size)
                val exposureUpdates = ArrayList<Pair<String, Map<String, Any>>>(legs.size)

                for (i in legs.indices) {
                    val input = legs[i]
                    val (matchRef, matchSnap) = matchSnaps[i]
                    val match = matchSnap.toObject(CloudMatch::class.java, ServerTimestampBehavior.ESTIMATE)
                        ?: throw IllegalStateException("Match not found: ${input.matchLabel}")
                    if (match.status != "scheduled") {
                        throw IllegalStateException("${match.homeTeam} vs ${match.awayTeam} is no longer open.")
                    }
                    if (nowMs >= match.kickoffAt) {
                        throw IllegalStateException("${match.homeTeam} vs ${match.awayTeam} has already kicked off.")
                    }

                    val (selectedExp, oppositeExp, expField) = when (input.marketType to input.selection) {
                        "body" to "home" -> Triple(match.homeExposure, match.awayExposure, "homeExposure")
                        "body" to "away" -> Triple(match.awayExposure, match.homeExposure, "awayExposure")
                        "ou" to "over" -> Triple(match.overExposure, match.underExposure, "overExposure")
                        "ou" to "under" -> Triple(match.underExposure, match.overExposure, "underExposure")
                        else -> throw IllegalStateException("Invalid market selection.")
                    }

                    val dynamicCap = Settlement.computeDynamicRiskCap(
                        baseMaxCap = match.baseMaxCap,
                        selectedSideExposure = selectedExp,
                        oppositeSideExposure = oppositeExp,
                    )
                    if (stakePoints > dynamicCap) {
                        throw IllegalStateException(
                            "Stake exceeds dynamic cap ($dynamicCap pts) for ${match.homeTeam} vs ${match.awayTeam}.",
                        )
                    }

                    val (authoritativeLine, authoritativeOdds) = when (input.marketType to input.selection) {
                        "body" to "home" -> match.bodyLine to match.homeOdds
                        "body" to "away" -> -match.bodyLine to match.awayOdds
                        "ou" to "over" -> match.ouLine to match.overOdds
                        else -> match.ouLine to match.underOdds
                    }

                    multiplier *= authoritativeOdds
                    matchIds.add(match.id)
                    legMaps.add(
                        CloudSlipLeg(
                            id = "${slipId}_leg_$i",
                            matchId = match.id,
                            marketType = input.marketType,
                            selection = input.selection,
                            lockedLine = authoritativeLine,
                            lockedOdds = authoritativeOdds,
                            legOutcome = LegOutcome.PENDING.wireName,
                            matchLabel = "${match.homeTeam} vs ${match.awayTeam}",
                        ).toMap(),
                    )
                    exposureUpdates.add(
                        matchRef.id to mapOf(
                            expField to (selectedExp + stakePoints),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }

                val potentialPayout = (stakePoints * multiplier).roundToLong().coerceAtMost(maxPayoutCap)
                val safeDisplayName = user.displayName.ifBlank { userDisplayName }.ifBlank { "Member" }.take(80)

                // All writes after all reads
                tx.update(
                    userRef,
                    mapOf(
                        "pointBalance" to (user.pointBalance - stakePoints),
                        "lastSlipId" to slipId,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )

                val slipData = mapOf(
                    "userId" to userId,
                    "userDisplayName" to safeDisplayName,
                    "betType" to betType,
                    "stakePoints" to stakePoints,
                    "lockedMultiplier" to multiplier,
                    "maxPayoutCap" to maxPayoutCap,
                    "potentialPayout" to potentialPayout,
                    "actualPayout" to 0L,
                    "status" to "pending",
                    "idempotencyKey" to idempotencyKey,
                    "matchIds" to matchIds,
                    "legs" to legMaps,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                tx.set(slipRef, slipData)

                val ledgerData = mapOf(
                    "userId" to userId,
                    "entryType" to "pick_entry",
                    "deltaPoints" to -stakePoints,
                    "refId" to slipId,
                    "note" to "Placed ${betType.uppercase()} slip (${legs.size} leg${if (legs.size > 1) "s" else ""})",
                    "idempotencyKey" to "ledger-$idempotencyKey",
                    "createdAt" to FieldValue.serverTimestamp(),
                )
                tx.set(ledgerRef, ledgerData)

                exposureUpdates.forEach { (matchId, updateMap) ->
                    tx.update(matchesCol.document(matchId), updateMap)
                }

                slipId
            }.await()

            AtomicResult(true, data = slipId, message = "Slip submitted! Locked ${legs.size} leg(s).")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "slips/$slipId")
            AtomicResult(false, message = friendlyError(e))
        }
    }

    suspend fun adminAdjustPointsAtomic(
        adminId: String,
        targetUserId: String,
        deltaPoints: Long,
        entryType: String,
        note: String,
        idempotencyKey: String,
    ): AtomicResult<Long> {
        if (deltaPoints == 0L) return AtomicResult(false, message = "Point adjustment cannot be zero.")
        val userRef = usersCol.document(targetUserId)
        val ledgerRef = ledgerCol.document("led-${UUID.randomUUID()}")
        val auditRef = auditCol.document("aud-${UUID.randomUUID()}")

        return try {
            val newBalance = db.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                val user = userSnap.toObject(CloudUser::class.java, ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Member not found.")
                val next = user.pointBalance + deltaPoints
                if (next < 0L) throw IllegalStateException("Balance cannot drop below 0 points.")

                tx.update(
                    userRef,
                    mapOf(
                        "pointBalance" to next,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                tx.set(
                    ledgerRef,
                    mapOf(
                        "userId" to targetUserId,
                        "entryType" to entryType,
                        "deltaPoints" to deltaPoints,
                        "refId" to adminId,
                        "note" to note.ifBlank {
                            if (deltaPoints > 0) "Admin virtual point grant" else "Admin virtual point deduction"
                        }.take(240),
                        "idempotencyKey" to idempotencyKey,
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                )
                tx.set(
                    auditRef,
                    mapOf(
                        "adminUserId" to adminId,
                        "action" to if (deltaPoints > 0) "grant_points" else "deduct_points",
                        "targetId" to targetUserId,
                        "idempotencyKey" to idempotencyKey,
                        "payload" to "{\"delta\":$deltaPoints,\"newBalance\":$next}",
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                )
                next
            }.await()

            val sign = if (deltaPoints > 0) "+" else ""
            AtomicResult(true, data = newBalance, message = "Adjusted points ($sign$deltaPoints). New balance: $newBalance pts.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$targetUserId")
            AtomicResult(false, message = friendlyError(e))
        }
    }

    suspend fun toggleUserActive(adminId: String, targetUserId: String): AtomicResult<Boolean> {
        if (adminId == targetUserId) return AtomicResult(false, message = "You cannot suspend your own admin account.")
        val userRef = usersCol.document(targetUserId)
        val auditRef = auditCol.document("aud-${UUID.randomUUID()}")
        return try {
            val nextActive = db.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                val user = userSnap.toObject(CloudUser::class.java, ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Member not found.")
                val next = !user.active
                tx.update(
                    userRef,
                    mapOf(
                        "active" to next,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                tx.set(
                    auditRef,
                    mapOf(
                        "adminUserId" to adminId,
                        "action" to if (next) "activate_user" else "suspend_user",
                        "targetId" to targetUserId,
                        "payload" to "{\"active\":$next}",
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                )
                next
            }.await()
            AtomicResult(true, data = nextActive, message = if (nextActive) "Member activated." else "Member suspended.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$targetUserId")
            AtomicResult(false, message = friendlyError(e))
        }
    }

    suspend fun setUserRole(adminId: String, targetUserId: String, newRole: String): AtomicResult<Unit> {
        if (adminId == targetUserId) return AtomicResult(false, message = "You cannot change your own role.")
        if (newRole != "admin" && newRole != "player") return AtomicResult(false, message = "Invalid role.")
        val userRef = usersCol.document(targetUserId)
        val adminGrantRef = adminsCol.document(targetUserId)
        val auditRef = auditCol.document("aud-${UUID.randomUUID()}")
        return try {
            db.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                if (!userSnap.exists()) throw IllegalStateException("Member not found.")
                val targetEmail = userSnap.getString("email").orEmpty()
                if (targetEmail.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true) && newRole != "admin") {
                    throw IllegalStateException("Owner account must remain admin.")
                }
                tx.update(
                    userRef,
                    mapOf(
                        "role" to newRole,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                if (newRole == "admin") {
                    tx.set(
                        adminGrantRef,
                        mapOf(
                            "email" to targetEmail.ifBlank { "$targetUserId@google.user" },
                            "grantedBy" to adminId,
                            "createdAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                } else {
                    tx.delete(adminGrantRef)
                }
                tx.set(
                    auditRef,
                    mapOf(
                        "adminUserId" to adminId,
                        "action" to "change_role",
                        "targetId" to targetUserId,
                        "payload" to "{\"role\":\"$newRole\"}",
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }.await()
            AtomicResult(true, data = Unit, message = "Updated role to ${newRole.uppercase()}.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$targetUserId")
            AtomicResult(false, message = friendlyError(e))
        }
    }

    suspend fun createMatch(adminId: String, match: MatchEntity): AtomicResult<String> {
        val bodyGuard = Settlement.computeMarginGuard(match.homeOdds, match.awayOdds, "Body")
        if (bodyGuard.isNegativeMargin) return AtomicResult(false, message = bodyGuard.message)
        val ouGuard = Settlement.computeMarginGuard(match.overOdds, match.underOdds, "O/U")
        if (ouGuard.isNegativeMargin) return AtomicResult(false, message = ouGuard.message)
        if (!Settlement.isValidMyanmarOddsLabel(match.mmOddsLabel)) {
            return AtomicResult(false, message = "Invalid Myanmar Odds label (use e.g. 0-90, 1+20).")
        }

        val matchId = "match-${UUID.randomUUID()}"
        return try {
            val data = mapOf(
                "league" to match.league.trim().take(80),
                "homeTeam" to match.homeTeam.trim().take(80),
                "awayTeam" to match.awayTeam.trim().take(80),
                "kickoffAt" to match.kickoffAt,
                "status" to "scheduled",
                "settlementVersion" to 0,
                "bodyLine" to match.bodyLine,
                "mmOddsLabel" to match.mmOddsLabel.trim().take(20),
                "ouLine" to match.ouLine,
                "overOdds" to match.overOdds,
                "underOdds" to match.underOdds,
                "homeOdds" to match.homeOdds,
                "awayOdds" to match.awayOdds,
                "baseMaxCap" to match.baseMaxCap.coerceAtLeast(100L),
                "homeExposure" to 0L,
                "awayExposure" to 0L,
                "overExposure" to 0L,
                "underExposure" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            matchesCol.document(matchId).set(data).await()
            auditCol.add(
                mapOf(
                    "adminUserId" to adminId,
                    "action" to "create_match",
                    "targetId" to matchId,
                    "payload" to "{\"home\":\"${match.homeTeam}\",\"away\":\"${match.awayTeam}\"}",
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            AtomicResult(true, data = matchId, message = "Match published to all devices.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "matches/$matchId")
            AtomicResult(false, message = friendlyError(e))
        }
    }

    suspend fun deleteMatchIfNoSlips(adminId: String, matchId: String): AtomicResult<Unit> =
        try {
            val attached = slipsCol.whereArrayContains("matchIds", matchId).limit(1).get().await()
            if (!attached.isEmpty) {
                AtomicResult(false, message = "Cannot delete match with submitted slips. Use Void instead.")
            } else {
                matchesCol.document(matchId).delete().await()
                auditCol.add(
                    mapOf(
                        "adminUserId" to adminId,
                        "action" to "delete_match",
                        "targetId" to matchId,
                        "payload" to "{}",
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
                AtomicResult(true, data = Unit, message = "Match deleted.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "matches/$matchId")
            AtomicResult(false, message = friendlyError(e))
        }

    suspend fun updateMatchOdds(
        adminId: String,
        matchId: String,
        bodyLine: Double,
        mmOddsLabel: String,
        homeOdds: Double,
        awayOdds: Double,
        ouLine: Double,
        overOdds: Double,
        underOdds: Double,
        baseMaxCap: Long,
    ): AtomicResult<Unit> {
        val bodyGuard = Settlement.computeMarginGuard(homeOdds, awayOdds, "Body")
        if (bodyGuard.isNegativeMargin) return AtomicResult(false, message = bodyGuard.message)
        val ouGuard = Settlement.computeMarginGuard(overOdds, underOdds, "O/U")
        if (ouGuard.isNegativeMargin) return AtomicResult(false, message = ouGuard.message)
        if (!Settlement.isValidMyanmarOddsLabel(mmOddsLabel)) {
            return AtomicResult(false, message = "Invalid Myanmar Odds label.")
        }

        return try {
            matchesCol.document(matchId).update(
                mapOf(
                    "bodyLine" to bodyLine,
                    "mmOddsLabel" to mmOddsLabel.trim().take(20),
                    "homeOdds" to homeOdds,
                    "awayOdds" to awayOdds,
                    "ouLine" to ouLine,
                    "overOdds" to overOdds,
                    "underOdds" to underOdds,
                    "baseMaxCap" to baseMaxCap.coerceAtLeast(100L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            auditCol.add(
                mapOf(
                    "adminUserId" to adminId,
                    "action" to "update_odds",
                    "targetId" to matchId,
                    "payload" to "{\"bodyLine\":$bodyLine,\"ouLine\":$ouLine,\"mmLabel\":\"$mmOddsLabel\"}",
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            AtomicResult(true, data = Unit, message = "Odds updated across all devices.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "matches/$matchId")
            AtomicResult(false, message = friendlyError(e))
        }
    }

    suspend fun settleMatchAtomic(
        adminId: String,
        matchId: String,
        homeScore: Int,
        awayScore: Int,
        idempotencyKey: String,
    ): AtomicResult<Int> =
        processMatchOutcomeAtomic(
            adminId = adminId,
            matchId = matchId,
            isVoid = false,
            homeScore = homeScore,
            awayScore = awayScore,
            reason = "90' official result",
            isResettle = false,
            idempotencyKey = idempotencyKey,
        )

    suspend fun resettleMatchAtomic(
        adminId: String,
        matchId: String,
        homeScore: Int,
        awayScore: Int,
        reason: String,
        idempotencyKey: String,
    ): AtomicResult<Int> =
        processMatchOutcomeAtomic(
            adminId = adminId,
            matchId = matchId,
            isVoid = false,
            homeScore = homeScore,
            awayScore = awayScore,
            reason = reason.ifBlank { "Score correction" },
            isResettle = true,
            idempotencyKey = idempotencyKey,
        )

    suspend fun voidMatchAtomic(
        adminId: String,
        matchId: String,
        reason: String,
        idempotencyKey: String,
    ): AtomicResult<Int> =
        processMatchOutcomeAtomic(
            adminId = adminId,
            matchId = matchId,
            isVoid = true,
            homeScore = null,
            awayScore = null,
            reason = reason.ifBlank { "Match voided by admin" },
            isResettle = false,
            idempotencyKey = idempotencyKey,
        )

    private suspend fun processMatchOutcomeAtomic(
        adminId: String,
        matchId: String,
        isVoid: Boolean,
        homeScore: Int?,
        awayScore: Int?,
        reason: String,
        isResettle: Boolean,
        idempotencyKey: String,
    ): AtomicResult<Int> {
        return try {
            val slipQuery = slipsCol.whereArrayContains("matchIds", matchId).get().await()
            val candidateSlipIds = slipQuery.documents.map { it.id }

            val affected = db.runTransaction { tx ->
                val matchRef = matchesCol.document(matchId)
                val matchSnap = tx.get(matchRef)
                val match = matchSnap.toObject(CloudMatch::class.java, ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Match not found.")

                if (!isResettle && !isVoid && match.status == "finished") {
                    throw IllegalStateException("Match already settled. Use Re-settle to correct score.")
                }

                // Read all candidate slips and their unique owner profiles before writing
                val slips = candidateSlipIds.mapNotNull { id ->
                    val snap = tx.get(slipsCol.document(id))
                    snap.toObject(CloudSlip::class.java, ServerTimestampBehavior.ESTIMATE)
                }
                val userIds = slips.map { it.userId }.toSet()
                val userBalances = HashMap<String, Long>(userIds.size)
                for (uid in userIds) {
                    val snap = tx.get(usersCol.document(uid))
                    val balance = snap.getLong("pointBalance") ?: 0L
                    userBalances[uid] = balance
                }

                val matchUpdates = mutableMapOf<String, Any>(
                    "status" to if (isVoid) "void" else "finished",
                    "settlementVersion" to (match.settlementVersion + 1),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (!isVoid && homeScore != null && awayScore != null) {
                    matchUpdates["homeScore"] = homeScore
                    matchUpdates["awayScore"] = awayScore
                }
                tx.update(matchRef, matchUpdates)

                val balanceDeltas = HashMap<String, Long>()
                var updatedCount = 0

                for (slip in slips) {
                    val parsedLegs = slip.parsedLegs()
                    val updatedLegs = parsedLegs.map { leg ->
                        if (leg.matchId != matchId) leg
                        else {
                            val outcome = if (isVoid) {
                                LegOutcome.VOID
                            } else {
                                val h = homeScore ?: 0
                                val a = awayScore ?: 0
                                if (leg.marketType == "body") {
                                    val pick = if (leg.selection == "home") BodyPick.HOME else BodyPick.AWAY
                                    LegOutcome.fromOutcome5(Settlement.evaluateBodyOutcome(h, a, leg.lockedLine, pick))
                                } else {
                                    val pick = if (leg.selection == "over") OverUnderPick.OVER else OverUnderPick.UNDER
                                    LegOutcome.fromOutcome5(Settlement.evaluateOverUnderOutcome(h, a, leg.lockedLine, pick))
                                }
                            }
                            leg.copy(legOutcome = outcome.wireName)
                        }
                    }

                    val (newStatus, newActualPayout) = if (slip.betType == "mix") {
                        val res = Settlement.settleMixSlip(
                            legs = updatedLegs.map {
                                MixLegInput(lockedOdds = it.lockedOdds, outcome = LegOutcome.fromWire(it.legOutcome))
                            },
                            stakePoints = slip.stakePoints,
                            maxPayoutCap = slip.maxPayoutCap,
                        )
                        res.status to res.payout
                    } else {
                        val leg = updatedLegs.first()
                        val res = Settlement.settleSingleSlip(
                            lockedOdds = leg.lockedOdds,
                            outcome = LegOutcome.fromWire(leg.legOutcome),
                            stakePoints = slip.stakePoints,
                            maxPayoutCap = slip.maxPayoutCap,
                        )
                        res.status to res.payout
                    }

                    val payoutDelta = newActualPayout - slip.actualPayout
                    tx.update(
                        slipsCol.document(slip.id),
                        mapOf(
                            "status" to newStatus,
                            "actualPayout" to newActualPayout,
                            "legs" to updatedLegs.map { it.toMap() },
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                    updatedCount++

                    if (payoutDelta != 0L) {
                        balanceDeltas[slip.userId] = (balanceDeltas[slip.userId] ?: 0L) + payoutDelta
                        val entryType = when {
                            isResettle -> "adjustment"
                            isVoid && newStatus == "void" -> "refund"
                            payoutDelta > 0L -> "pick_return"
                            else -> "adjustment"
                        }
                        tx.set(
                            ledgerCol.document("led-${UUID.randomUUID()}"),
                            mapOf(
                                "userId" to slip.userId,
                                "entryType" to entryType,
                                "deltaPoints" to payoutDelta,
                                "refId" to slip.id,
                                "note" to if (isVoid) "Void: $reason" else if (isResettle) "Re-settle ($homeScore-$awayScore): $reason" else "Settled $homeScore-$awayScore",
                                "idempotencyKey" to "$idempotencyKey-${slip.id}",
                                "createdAt" to FieldValue.serverTimestamp(),
                            ),
                        )
                    }
                }

                balanceDeltas.forEach { (uid, delta) ->
                    val current = userBalances[uid] ?: 0L
                    val next = (current + delta).coerceAtLeast(0L)
                    tx.update(
                        usersCol.document(uid),
                        mapOf(
                            "pointBalance" to next,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }

                tx.set(
                    auditCol.document("aud-${UUID.randomUUID()}"),
                    mapOf(
                        "adminUserId" to adminId,
                        "action" to if (isVoid) "void_match" else if (isResettle) "resettle_match" else "settle_match",
                        "targetId" to matchId,
                        "idempotencyKey" to idempotencyKey,
                        "payload" to "{\"slips\":$updatedCount,\"home\":${homeScore ?: -1},\"away\":${awayScore ?: -1}}",
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                )

                updatedCount
            }.await()

            val msg = when {
                isVoid -> "Match voided & $affected slip(s) refunded/recalculated."
                isResettle -> "Re-settled $homeScore-$awayScore across $affected slip(s)."
                else -> "Settled $homeScore-$awayScore across $affected slip(s)."
            }
            AtomicResult(true, data = affected, message = msg)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "matches/$matchId")
            AtomicResult(false, message = friendlyError(e))
        }
    }

    private fun friendlyError(error: Throwable): String {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
            return "Permission denied by security rules. Please verify your account role."
        }
        return fsError?.message ?: error.localizedMessage ?: "Operation failed. Please try again."
    }
}
