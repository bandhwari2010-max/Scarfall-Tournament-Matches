package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.MatchStatus
import com.example.data.model.TournamentMatch
import com.example.data.model.UiState
import com.example.data.repository.TournamentRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MatchesViewModel(
    private val repository: TournamentRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _selectedFilter = MutableStateFlow(MatchStatus.UPCOMING)
    val selectedFilter: StateFlow<MatchStatus> = _selectedFilter.asStateFlow()

    val isAdmin: StateFlow<Boolean> = repository.observeIsAdmin(currentUserId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = repository.isBootstrappedAdmin()
        )

    val matchesState: StateFlow<UiState<List<TournamentMatch>>> = repository.observeMatches()
        .map<List<TournamentMatch>, UiState<List<TournamentMatch>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w("MatchesVM", "Error observing matches", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load tournaments"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    init {
        viewModelScope.launch {
            if (repository.isBootstrappedAdmin()) {
                repository.seedSampleTournaments(force = false)
            }
        }
    }

    fun selectFilter(status: MatchStatus) {
        _selectedFilter.value = status
    }

    fun seedSampleMatches() {
        viewModelScope.launch {
            repository.seedSampleTournaments(force = true)
        }
    }
}
