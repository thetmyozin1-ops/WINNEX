package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AdminAuditLogEntity
import com.example.data.MatchEntity
import com.example.data.PickSelectionInput
import com.example.data.PointLedgerEntity
import com.example.data.SlipWithLegs
import com.example.data.UserEntity
import com.example.data.cloud.FirestoreWinnexRepository
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Per-user scoped ViewModel keyed by Firebase Auth UID.
 * All Firestore streams start only after the user's cloud profile is verified/bootstrapped.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CloudWinnexViewModel(
    private val repository: FirestoreWinnexRepository,
    private val currentUserId: String,
    private val firebaseUser: FirebaseUser,
) : ViewModel() {

    private val _isProfileReady = MutableStateFlow(false)
    val isProfileReady: StateFlow<Boolean> = _isProfileReady.asStateFlow()

    private val _profileError = MutableStateFlow<String?>(null)
    val profileError: StateFlow<String?> = _profileError.asStateFlow()

    private val _slipSelections = MutableStateFlow<Map<String, PickSelectionInput>>(emptyMap())
    val slipSelections: StateFlow<Map<String, PickSelectionInput>> = _slipSelections.asStateFlow()

    private val _toasts = MutableSharedFlow<ToastEvent>(extraBufferCapacity = 10)
    val toasts: SharedFlow<ToastEvent> = _toasts.asSharedFlow()

    private val _clockRefreshTrigger = MutableStateFlow(0L)
    val nowMs: StateFlow<Long> = _clockRefreshTrigger
        .flatMapLatest {
            flow {
                while (true) {
                    emit(System.currentTimeMillis())
                    delay(30_000L)
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), System.currentTimeMillis())

    val currentUser: StateFlow<UserEntity?> = _isProfileReady
        .flatMapLatest { ready ->
            if (!ready) flowOf(null)
            else repository.observeUser(currentUserId).safeCatch("observeUser", null)
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    private val isAdminFlow: Flow<Boolean> = currentUser
        .map { it?.role == "admin" }
        .distinctUntilChanged()

    val matches: StateFlow<List<MatchEntity>> = _isProfileReady
        .flatMapLatest { ready ->
            if (!ready) flowOf(emptyList())
            else repository.observeMatches().safeCatch("observeMatches", emptyList())
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val allUsers: StateFlow<List<UserEntity>> = isAdminFlow
        .flatMapLatest { admin ->
            if (!admin) flowOf(emptyList())
            else repository.observeAllUsers().safeCatch("observeAllUsers", emptyList())
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val allSlips: StateFlow<List<SlipWithLegs>> = isAdminFlow
        .flatMapLatest { admin ->
            if (!admin) flowOf(emptyList())
            else repository.observeAllSlips().safeCatch("observeAllSlips", emptyList())
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val userSlips: StateFlow<List<SlipWithLegs>> = _isProfileReady
        .flatMapLatest { ready ->
            if (!ready) flowOf(emptyList())
            else repository.observeSlipsForUser(currentUserId).safeCatch("observeUserSlips", emptyList())
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val userLedger: StateFlow<List<PointLedgerEntity>> = _isProfileReady
        .flatMapLatest { ready ->
            if (!ready) flowOf(emptyList())
            else repository.observeLedgerForUser(currentUserId).safeCatch("observeUserLedger", emptyList())
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val auditLogs: StateFlow<List<AdminAuditLogEntity>> = isAdminFlow
        .flatMapLatest { admin ->
            if (!admin) flowOf(emptyList())
            else repository.observeAuditLogs().safeCatch("observeAuditLogs", emptyList())
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    init {
        bootstrapProfile()
    }

    fun retryBootstrap() {
        bootstrapProfile()
    }

    private fun bootstrapProfile() {
        viewModelScope.launch {
            _profileError.value = null
            _isProfileReady.value = false
            val res = repository.ensureProfileForCurrentUser(firebaseUser)
            if (res.isSuccess) {
                _isProfileReady.value = true
            } else {
                _profileError.value = res.exceptionOrNull()?.localizedMessage
                    ?: "Failed to initialize cloud profile."
            }
        }
    }

    fun toggleSelection(match: MatchEntity, marketType: String, selection: String) {
        val now = System.currentTimeMillis()
        if (match.status != "scheduled" || now >= match.kickoffAt) {
            _clockRefreshTrigger.value = now
            emitToast("Match is locked after kickoff.", isError = true)
            return
        }

        val current = _slipSelections.value.toMutableMap()
        val existing = current[match.id]
        if (existing != null && existing.marketType == marketType && existing.selection == selection) {
            current.remove(match.id)
            _slipSelections.value = current
            return
        }

        if (existing == null && current.size >= 10) {
            emitToast("Maximum 10 legs per Mix slip.", isError = true)
            return
        }

        val (line, odds) = when (marketType to selection) {
            "body" to "home" -> match.bodyLine to match.homeOdds
            "body" to "away" -> -match.bodyLine to match.awayOdds
            "ou" to "over" -> match.ouLine to match.overOdds
            else -> match.ouLine to match.underOdds
        }

        current[match.id] = PickSelectionInput(
            matchId = match.id,
            matchLabel = "${match.homeTeam} vs ${match.awayTeam}",
            marketType = marketType,
            selection = selection,
            lockedLine = line,
            lockedOdds = odds,
            mmOddsLabel = if (marketType == "body") match.mmOddsLabel else "",
        )
        _slipSelections.value = current
        if (existing != null) {
            emitToast("Replaced leg for ${match.homeTeam} vs ${match.awayTeam}.")
        }
    }

    fun removeSelection(matchId: String) {
        _slipSelections.value = _slipSelections.value - matchId
    }

    fun clearSlip() {
        _slipSelections.value = emptyMap()
    }

    fun submitSlip(stakePoints: Long, onSuccess: () -> Unit) {
        val user = currentUser.value ?: return
        val legs = _slipSelections.value.values.toList()
        if (legs.isEmpty()) return

        val betType = when {
            legs.size > 1 -> "mix"
            legs.first().marketType == "ou" -> "ou"
            else -> "body"
        }

        viewModelScope.launch {
            val result = repository.placePickAtomic(
                userId = user.id,
                userDisplayName = user.username,
                betType = betType,
                stakePoints = stakePoints,
                legs = legs,
                idempotencyKey = "slip-${user.id}-${UUID.randomUUID()}",
            )
            emitToast(result.message, isError = !result.success)
            if (result.success) {
                _slipSelections.value = emptyMap()
                onSuccess()
            }
        }
    }

    fun toggleUserActive(targetUserId: String) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.toggleUserActive(admin.id, targetUserId)
            emitToast(res.message, isError = !res.success)
        }
    }

    fun setUserRole(targetUserId: String, newRole: String) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.setUserRole(admin.id, targetUserId, newRole)
            emitToast(res.message, isError = !res.success)
        }
    }

    fun adjustPoints(targetUserId: String, delta: Long, entryType: String, note: String) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.adminAdjustPointsAtomic(
                adminId = admin.id,
                targetUserId = targetUserId,
                deltaPoints = delta,
                entryType = entryType,
                note = note,
                idempotencyKey = "adm-pts-${UUID.randomUUID()}",
            )
            emitToast(res.message, isError = !res.success)
        }
    }

    fun createMatch(match: MatchEntity) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.createMatch(admin.id, match)
            emitToast(res.message, isError = !res.success)
        }
    }

    fun deleteMatch(matchId: String) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.deleteMatchIfNoSlips(admin.id, matchId)
            emitToast(res.message, isError = !res.success)
        }
    }

    fun updateOdds(
        matchId: String,
        bodyLine: Double,
        mmLabel: String,
        homeOdds: Double,
        awayOdds: Double,
        ouLine: Double,
        overOdds: Double,
        underOdds: Double,
        baseMaxCap: Long,
    ) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.updateMatchOdds(
                adminId = admin.id,
                matchId = matchId,
                bodyLine = bodyLine,
                mmOddsLabel = mmLabel,
                homeOdds = homeOdds,
                awayOdds = awayOdds,
                ouLine = ouLine,
                overOdds = overOdds,
                underOdds = underOdds,
                baseMaxCap = baseMaxCap,
            )
            emitToast(res.message, isError = !res.success)
        }
    }

    fun settleMatch(matchId: String, homeScore: Int, awayScore: Int) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.settleMatchAtomic(
                adminId = admin.id,
                matchId = matchId,
                homeScore = homeScore,
                awayScore = awayScore,
                idempotencyKey = "settle-$matchId-${UUID.randomUUID()}",
            )
            emitToast(res.message, isError = !res.success)
        }
    }

    fun resettleMatch(matchId: String, homeScore: Int, awayScore: Int, reason: String) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.resettleMatchAtomic(
                adminId = admin.id,
                matchId = matchId,
                homeScore = homeScore,
                awayScore = awayScore,
                reason = reason,
                idempotencyKey = "resettle-$matchId-${UUID.randomUUID()}",
            )
            emitToast(res.message, isError = !res.success)
        }
    }

    fun voidMatch(matchId: String, reason: String) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.voidMatchAtomic(
                adminId = admin.id,
                matchId = matchId,
                reason = reason,
                idempotencyKey = "void-$matchId-${UUID.randomUUID()}",
            )
            emitToast(res.message, isError = !res.success)
        }
    }

    private fun <T> Flow<T>.safeCatch(streamName: String, fallback: T): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error in $streamName", rootError)
        emitToast(rootError.message ?: "Sync error ($streamName)", isError = true)
        emit(fallback)
    }

    private fun emitToast(message: String, isError: Boolean = false) {
        _toasts.tryEmit(ToastEvent(message = message, isError = isError))
    }

    private companion object {
        const val TAG = "CloudWinnexVM"
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
