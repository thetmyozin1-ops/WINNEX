package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AdminAuditLogEntity
import com.example.data.MatchEntity
import com.example.data.PickSelectionInput
import com.example.data.PointLedgerEntity
import com.example.data.PreferencesManager
import com.example.data.SlipWithLegs
import com.example.data.UserEntity
import com.example.data.WinnexDatabase
import com.example.data.WinnexRepository
import com.example.data.WinnexThemeMode
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ToastEvent(
    val message: String,
    val isError: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class WinnexViewModel(application: Application) : AndroidViewModel(application) {
    private val db = WinnexDatabase.getInstance(application)
    private val repository = WinnexRepository(db)
    private val prefs = PreferencesManager(application)

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    val needsOwnerSetup: StateFlow<Boolean> = repository.userCountFlow
        .map { it == 0 }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _isAuthLoading = MutableStateFlow(false)
    val isAuthLoading: StateFlow<Boolean> = _isAuthLoading.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _activeUserId = MutableStateFlow<String?>(null)

    private val _slipSelections = MutableStateFlow<Map<String, PickSelectionInput>>(emptyMap())
    val slipSelections: StateFlow<Map<String, PickSelectionInput>> = _slipSelections.asStateFlow()

    private val _clockRefreshTrigger = MutableStateFlow(0L)
    val nowMs: StateFlow<Long> = _activeUserId
        .flatMapLatest { id ->
            if (id == null) {
                flowOf(System.currentTimeMillis())
            } else {
                _clockRefreshTrigger.flatMapLatest {
                    flow {
                        while (true) {
                            emit(System.currentTimeMillis())
                            delay(30_000L)
                        }
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), System.currentTimeMillis())

    private val _toasts = MutableSharedFlow<ToastEvent>(extraBufferCapacity = 10)
    val toasts: SharedFlow<ToastEvent> = _toasts.asSharedFlow()

    val themeMode: StateFlow<WinnexThemeMode> = prefs.themeMode
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WinnexThemeMode.PITCH_DARK)

    val currentUser: StateFlow<UserEntity?> = _activeUserId
        .flatMapLatest { id -> if (id == null) flowOf(null) else repository.observeUser(id) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val isAdminFlow = currentUser
        .map { it?.role == "admin" }
        .distinctUntilChanged()

    // Gate match/slip/ledger/admin queries behind active session role to avoid idle DB churn
    val matches: StateFlow<List<MatchEntity>> = _activeUserId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.allMatches }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allUsers: StateFlow<List<UserEntity>> = isAdminFlow
        .flatMapLatest { admin -> if (admin) repository.allUsers else flowOf(emptyList()) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allSlips: StateFlow<List<SlipWithLegs>> = isAdminFlow
        .flatMapLatest { admin -> if (admin) repository.allSlips else flowOf(emptyList()) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val userSlips: StateFlow<List<SlipWithLegs>> = _activeUserId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeSlipsForUser(id) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val userLedger: StateFlow<List<PointLedgerEntity>> = _activeUserId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeLedgerForUser(id) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val auditLogs: StateFlow<List<AdminAuditLogEntity>> = isAdminFlow
        .flatMapLatest { admin -> if (admin) repository.auditLogs else flowOf(emptyList()) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            prefs.sessionInfo.collect { session ->
                if (session.userId != null && !session.isExpired()) {
                    val user = repository.getUserById(session.userId)
                    if (user != null && user.isActive) {
                        _activeUserId.value = user.id
                    } else {
                        prefs.clearSession()
                        _activeUserId.value = null
                    }
                } else {
                    if (session.userId != null) {
                        prefs.clearSession()
                    }
                    _activeUserId.value = null
                }
                _isReady.value = true
            }
        }
    }

    fun setTheme(mode: WinnexThemeMode) {
        viewModelScope.launch(Dispatchers.IO) {
            prefs.setThemeMode(mode)
        }
    }

    fun setupOwnerAdmin(username: String, password: String, confirmPassword: String) {
        if (_isAuthLoading.value) return
        if (password != confirmPassword) {
            _authError.value = "Passwords do not match."
            return
        }
        viewModelScope.launch {
            _isAuthLoading.value = true
            _authError.value = null
            val result = repository.bootstrapOwnerAdmin(username, password)
            _isAuthLoading.value = false
            if (result.success && result.data != null) {
                _activeUserId.value = result.data.id
                _slipSelections.value = emptyMap()
                launch(Dispatchers.IO) { prefs.saveSession(result.data.id) }
                emitToast(result.message)
            } else {
                _authError.value = result.message
            }
        }
    }

    fun login(username: String, password: String) {
        if (_isAuthLoading.value) return
        viewModelScope.launch {
            _isAuthLoading.value = true
            _authError.value = null
            val result = repository.authenticate(username, password)
            _isAuthLoading.value = false
            if (result.success && result.data != null) {
                _activeUserId.value = result.data.id
                _slipSelections.value = emptyMap()
                launch(Dispatchers.IO) { prefs.saveSession(result.data.id) }
                emitToast(result.message)
            } else {
                _authError.value = result.message
            }
        }
    }

    fun clearAuthError() {
        _authError.value = null
    }

    fun changeOwnPassword(
        currentPassword: String,
        newPassword: String,
        confirmPassword: String,
        onSuccess: () -> Unit,
    ) {
        val user = currentUser.value ?: return
        if (newPassword != confirmPassword) {
            emitToast("New passwords do not match.", isError = true)
            return
        }
        viewModelScope.launch {
            val res = repository.changeOwnPassword(user.id, currentPassword, newPassword)
            emitToast(res.message, isError = !res.success)
            if (res.success) onSuccess()
        }
    }

    fun logout() {
        _activeUserId.value = null
        _slipSelections.value = emptyMap()
        _authError.value = null
        viewModelScope.launch(Dispatchers.IO) {
            prefs.clearSession()
            emitToast("Signed out safely.")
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

    // Admin actions
    fun createUser(username: String, password: String, role: String, initialPoints: Long) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.createUser(admin.id, username, password, role, initialPoints)
            emitToast(res.message, isError = !res.success)
        }
    }

    fun resetPassword(targetUserId: String, newPassword: String) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.resetUserPassword(admin.id, targetUserId, newPassword)
            emitToast(res.message, isError = !res.success)
        }
    }

    fun toggleUserActive(targetUserId: String) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.toggleUserActive(admin.id, targetUserId)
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

    private fun emitToast(message: String, isError: Boolean = false) {
        _toasts.tryEmit(ToastEvent(message = message, isError = isError))
    }
}
