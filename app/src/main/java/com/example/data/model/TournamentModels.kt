package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class MatchStatus(val wireValue: String, val label: String) {
    UPCOMING("upcoming", "Upcoming"),
    LIVE("live", "Live"),
    COMPLETED("completed", "Completed");

    companion object {
        fun fromWire(value: String): MatchStatus =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: UPCOMING
    }
}

enum class MatchFormat(val wireValue: String, val teamSize: Int) {
    SOLO("Solo", 1),
    DUO("Duo", 2),
    SQUAD("Squad", 4);

    companion object {
        fun fromWire(value: String): MatchFormat =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: SQUAD
    }
}

enum class MapKey(val wireValue: String, val displayName: String) {
    ANDAMAN("andaman", "Andaman"),
    MUMBAI("mumbai", "Mumbai"),
    SNOWPARK("snowpark", "Snow Park");

    companion object {
        fun fromWire(value: String): MapKey =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: ANDAMAN
    }
}

enum class RegistrationStatus(val wireValue: String, val label: String) {
    PENDING("pending", "Pending"),
    CONFIRMED("confirmed", "Confirmed");

    companion object {
        fun fromWire(value: String): RegistrationStatus =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class TournamentMatch(
    @DocumentId val id: String = "",
    val title: String = "",
    val modeMap: String = "",
    val mapKey: String = MapKey.ANDAMAN.wireValue,
    val format: String = MatchFormat.SQUAD.wireValue,
    val status: String = MatchStatus.UPCOMING.wireValue,
    val scheduledAtMillis: Long = 0L,
    val maxSlots: Long = 25L,
    val confirmedCount: Long = 0L,
    val prizeBadge: String = "",
    val youtubeUrl: String = "",
    val killPointValue: Long = 1L,
    val roomLive: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: MatchStatus get() = MatchStatus.fromWire(status)
    val parsedFormat: MatchFormat get() = MatchFormat.fromWire(format)
    val parsedMapKey: MapKey get() = MapKey.fromWire(mapKey)
}

@Keep
@IgnoreExtraProperties
data class RoomCredentials(
    val roomId: String = "",
    val roomPassword: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TeamRegistration(
    @DocumentId val id: String = "",
    val userId: String = "",
    val captainIgn: String = "",
    val scarfallUid: String = "",
    val teamName: String = "",
    val teammates: List<String> = emptyList(),
    val agreedToRules: Boolean = false,
    val status: String = RegistrationStatus.PENDING.wireValue,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: RegistrationStatus get() = RegistrationStatus.fromWire(status)
    val displayTeamName: String
        get() = teamName.ifBlank { captainIgn }
}

@Keep
@IgnoreExtraProperties
data class LeaderboardEntry(
    @DocumentId val id: String = "",
    val registrationId: String = "",
    val teamName: String = "",
    val placementPoints: Long = 0L,
    val kills: Long = 0L,
    val killPoints: Long = 0L,
    val totalPoints: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
