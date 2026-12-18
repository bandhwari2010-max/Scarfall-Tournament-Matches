package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.LeaderboardEntry
import com.example.data.model.MapKey
import com.example.data.model.MatchFormat
import com.example.data.model.MatchStatus
import com.example.data.model.RoomCredentials
import com.example.data.model.TeamRegistration
import com.example.data.model.TournamentMatch
import com.example.data.model.UiState
import com.example.data.repository.QuickResultDraft
import com.example.data.repository.TournamentRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AdminDashboardModel(
    val isAdminAccount: Boolean,
    val matches: List<TournamentMatch>,
    val selectedMatch: TournamentMatch?,
    val registrations: List<TeamRegistration>,
    val roomCredentials: RoomCredentials?,
    val results: List<LeaderboardEntry>
)

class AdminViewModel(
    private val repository: TournamentRepository,
    private val currentUserId: String
) : ViewModel() {

    companion object {
        const val DEFAULT_ADMIN_PIN = "1234"
    }

    private val _isUnlocked = MutableStateFlow(false)
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()

    private val _pinError = MutableStateFlow<String?>(null)
    val pinError: StateFlow<String?> = _pinError.asStateFlow()

    private val _selectedMatchId = MutableStateFlow<String?>(null)
    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val isAdminFlow = repository.observeIsAdmin(currentUserId)
    private val matchesFlow = repository.observeMatches()

    @OptIn(ExperimentalCoroutinesApi::class)
    val dashboardState: StateFlow<UiState<AdminDashboardModel>> = combine(
        isAdminFlow,
        matchesFlow,
        _selectedMatchId
    ) { isAdmin, matches, selectedId ->
        Triple(isAdmin, matches, matches.firstOrNull { it.id == selectedId } ?: matches.firstOrNull())
    }.flatMapLatest { (isAdmin, matches, selectedMatch) ->
        if (selectedMatch == null) {
            flowOf(AdminDashboardModel(isAdmin, matches, null, emptyList(), null, emptyList()))
        } else {
            val roomFlow = if (isAdmin) {
                repository.observeRoomCredentials(selectedMatch.id)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        emit(null)
                    }
            } else {
                flowOf(null)
            }
            combine(
                repository.observeRegistrations(selectedMatch.id),
                roomFlow,
                repository.observeResults(selectedMatch.id)
            ) { regs, room, results ->
                AdminDashboardModel(
                    isAdminAccount = isAdmin,
                    matches = matches,
                    selectedMatch = selectedMatch,
                    registrations = regs,
                    roomCredentials = room,
                    results = results
                )
            }
        }
    }.map<AdminDashboardModel, UiState<AdminDashboardModel>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w("AdminVM", "Error loading admin dashboard", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load admin console"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    fun verifyPin(pin: String) {
        if (pin == DEFAULT_ADMIN_PIN) {
            _isUnlocked.value = true
            _pinError.value = null
        } else {
            _pinError.value = "Incorrect PIN. Try 1234."
        }
    }

    fun lockPanel() {
        _isUnlocked.value = false
    }

    fun selectMatch(matchId: String) {
        _selectedMatchId.value = matchId
    }

    fun clearMessage() {
        _statusMessage.value = null
    }

    fun saveMatch(
        existingMatchId: String?,
        title: String,
        modeMap: String,
        mapKey: MapKey,
        format: MatchFormat,
        status: MatchStatus,
        scheduledAtMillis: Long,
        maxSlots: Long,
        prizeBadge: String,
        youtubeUrl: String,
        killPointValue: Long,
        roomLive: Boolean,
        roomId: String,
        roomPassword: String,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.upsertMatch(
                existingMatchId = existingMatchId,
                title = title,
                modeMap = modeMap,
                mapKey = mapKey,
                format = format,
                status = status,
                scheduledAtMillis = scheduledAtMillis,
                maxSlots = maxSlots,
                prizeBadge = prizeBadge,
                youtubeUrl = youtubeUrl,
                killPointValue = killPointValue,
                roomLive = roomLive,
                roomId = roomId,
                roomPassword = roomPassword
            )
            _isBusy.value = false
            result.fold(
                onSuccess = { savedId ->
                    _selectedMatchId.value = savedId
                    _statusMessage.value = if (existingMatchId == null) "Tournament created!" else "Tournament updated!"
                    onSaved()
                },
                onFailure = {
                    _statusMessage.value = it.localizedMessage ?: "Failed to save match"
                }
            )
        }
    }

    fun toggleRoomLive(matchId: String, roomLive: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.toggleRoomLive(matchId, roomLive)
            _isBusy.value = false
            _statusMessage.value = result.fold(
                onSuccess = { if (roomLive) "Room Live ON — Credentials unlocked for confirmed teams" else "Room Live OFF — Credentials locked" },
                onFailure = { it.localizedMessage ?: "Failed to toggle Room Live" }
            )
        }
    }

    fun approveRegistration(matchId: String, registrationId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.approveRegistration(matchId, registrationId)
            _isBusy.value = false
            _statusMessage.value = result.fold(
                onSuccess = { "Team slot confirmed!" },
                onFailure = { it.localizedMessage ?: "Failed to approve team" }
            )
        }
    }

    fun removeRegistration(matchId: String, registrationId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.removeRegistration(matchId, registrationId)
            _isBusy.value = false
            _statusMessage.value = result.fold(
                onSuccess = { "Registration removed." },
                onFailure = { it.localizedMessage ?: "Failed to remove team" }
            )
        }
    }

    fun publishResults(matchId: String, killPointValue: Long, entries: List<QuickResultDraft>) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.publishResults(matchId, killPointValue, entries)
            _isBusy.value = false
            _statusMessage.value = result.fold(
                onSuccess = { "Leaderboard recalculated & published!" },
                onFailure = { it.localizedMessage ?: "Failed to publish results" }
            )
        }
    }

    fun seedSampleData() {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.seedSampleTournaments(force = true)
            _isBusy.value = false
            _statusMessage.value = result.fold(
                onSuccess = { "3 sample ScarFall 2.0 tournaments synced!" },
                onFailure = { it.localizedMessage ?: "Failed to seed sample matches" }
            )
        }
    }
}
