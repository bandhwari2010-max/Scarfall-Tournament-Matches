package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.LeaderboardEntry
import com.example.data.model.MatchStatus
import com.example.data.model.TournamentMatch
import com.example.data.model.UiState
import com.example.data.repository.TournamentRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class LeaderboardUiModel(
    val availableMatches: List<TournamentMatch>,
    val selectedMatch: TournamentMatch?,
    val entries: List<LeaderboardEntry>
)

class LeaderboardViewModel(
    private val repository: TournamentRepository
) : ViewModel() {

    private val _selectedMatchId = MutableStateFlow<String?>(null)

    private val eligibleMatchesFlow = repository.observeMatches()
        .map { matches ->
            matches.filter {
                it.parsedStatus == MatchStatus.COMPLETED || it.parsedStatus == MatchStatus.LIVE
            }.sortedByDescending { it.parsedStatus == MatchStatus.COMPLETED }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val resultsForSelectionFlow = combine(
        eligibleMatchesFlow,
        _selectedMatchId
    ) { matches, selectedId ->
        val resolved = matches.firstOrNull { it.id == selectedId } ?: matches.firstOrNull()
        matches to resolved
    }.flatMapLatest { (matches, resolved) ->
        if (resolved == null) {
            flowOf(LeaderboardUiModel(matches, null, emptyList()))
        } else {
            repository.observeResults(resolved.id).map { entries ->
                LeaderboardUiModel(matches, resolved, entries)
            }
        }
    }

    val uiState: StateFlow<UiState<LeaderboardUiModel>> = resultsForSelectionFlow
        .map<LeaderboardUiModel, UiState<LeaderboardUiModel>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w("LeaderboardVM", "Error observing leaderboard", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load leaderboard"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    fun selectMatch(matchId: String) {
        _selectedMatchId.value = matchId
    }
}
