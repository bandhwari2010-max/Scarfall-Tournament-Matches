package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.RegistrationStatus
import com.example.data.model.RoomCredentials
import com.example.data.model.TeamRegistration
import com.example.data.model.TournamentMatch
import com.example.data.model.UiState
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

data class MatchDetailUiModel(
    val match: TournamentMatch,
    val registrations: List<TeamRegistration>,
    val userRegistration: TeamRegistration?,
    val roomCredentials: RoomCredentials?,
    val canViewRoom: Boolean
)

class MatchDetailViewModel(
    private val repository: TournamentRepository,
    private val matchId: String,
    private val currentUserId: String
) : ViewModel() {

    private val isAdminFlow = repository.observeIsAdmin(currentUserId)

    private val matchFlow = repository.observeMatch(matchId)
    private val registrationsFlow = repository.observeRegistrations(matchId)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val roomCredentialsFlow = combine(
        matchFlow,
        registrationsFlow,
        isAdminFlow
    ) { match, regs, isAdmin ->
        val myReg = regs.firstOrNull { it.userId == currentUserId || it.id == currentUserId }
        val isConfirmed = myReg?.parsedStatus == RegistrationStatus.CONFIRMED
        val canReadRoom = match != null && (isAdmin || (match.roomLive && isConfirmed))
        canReadRoom
    }.flatMapLatest { canRead ->
        if (canRead) {
            repository.observeRoomCredentials(matchId)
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
    }

    val uiState: StateFlow<UiState<MatchDetailUiModel>> = combine(
        matchFlow,
        registrationsFlow,
        roomCredentialsFlow,
        isAdminFlow
    ) { match, regs, room, isAdmin ->
        if (match == null) {
            UiState.Error("Match not found or removed.")
        } else {
            val myReg = regs.firstOrNull { it.userId == currentUserId || it.id == currentUserId }
            val isConfirmed = myReg?.parsedStatus == RegistrationStatus.CONFIRMED
            val canView = isAdmin || (match.roomLive && isConfirmed)
            UiState.Success(
                MatchDetailUiModel(
                    match = match,
                    registrations = regs,
                    userRegistration = myReg,
                    roomCredentials = room,
                    canViewRoom = canView
                )
            )
        }
    }.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w("MatchDetailVM", "Error observing match detail", rootError)
        emit(UiState.Error(rootError.message ?: "Unable to load match details"))
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading
    )

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    fun submitRegistration(
        captainIgn: String,
        scarfallUid: String,
        teamName: String,
        teammates: List<String>,
        agreedToRules: Boolean
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.submitRegistration(
                matchId = matchId,
                captainIgn = captainIgn,
                scarfallUid = scarfallUid,
                teamName = teamName,
                teammates = teammates,
                agreedToRules = agreedToRules
            )
            _isSubmitting.value = false
            _feedbackMessage.value = result.fold(
                onSuccess = { "Registration submitted! Status: Pending Admin Approval." },
                onFailure = { it.localizedMessage ?: "Failed to register" }
            )
        }
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }
}
