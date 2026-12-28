package com.example.data

import androidx.room.withTransaction
import com.example.domain.BodyPick
import com.example.domain.LegOutcome
import com.example.domain.MixLegInput
import com.example.domain.OverUnderPick
import com.example.domain.PasswordHasher
import com.example.domain.Settlement
import java.util.UUID
import kotlin.math.min
import kotlin.math.roundToLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class WinnexRepository(
    private val db: WinnexDatabase,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val dao = db.winnexDao()

    val allUsers: Flow<List<UserEntity>> = dao.observeAllUsers()
    val allMatches: Flow<List<MatchEntity>> = dao.observeAllMatches()
    val allSlips: Flow<List<SlipWithLegs>> = dao.observeAllSlips()
    val allLedger: Flow<List<PointLedgerEntity>> = dao.observeAllLedger()
    val auditLogs: Flow<List<AdminAuditLogEntity>> = dao.observeAuditLogs()

    val userCountFlow: Flow<Int> = dao.observeUserCount()

    fun observeUser(userId: String): Flow<UserEntity?> = dao.observeUserById(userId)
    fun observeSlipsForUser(userId: String): Flow<List<SlipWithLegs>> = dao.observeSlipsForUser(userId)
    fun observeLedgerForUser(userId: String): Flow<List<PointLedgerEntity>> = dao.observeLedgerForUser(userId)

    suspend fun hasAnyUsers(): Boolean = withContext(Dispatchers.IO) {
        dao.getUserCount() > 0
    }

    suspend fun bootstrapOwnerAdmin(
        username: String,
        password: String,
    ): AtomicResult<UserEntity> = withContext(Dispatchers.IO) {
        val cleanUser = username.trim().lowercase()
        if (cleanUser.length < 3) {
            return@withContext AtomicResult(false, message = "Username must be at least 3 characters.")
        }
        if (!cleanUser.matches(Regex("^[a-z0-9._-]+$"))) {
            return@withContext AtomicResult(false, message = "Username may only contain letters, numbers, dot, dash, or underscore.")
        }
        if (password.length < 6) {
            return@withContext AtomicResult(false, message = "Password must be at least 6 characters.")
        }

        val passwordHash = withContext(Dispatchers.Default) { PasswordHasher.hash(password) }
        val now = clockMs()
        db.withTransaction {
            if (dao.getUserCount() > 0) {
                return@withTransaction AtomicResult(false, message = "Owner account is already configured. Please sign in.")
            }
            val ownerId = "owner_${UUID.randomUUID().toString().take(10)}"
            val owner = UserEntity(
                id = ownerId,
                username = cleanUser,
                passwordHash = passwordHash,
                role = "admin",
                pointBalance = 0L,
                isActive = true,
                createdAt = now,
            )
            dao.insertUser(owner)
            dao.insertAuditLog(
                AdminAuditLogEntity(
                    id = "aud_${UUID.randomUUID().toString().take(12)}",
                    adminUserId = ownerId,
                    action = "OWNER_SETUP",
                    targetId = ownerId,
                    payload = """{"username":"$cleanUser"}""",
                    createdAt = now,
                ),
            )
            AtomicResult(true, data = owner, message = "Owner admin account created for $cleanUser.")
        }
    }

    suspend fun changeOwnPassword(
        userId: String,
        currentPassword: String,
        newPassword: String,
    ): AtomicResult<Unit> = withContext(Dispatchers.IO) {
        if (currentPassword.isEmpty()) {
            return@withContext AtomicResult(false, message = "Enter your current password.")
        }
        if (newPassword.length < 6) {
            return@withContext AtomicResult(false, message = "New password must be at least 6 characters.")
        }
        if (newPassword == currentPassword) {
            return@withContext AtomicResult(false, message = "New password must be different from your current password.")
        }

        val user = dao.getUserById(userId)
            ?: return@withContext AtomicResult(false, message = "Account not found.")
        val currentMatches = withContext(Dispatchers.Default) {
            PasswordHasher.verify(currentPassword, user.passwordHash)
        }
        if (!currentMatches) {
            return@withContext AtomicResult(false, message = "Current password is incorrect.")
        }

        val newHash = withContext(Dispatchers.Default) { PasswordHasher.hash(newPassword) }
        val now = clockMs()
        db.withTransaction {
            val latest = dao.getUserById(userId)
                ?: return@withTransaction AtomicResult(false, message = "Account not found.")
            dao.updateUser(latest.copy(passwordHash = newHash))
            if (latest.role == "admin") {
                dao.insertAuditLog(
                    AdminAuditLogEntity(
                        id = "aud_${UUID.randomUUID().toString().take(12)}",
                        adminUserId = latest.id,
                        action = "SELF_PASSWORD_CHANGE",
                        targetId = latest.id,
                        payload = """{"username":"${latest.username}"}""",
                        createdAt = now,
                    ),
                )
            }
            AtomicResult(true, data = Unit, message = "Password updated successfully.")
        }
    }

    suspend fun authenticate(username: String, password: String): AtomicResult<UserEntity> =
        withContext(Dispatchers.IO) {
            val cleanUser = username.trim()
            if (cleanUser.isEmpty() || password.isEmpty()) {
                return@withContext AtomicResult(false, message = "Enter both username and password.")
            }
            val user = dao.getUserByUsername(cleanUser)
                ?: return@withContext AtomicResult(false, message = "Invalid username or password.")
            val valid = withContext(Dispatchers.Default) {
                PasswordHasher.verify(password, user.passwordHash)
            }
            if (!valid) {
                return@withContext AtomicResult(false, message = "Invalid username or password.")
            }
            if (!user.isActive) {
                return@withContext AtomicResult(false, message = "This account is suspended by the administrator.")
            }
            AtomicResult(true, data = user, message = "Welcome back, ${user.username}.")
        }

    suspend fun getUserById(userId: String): UserEntity? = withContext(Dispatchers.IO) {
        dao.getUserById(userId)
    }

    suspend fun placePickAtomic(
        userId: String,
        betType: String,
        stakePoints: Long,
        maxPayoutCap: Long = Settlement.DEFAULT_MAX_PAYOUT_CAP,
        legs: List<PickSelectionInput>,
        idempotencyKey: String,
    ): AtomicResult<PickSlipEntity> = withContext(Dispatchers.IO) {
        if (stakePoints <= 0L) {
            return@withContext AtomicResult(false, message = "Entry points must be greater than zero.")
        }
        if (legs.isEmpty()) {
            return@withContext AtomicResult(false, message = "Select at least one match market.")
        }
        val uniqueMatchIds = legs.map { it.matchId }.toSet()
        if (uniqueMatchIds.size != legs.size) {
            return@withContext AtomicResult(false, message = "Duplicate or conflicting legs on the same match are not allowed.")
        }
        val normalizedType = when {
            legs.size > 1 -> "mix"
            legs.first().marketType == "ou" -> "ou"
            else -> "body"
        }
        if (betType != normalizedType) {
            return@withContext AtomicResult(false, message = "Pick slip type does not match selected legs.")
        }

        val now = clockMs()
        db.withTransaction {
            val existingSlip = dao.getSlipByIdempotencyKey(idempotencyKey)
            if (existingSlip != null) {
                return@withTransaction AtomicResult(
                    success = true,
                    data = existingSlip,
                    message = "Pick slip already submitted.",
                    wasDuplicate = true,
                )
            }

            val user = dao.getUserById(userId)
                ?: return@withTransaction AtomicResult(false, message = "Account not found.")
            if (!user.isActive) {
                return@withTransaction AtomicResult(false, message = "Account is suspended.")
            }
            if (user.pointBalance < stakePoints) {
                return@withTransaction AtomicResult(
                    false,
                    message = "Insufficient virtual points (available: ${user.pointBalance}).",
                )
            }

            val matchesById = dao.getMatchesByIds(uniqueMatchIds.toList()).associateBy { it.id }
            val lockedMatches = ArrayList<Pair<MatchEntity, PickSelectionInput>>(legs.size)
            var multiplier = 1.0

            for (leg in legs) {
                val match = matchesById[leg.matchId]
                    ?: return@withTransaction AtomicResult(false, message = "Match not found.")
                if (match.status != "scheduled") {
                    return@withTransaction AtomicResult(
                        false,
                        message = "${match.homeTeam} vs ${match.awayTeam} is no longer open.",
                    )
                }
                if (now >= match.kickoffAt) {
                    return@withTransaction AtomicResult(
                        false,
                        message = "${match.homeTeam} vs ${match.awayTeam} is locked after kickoff.",
                    )
                }

                // Derive authoritative server-side line & odds (never trust client numbers)
                val (authLine, authOdds, sideExp, oppExp) = when (leg.marketType to leg.selection) {
                    "body" to "home" -> Quad(match.bodyLine, match.homeOdds, match.homeExposure, match.awayExposure)
                    "body" to "away" -> Quad(-match.bodyLine, match.awayOdds, match.awayExposure, match.homeExposure)
                    "ou" to "over" -> Quad(match.ouLine, match.overOdds, match.overExposure, match.underExposure)
                    "ou" to "under" -> Quad(match.ouLine, match.underOdds, match.underExposure, match.overExposure)
                    else -> return@withTransaction AtomicResult(false, message = "Invalid market selection.")
                }

                val dynamicCap = Settlement.computeDynamicRiskCap(
                    baseMaxCap = match.baseMaxCap,
                    selectedSideExposure = sideExp,
                    oppositeSideExposure = oppExp,
                )
                if (stakePoints > dynamicCap) {
                    return@withTransaction AtomicResult(
                        false,
                        message = "Entry exceeds dynamic risk cap ($dynamicCap pts) for ${match.homeTeam} vs ${match.awayTeam}.",
                    )
                }

                multiplier *= authOdds
                lockedMatches.add(
                    match to leg.copy(
                        matchLabel = "${match.homeTeam} vs ${match.awayTeam}",
                        lockedLine = authLine,
                        lockedOdds = authOdds,
                    ),
                )
            }

            val potentialPayout = min((stakePoints * multiplier).roundToLong(), maxPayoutCap)
            val slipId = "slip_${UUID.randomUUID().toString().take(12)}"

            // Deduct user balance
            dao.updateUser(user.copy(pointBalance = user.pointBalance - stakePoints))

            // Batch-update match exposures in one SQL update batch
            val updatedMatches = lockedMatches.map { (match, leg) ->
                when (leg.marketType to leg.selection) {
                    "body" to "home" -> match.copy(homeExposure = match.homeExposure + stakePoints)
                    "body" to "away" -> match.copy(awayExposure = match.awayExposure + stakePoints)
                    "ou" to "over" -> match.copy(overExposure = match.overExposure + stakePoints)
                    "ou" to "under" -> match.copy(underExposure = match.underExposure + stakePoints)
                    else -> match
                }
            }
            dao.updateMatches(updatedMatches)

            val slip = PickSlipEntity(
                id = slipId,
                userId = userId,
                betType = normalizedType,
                stakePoints = stakePoints,
                lockedMultiplier = multiplier,
                maxPayoutCap = maxPayoutCap,
                potentialPayout = potentialPayout,
                actualPayout = 0L,
                status = "pending",
                idempotencyKey = idempotencyKey,
                createdAt = now,
            )
            dao.insertSlip(slip)

            val legEntities = lockedMatches.map { (_, leg) ->
                PickLegEntity(
                    id = "leg_${UUID.randomUUID().toString().take(12)}",
                    slipId = slipId,
                    matchId = leg.matchId,
                    marketType = leg.marketType,
                    selection = leg.selection,
                    lockedLine = leg.lockedLine,
                    lockedOdds = leg.lockedOdds,
                    legOutcome = LegOutcome.PENDING.wireName,
                    matchLabel = leg.matchLabel,
                )
            }
            dao.insertLegs(legEntities)

            val summaryNote = if (normalizedType == "mix") {
                "Mix slip (${legEntities.size} legs)"
            } else {
                val only = legEntities.first()
                "${only.marketType.uppercase()} pick: ${only.selection.uppercase()} (${Settlement.formatLine(only.lockedLine)})"
            }

            dao.insertLedgerEntry(
                PointLedgerEntity(
                    id = "ldg_${UUID.randomUUID().toString().take(12)}",
                    userId = userId,
                    entryType = "pick_entry",
                    deltaPoints = -stakePoints,
                    refId = slipId,
                    note = summaryNote,
                    idempotencyKey = "stake:$idempotencyKey",
                    createdAt = now,
                ),
            )

            AtomicResult(true, data = slip, message = "Pick slip locked ($stakePoints pts).")
        }
    }

    suspend fun adminAdjustPointsAtomic(
        adminId: String,
        targetUserId: String,
        deltaPoints: Long,
        entryType: String, // "admin_grant" | "admin_deduct"
        note: String,
        idempotencyKey: String,
    ): AtomicResult<UserEntity> = withContext(Dispatchers.IO) {
        if (deltaPoints == 0L) {
            return@withContext AtomicResult(false, message = "Point adjustment must be non-zero.")
        }
        val cleanNote = note.trim()
        val now = clockMs()
        db.withTransaction {
            val existingLedger = dao.getLedgerByIdempotencyKey(idempotencyKey)
            if (existingLedger != null) {
                val currentUser = dao.getUserById(targetUserId)
                return@withTransaction AtomicResult(
                    success = true,
                    data = currentUser,
                    message = "Adjustment already applied (idempotent).",
                    wasDuplicate = true,
                )
            }

            val user = dao.getUserById(targetUserId)
                ?: return@withTransaction AtomicResult(false, message = "Target user not found.")
            val nextBalance = user.pointBalance + deltaPoints
            if (nextBalance < 0L) {
                return@withTransaction AtomicResult(
                    false,
                    message = "Cannot deduct below zero (current: ${user.pointBalance} pts).",
                )
            }

            val updatedUser = user.copy(pointBalance = nextBalance)
            dao.updateUser(updatedUser)

            dao.insertLedgerEntry(
                PointLedgerEntity(
                    id = "ldg_${UUID.randomUUID().toString().take(12)}",
                    userId = targetUserId,
                    entryType = entryType,
                    deltaPoints = deltaPoints,
                    refId = cleanNote.ifEmpty { "MANUAL" },
                    note = cleanNote.ifEmpty {
                        if (deltaPoints > 0) "Admin virtual points grant" else "Admin virtual points deduction"
                    },
                    idempotencyKey = idempotencyKey,
                    createdAt = now,
                ),
            )

            dao.insertAuditLog(
                AdminAuditLogEntity(
                    id = "aud_${UUID.randomUUID().toString().take(12)}",
                    adminUserId = adminId,
                    action = if (deltaPoints > 0) "ADMIN_GRANT_POINTS" else "ADMIN_DEDUCT_POINTS",
                    targetId = targetUserId,
                    payload = """{"delta":$deltaPoints,"balance":$nextBalance,"key":"$idempotencyKey"}""",
                    createdAt = now,
                ),
            )

            AtomicResult(
                true,
                data = updatedUser,
                message = "${user.username} balance updated to $nextBalance pts.",
            )
        }
    }

    suspend fun createUser(
        adminId: String,
        username: String,
        password: String,
        role: String,
        initialPoints: Long,
    ): AtomicResult<UserEntity> = withContext(Dispatchers.IO) {
        val cleanUser = username.trim().lowercase()
        if (cleanUser.length < 3) {
            return@withContext AtomicResult(false, message = "Username must be at least 3 characters.")
        }
        if (password.length < 6) {
            return@withContext AtomicResult(false, message = "Password must be at least 6 characters.")
        }
        if (initialPoints < 0L) {
            return@withContext AtomicResult(false, message = "Initial points cannot be negative.")
        }

        // Hash strictly outside DB transaction lock
        val passwordHash = withContext(Dispatchers.Default) { PasswordHasher.hash(password) }
        val now = clockMs()
        db.withTransaction {
            if (dao.getUserByUsername(cleanUser) != null) {
                return@withTransaction AtomicResult(false, message = "Username '$cleanUser' already exists.")
            }
            val userId = "user_${UUID.randomUUID().toString().take(10)}"
            val newUser = UserEntity(
                id = userId,
                username = cleanUser,
                passwordHash = passwordHash,
                role = if (role == "admin") "admin" else "player",
                pointBalance = initialPoints,
                isActive = true,
                createdAt = now,
            )
            dao.insertUser(newUser)

            if (initialPoints > 0L) {
                dao.insertLedgerEntry(
                    PointLedgerEntity(
                        id = "ldg_${UUID.randomUUID().toString().take(12)}",
                        userId = userId,
                        entryType = "admin_grant",
                        deltaPoints = initialPoints,
                        refId = "NEW-USER",
                        note = "Opening virtual points balance",
                        idempotencyKey = "init:$userId",
                        createdAt = now,
                    ),
                )
            }

            dao.insertAuditLog(
                AdminAuditLogEntity(
                    id = "aud_${UUID.randomUUID().toString().take(12)}",
                    adminUserId = adminId,
                    action = "CREATE_USER",
                    targetId = userId,
                    payload = """{"username":"$cleanUser","role":"${newUser.role}","initial":$initialPoints}""",
                    createdAt = now,
                ),
            )
            AtomicResult(true, data = newUser, message = "Account '$cleanUser' created.")
        }
    }

    suspend fun resetUserPassword(adminId: String, targetUserId: String, newPassword: String): AtomicResult<Unit> =
        withContext(Dispatchers.IO) {
            if (newPassword.length < 6) {
                return@withContext AtomicResult(false, message = "New password must be at least 6 characters.")
            }
            val passwordHash = withContext(Dispatchers.Default) { PasswordHasher.hash(newPassword) }
            val now = clockMs()
            db.withTransaction {
                val user = dao.getUserById(targetUserId)
                    ?: return@withTransaction AtomicResult(false, message = "User not found.")
                dao.updateUser(user.copy(passwordHash = passwordHash))
                dao.insertAuditLog(
                    AdminAuditLogEntity(
                        id = "aud_${UUID.randomUUID().toString().take(12)}",
                        adminUserId = adminId,
                        action = "RESET_PASSWORD",
                        targetId = targetUserId,
                        payload = """{"username":"${user.username}"}""",
                        createdAt = now,
                    ),
                )
                AtomicResult(true, data = Unit, message = "Password reset for ${user.username}.")
            }
        }

    suspend fun toggleUserActive(adminId: String, targetUserId: String): AtomicResult<UserEntity> =
        withContext(Dispatchers.IO) {
            val now = clockMs()
            db.withTransaction {
            val user = dao.getUserById(targetUserId)
                ?: return@withTransaction AtomicResult(false, message = "User not found.")
            if (user.id == adminId) {
                return@withTransaction AtomicResult(false, message = "You cannot suspend your own admin account.")
            }
            val updated = user.copy(isActive = !user.isActive)
            dao.updateUser(updated)
            dao.insertAuditLog(
                AdminAuditLogEntity(
                    id = "aud_${UUID.randomUUID().toString().take(12)}",
                    adminUserId = adminId,
                    action = if (updated.isActive) "ACTIVATE_USER" else "SUSPEND_USER",
                    targetId = targetUserId,
                    payload = """{"username":"${user.username}","active":${updated.isActive}}""",
                    createdAt = now,
                ),
            )
            val statusLabel = if (updated.isActive) "activated" else "suspended"
            AtomicResult(true, data = updated, message = "${user.username} $statusLabel.")
        }
    }

    suspend fun createMatch(adminId: String, match: MatchEntity): AtomicResult<MatchEntity> =
        withContext(Dispatchers.IO) {
            val bodyGuard = Settlement.computeMarginGuard(match.homeOdds, match.awayOdds, "Body")
            val ouGuard = Settlement.computeMarginGuard(match.overOdds, match.underOdds, "O/U")
            if (bodyGuard.isNegativeMargin) {
                return@withContext AtomicResult(false, message = bodyGuard.message)
            }
            if (ouGuard.isNegativeMargin) {
                return@withContext AtomicResult(false, message = ouGuard.message)
            }
            if (!Settlement.isValidMyanmarOddsLabel(match.mmOddsLabel)) {
                return@withContext AtomicResult(false, message = "Myanmar odds tag must match e.g. 2-80, 1+50, or 0-90.")
            }
            val now = clockMs()
            db.withTransaction {
            dao.insertMatch(match)
            dao.insertAuditLog(
                AdminAuditLogEntity(
                    id = "aud_${UUID.randomUUID().toString().take(12)}",
                    adminUserId = adminId,
                    action = "CREATE_MATCH",
                    targetId = match.id,
                    payload = """{"fixture":"${match.homeTeam} vs ${match.awayTeam}","body":${match.bodyLine},"mm":"${match.mmOddsLabel}"}""",
                    createdAt = now,
                ),
            )
            AtomicResult(true, data = match, message = "Fixture ${match.homeTeam} vs ${match.awayTeam} published.")
        }
    }

    suspend fun deleteMatchIfNoSlips(
        adminId: String,
        matchId: String,
    ): AtomicResult<Unit> = withContext(Dispatchers.IO) {
        val now = clockMs()
        db.withTransaction {
            val match = dao.getMatchById(matchId)
                ?: return@withTransaction AtomicResult(false, message = "Match not found.")
            if (match.status != "scheduled") {
                return@withTransaction AtomicResult(false, message = "Only scheduled matches can be deleted. Use Re-settle or Void instead.")
            }
            val legCount = dao.getLegCountForMatch(matchId)
            if (legCount > 0) {
                return@withTransaction AtomicResult(
                    false,
                    message = "Cannot delete: $legCount pick slip leg(s) are already locked on this match. Use Void to refund safely.",
                )
            }
            dao.deleteMatchById(matchId)
            dao.insertAuditLog(
                AdminAuditLogEntity(
                    id = "aud_${UUID.randomUUID().toString().take(12)}",
                    adminUserId = adminId,
                    action = "DELETE_MATCH",
                    targetId = matchId,
                    payload = """{"fixture":"${match.homeTeam} vs ${match.awayTeam}"}""",
                    createdAt = now,
                ),
            )
            AtomicResult(true, data = Unit, message = "Deleted fixture ${match.homeTeam} vs ${match.awayTeam}.")
        }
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
    ): AtomicResult<MatchEntity> = withContext(Dispatchers.IO) {
        val bodyGuard = Settlement.computeMarginGuard(homeOdds, awayOdds, "Body")
        val ouGuard = Settlement.computeMarginGuard(overOdds, underOdds, "O/U")
        if (bodyGuard.isNegativeMargin) return@withContext AtomicResult(false, message = bodyGuard.message)
        if (ouGuard.isNegativeMargin) return@withContext AtomicResult(false, message = ouGuard.message)
        if (!Settlement.isValidMyanmarOddsLabel(mmOddsLabel)) {
            return@withContext AtomicResult(false, message = "Invalid Myanmar odds tag (use e.g. 1-80 or 1+50).")
        }
        val now = clockMs()
        db.withTransaction {
            val match = dao.getMatchById(matchId)
                ?: return@withTransaction AtomicResult(false, message = "Match not found.")
            if (match.status != "scheduled") {
                return@withTransaction AtomicResult(false, message = "Cannot edit odds after match is settled or voided.")
            }
            val updated = match.copy(
                bodyLine = bodyLine,
                mmOddsLabel = mmOddsLabel.trim(),
                homeOdds = homeOdds,
                awayOdds = awayOdds,
                ouLine = ouLine,
                overOdds = overOdds,
                underOdds = underOdds,
                baseMaxCap = baseMaxCap.coerceAtLeast(Settlement.MIN_DYNAMIC_CAP),
            )
            dao.updateMatch(updated)
            dao.insertAuditLog(
                AdminAuditLogEntity(
                    id = "aud_${UUID.randomUUID().toString().take(12)}",
                    adminUserId = adminId,
                    action = "UPDATE_ODDS",
                    targetId = matchId,
                    payload = """{"body":$bodyLine,"mm":"$mmOddsLabel","ou":$ouLine}""",
                    createdAt = now,
                ),
            )
            AtomicResult(true, data = updated, message = "Odds updated (locked slips unchanged).")
        }
    }

    suspend fun settleMatchAtomic(
        adminId: String,
        matchId: String,
        homeScore: Int,
        awayScore: Int,
        idempotencyKey: String,
    ): AtomicResult<Int> {
        return settleOrResettleInternal(
            adminId = adminId,
            matchId = matchId,
            homeScore = homeScore,
            awayScore = awayScore,
            reason = "Official 90' full-time settlement",
            isResettle = false,
            idempotencyKey = idempotencyKey,
        )
    }

    suspend fun resettleMatchAtomic(
        adminId: String,
        matchId: String,
        homeScore: Int,
        awayScore: Int,
        reason: String,
        idempotencyKey: String,
    ): AtomicResult<Int> {
        if (reason.trim().isEmpty()) {
            return AtomicResult(false, message = "A reason note is required for re-settlement audit.")
        }
        return settleOrResettleInternal(
            adminId = adminId,
            matchId = matchId,
            homeScore = homeScore,
            awayScore = awayScore,
            reason = reason.trim(),
            isResettle = true,
            idempotencyKey = idempotencyKey,
        )
    }

    private suspend fun settleOrResettleInternal(
        adminId: String,
        matchId: String,
        homeScore: Int,
        awayScore: Int,
        reason: String,
        isResettle: Boolean,
        idempotencyKey: String,
    ): AtomicResult<Int> = withContext(Dispatchers.IO) {
        if (homeScore < 0 || awayScore < 0) {
            return@withContext AtomicResult(false, message = "Scores cannot be negative.")
        }
        val action = if (isResettle) "RESETTLE_MATCH" else "SETTLE_MATCH"
        val now = clockMs()
        db.withTransaction {
            val duplicateAudit = dao.findAuditByActionAndIdempotencyKey(action, idempotencyKey)
            if (duplicateAudit != null) {
                return@withTransaction AtomicResult(
                    success = true,
                    data = 0,
                    message = "Settlement already processed (idempotent).",
                    wasDuplicate = true,
                )
            }

            val match = dao.getMatchById(matchId)
                ?: return@withTransaction AtomicResult(false, message = "Match not found.")
            if (!isResettle && match.status == "finished") {
                return@withTransaction AtomicResult(
                    false,
                    message = "Match already settled. Use Re-settle with an audit reason.",
                )
            }
            if (match.status == "void" && !isResettle) {
                return@withTransaction AtomicResult(false, message = "Match is voided.")
            }

            val newVersion = match.settlementVersion + 1
            dao.updateMatch(
                match.copy(
                    status = "finished",
                    homeScore = homeScore,
                    awayScore = awayScore,
                    settlementVersion = newVersion,
                ),
            )

            val affectedLegs = dao.getLegsForMatch(matchId)
            val updatedLegs = affectedLegs.map { leg ->
                leg.copy(legOutcome = evaluateLeg(leg, homeScore, awayScore).wireName)
            }
            if (updatedLegs.isNotEmpty()) {
                dao.updateLegs(updatedLegs)
            }

            val affectedSlipIds = affectedLegs.mapTo(LinkedHashSet()) { it.slipId }.toList()
            val updatedSlipsList = mutableListOf<PickSlipEntity>()
            val newLedgerEntries = mutableListOf<PointLedgerEntity>()

            if (affectedSlipIds.isNotEmpty()) {
                val slipsById = dao.getSlipsByIds(affectedSlipIds).associateBy { it.id }
                val legsBySlipId = dao.getLegsForSlips(affectedSlipIds).groupBy { it.slipId }
                val userIds = slipsById.values.mapTo(LinkedHashSet()) { it.userId }.toList()
                val usersById = dao.getUsersByIds(userIds).associateByTo(mutableMapOf()) { it.id }
                val dirtyUserIds = mutableSetOf<String>()

                for (slipId in affectedSlipIds) {
                    val slip = slipsById[slipId] ?: continue
                    val slipLegs = legsBySlipId[slipId].orEmpty()
                    val previousPayout = slip.actualPayout

                    val (newStatus, newPayout) = if (slip.betType == "mix") {
                        val result = Settlement.settleMixSlip(
                            legs = slipLegs.map {
                                MixLegInput(
                                    lockedOdds = it.lockedOdds,
                                    outcome = LegOutcome.fromWire(it.legOutcome),
                                )
                            },
                            stakePoints = slip.stakePoints,
                            maxPayoutCap = slip.maxPayoutCap,
                        )
                        result.status to result.payout
                    } else {
                        val leg = slipLegs.firstOrNull() ?: continue
                        val result = Settlement.settleSingleSlip(
                            lockedOdds = leg.lockedOdds,
                            outcome = LegOutcome.fromWire(leg.legOutcome),
                            stakePoints = slip.stakePoints,
                            maxPayoutCap = slip.maxPayoutCap,
                        )
                        result.status to result.payout
                    }

                    updatedSlipsList.add(slip.copy(status = newStatus, actualPayout = newPayout))

                    val delta = newPayout - previousPayout
                    if (delta != 0L && newStatus != "pending") {
                        val user = usersById[slip.userId]
                        if (user != null) {
                            val adjustedBalance = (user.pointBalance + delta).coerceAtLeast(0L)
                            usersById[user.id] = user.copy(pointBalance = adjustedBalance)
                            dirtyUserIds.add(user.id)
                            val entryType = when {
                                isResettle -> "adjustment"
                                newStatus == "refund" || newStatus == "void" -> "refund"
                                else -> "pick_return"
                            }
                            val note = if (isResettle) {
                                "Re-settle v$newVersion ($homeScore-$awayScore): $reason"
                            } else {
                                "Settled $newStatus (FT $homeScore-$awayScore)"
                            }
                            newLedgerEntries.add(
                                PointLedgerEntity(
                                    id = "ldg_${UUID.randomUUID().toString().take(12)}",
                                    userId = user.id,
                                    entryType = entryType,
                                    deltaPoints = delta,
                                    refId = slip.id,
                                    note = note,
                                    idempotencyKey = "$idempotencyKey:$slipId:v$newVersion",
                                    createdAt = now,
                                ),
                            )
                        }
                    }
                }

                if (updatedSlipsList.isNotEmpty()) dao.updateSlips(updatedSlipsList)
                if (dirtyUserIds.isNotEmpty()) dao.updateUsers(dirtyUserIds.mapNotNull { usersById[it] })
                if (newLedgerEntries.isNotEmpty()) dao.insertLedgerEntries(newLedgerEntries)
            }

            val updatedSlips = updatedSlipsList.size
            dao.insertAuditLog(
                AdminAuditLogEntity(
                    id = "aud_${UUID.randomUUID().toString().take(12)}",
                    adminUserId = adminId,
                    action = action,
                    targetId = matchId,
                    idempotencyKey = idempotencyKey,
                    payload = """{"score":"$homeScore-$awayScore","version":$newVersion,"slips":$updatedSlips,"reason":"${reason.replace("\"", "'")}"}""",
                    createdAt = now,
                ),
            )

            AtomicResult(
                true,
                data = updatedSlips,
                message = "FT $homeScore-$awayScore settled (v$newVersion) across $updatedSlips slip(s).",
            )
        }
    }

    suspend fun voidMatchAtomic(
        adminId: String,
        matchId: String,
        reason: String,
        idempotencyKey: String,
    ): AtomicResult<Int> = withContext(Dispatchers.IO) {
        val cleanReason = reason.trim().ifEmpty { "Match abandoned / voided by admin" }
        val now = clockMs()
        db.withTransaction {
            val duplicateAudit = dao.findAuditByActionAndIdempotencyKey("VOID_MATCH", idempotencyKey)
            if (duplicateAudit != null) {
                return@withTransaction AtomicResult(
                    success = true,
                    data = 0,
                    message = "Match void already processed (idempotent).",
                    wasDuplicate = true,
                )
            }

            val match = dao.getMatchById(matchId)
                ?: return@withTransaction AtomicResult(false, message = "Match not found.")
            if (match.status == "void") {
                return@withTransaction AtomicResult(false, message = "Match is already voided.")
            }

            val newVersion = match.settlementVersion + 1
            dao.updateMatch(
                match.copy(
                    status = "void",
                    homeScore = null,
                    awayScore = null,
                    settlementVersion = newVersion,
                ),
            )

            val affectedLegs = dao.getLegsForMatch(matchId)
            val voidedLegs = affectedLegs.map { it.copy(legOutcome = LegOutcome.VOID.wireName) }
            if (voidedLegs.isNotEmpty()) {
                dao.updateLegs(voidedLegs)
            }

            val affectedSlipIds = affectedLegs.mapTo(LinkedHashSet()) { it.slipId }.toList()
            val updatedSlipsList = mutableListOf<PickSlipEntity>()
            val newLedgerEntries = mutableListOf<PointLedgerEntity>()

            if (affectedSlipIds.isNotEmpty()) {
                val slipsById = dao.getSlipsByIds(affectedSlipIds).associateBy { it.id }
                val legsBySlipId = dao.getLegsForSlips(affectedSlipIds).groupBy { it.slipId }
                val userIds = slipsById.values.mapTo(LinkedHashSet()) { it.userId }.toList()
                val usersById = dao.getUsersByIds(userIds).associateByTo(mutableMapOf()) { it.id }
                val dirtyUserIds = mutableSetOf<String>()

                for (slipId in affectedSlipIds) {
                    val slip = slipsById[slipId] ?: continue
                    val slipLegs = legsBySlipId[slipId].orEmpty()
                    val previousPayout = slip.actualPayout

                    val (newStatus, newPayout) = if (slip.betType == "mix") {
                        val result = Settlement.settleMixSlip(
                            legs = slipLegs.map {
                                MixLegInput(
                                    lockedOdds = it.lockedOdds,
                                    outcome = LegOutcome.fromWire(it.legOutcome),
                                )
                            },
                            stakePoints = slip.stakePoints,
                            maxPayoutCap = slip.maxPayoutCap,
                        )
                        result.status to result.payout
                    } else {
                        "void" to slip.stakePoints
                    }

                    updatedSlipsList.add(slip.copy(status = newStatus, actualPayout = newPayout))

                    val delta = newPayout - previousPayout
                    if (delta != 0L && newStatus != "pending") {
                        val user = usersById[slip.userId]
                        if (user != null) {
                            val adjustedBalance = (user.pointBalance + delta).coerceAtLeast(0L)
                            usersById[user.id] = user.copy(pointBalance = adjustedBalance)
                            dirtyUserIds.add(user.id)
                            newLedgerEntries.add(
                                PointLedgerEntity(
                                    id = "ldg_${UUID.randomUUID().toString().take(12)}",
                                    userId = user.id,
                                    entryType = if (previousPayout > 0L) "adjustment" else "refund",
                                    deltaPoints = delta,
                                    refId = slip.id,
                                    note = "Voided (${match.homeTeam} vs ${match.awayTeam}): $cleanReason",
                                    idempotencyKey = "$idempotencyKey:$slipId:void",
                                    createdAt = now,
                                ),
                            )
                        }
                    }
                }

                if (updatedSlipsList.isNotEmpty()) dao.updateSlips(updatedSlipsList)
                if (dirtyUserIds.isNotEmpty()) dao.updateUsers(dirtyUserIds.mapNotNull { usersById[it] })
                if (newLedgerEntries.isNotEmpty()) dao.insertLedgerEntries(newLedgerEntries)
            }

            val refundedCount = updatedSlipsList.size
            dao.insertAuditLog(
                AdminAuditLogEntity(
                    id = "aud_${UUID.randomUUID().toString().take(12)}",
                    adminUserId = adminId,
                    action = "VOID_MATCH",
                    targetId = matchId,
                    idempotencyKey = idempotencyKey,
                    payload = """{"slips":$refundedCount,"reason":"${cleanReason.replace("\"", "'")}"}""",
                    createdAt = now,
                ),
            )

            AtomicResult(
                true,
                data = refundedCount,
                message = "ပွဲဖျက်ပြီးပါပြီ — updated $refundedCount slip(s) (Mix void legs set to 1.0x push).",
            )
        }
    }

    private fun evaluateLeg(leg: PickLegEntity, homeScore: Int, awayScore: Int): LegOutcome {
        return when (leg.marketType) {
            "body" -> {
                // Note: for away legs, lockedLine is stored from away perspective; convert back to home line
                val homeLine = if (leg.selection == "away") -leg.lockedLine else leg.lockedLine
                val pick = if (leg.selection == "away") BodyPick.AWAY else BodyPick.HOME
                LegOutcome.fromOutcome5(
                    Settlement.evaluateBodyOutcome(homeScore, awayScore, homeLine, pick),
                )
            }
            "ou" -> {
                val pick = if (leg.selection == "under") OverUnderPick.UNDER else OverUnderPick.OVER
                LegOutcome.fromOutcome5(
                    Settlement.evaluateOverUnderOutcome(homeScore, awayScore, leg.lockedLine, pick),
                )
            }
            else -> LegOutcome.PENDING
        }
    }

    private data class Quad(
        val line: Double,
        val odds: Double,
        val sideExp: Long,
        val oppExp: Long,
    )
}
