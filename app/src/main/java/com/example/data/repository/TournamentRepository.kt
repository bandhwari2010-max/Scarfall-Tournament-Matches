package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.LeaderboardEntry
import com.example.data.model.MapKey
import com.example.data.model.MatchFormat
import com.example.data.model.MatchStatus
import com.example.data.model.RegistrationStatus
import com.example.data.model.RoomCredentials
import com.example.data.model.TeamRegistration
import com.example.data.model.TournamentMatch
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private const val BOOTSTRAPPED_ADMIN_EMAIL = "bandhwari2010@gmail.com"
private const val MATCHES_COLLECTION = "matches"
private const val REGISTRATIONS_SUBCOLLECTION = "registrations"
private const val RESULTS_SUBCOLLECTION = "results"
private const val PRIVATE_SUBCOLLECTION = "private"
private const val ROOM_DOC_ID = "room"
private const val ADMINS_COLLECTION = "admins"

data class QuickResultDraft(
    val registrationId: String,
    val teamName: String,
    val placementPoints: Long,
    val kills: Long
)

class TournamentRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    fun isBootstrappedAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        return user.isEmailVerified && user.email == BOOTSTRAPPED_ADMIN_EMAIL
    }

    fun observeIsAdmin(uid: String): Flow<Boolean> {
        if (uid.isBlank()) return flowOf(false)
        if (isBootstrappedAdmin()) return flowOf(true)
        val path = "$ADMINS_COLLECTION/$uid"
        return db.collection(ADMINS_COLLECTION).document(uid)
            .snapshots()
            .map { snapshot -> snapshot.exists() }
            .catch { error ->
                val firestoreError = unwrapFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                }
                emit(false)
            }
    }

    fun observeMatches(): Flow<List<TournamentMatch>> = flow {
        val uid = requireUserId()
        val path = MATCHES_COLLECTION
        emitAll(
            db.collection(MATCHES_COLLECTION)
                .whereIn("status", listOf("upcoming", "live", "completed"))
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TournamentMatch::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.scheduledAtMillis }
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeMatch(matchId: String): Flow<TournamentMatch?> = flow {
        val uid = requireUserId()
        val path = "$MATCHES_COLLECTION/$matchId"
        emitAll(
            db.collection(MATCHES_COLLECTION).document(matchId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        TournamentMatch::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.GET, path)
                    throw error
                }
        )
    }

    fun observeRegistrations(matchId: String): Flow<List<TeamRegistration>> = flow {
        val uid = requireUserId()
        val path = "$MATCHES_COLLECTION/$matchId/$REGISTRATIONS_SUBCOLLECTION"
        emitAll(
            db.collection(MATCHES_COLLECTION)
                .document(matchId)
                .collection(REGISTRATIONS_SUBCOLLECTION)
                .whereIn("status", listOf("pending", "confirmed"))
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TeamRegistration::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<TeamRegistration> { it.status != RegistrationStatus.CONFIRMED.wireValue }
                            .thenBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeRoomCredentials(matchId: String): Flow<RoomCredentials?> = flow {
        val uid = requireUserId()
        val path = "$MATCHES_COLLECTION/$matchId/$PRIVATE_SUBCOLLECTION/$ROOM_DOC_ID"
        emitAll(
            db.collection(MATCHES_COLLECTION)
                .document(matchId)
                .collection(PRIVATE_SUBCOLLECTION)
                .document(ROOM_DOC_ID)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        RoomCredentials::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.GET, path)
                    throw error
                }
        )
    }

    fun observeResults(matchId: String): Flow<List<LeaderboardEntry>> = flow {
        val uid = requireUserId()
        val path = "$MATCHES_COLLECTION/$matchId/$RESULTS_SUBCOLLECTION"
        emitAll(
            db.collection(MATCHES_COLLECTION)
                .document(matchId)
                .collection(RESULTS_SUBCOLLECTION)
                .whereGreaterThanOrEqualTo("totalPoints", 0)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        LeaderboardEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<LeaderboardEntry> { it.totalPoints }
                            .thenByDescending { it.kills }
                            .thenBy { it.teamName }
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun submitRegistration(
        matchId: String,
        captainIgn: String,
        scarfallUid: String,
        teamName: String,
        teammates: List<String>,
        agreedToRules: Boolean
    ): Result<Unit> {
        var docPath = "$MATCHES_COLLECTION/$matchId/$REGISTRATIONS_SUBCOLLECTION"
        return try {
            val uid = requireUserId()
            val cleanIgn = captainIgn.trim()
            val cleanSfUid = scarfallUid.trim()
            val cleanTeam = teamName.trim()
            val cleanTeammates = teammates.map { it.trim() }.filter { it.isNotEmpty() }.take(3)

            require(matchId.isNotBlank()) { "Invalid match ID" }
            require(cleanIgn.length in 2..32) { "Captain IGN must be 2–32 characters." }
            require(cleanSfUid.length in 4..24) { "ScarFall UID must be 4–24 characters." }
            require(cleanTeam.length <= 40) { "Team Name must be 40 characters or fewer." }
            require(agreedToRules) { "You must agree to the tournament rules." }

            val regRef = db.collection(MATCHES_COLLECTION)
                .document(matchId)
                .collection(REGISTRATIONS_SUBCOLLECTION)
                .document(uid)
            docPath = regRef.path

            val existing = regRef.get().await()
            if (existing.exists()) {
                val currentStatus = existing.getString("status") ?: RegistrationStatus.PENDING.wireValue
                if (currentStatus == RegistrationStatus.CONFIRMED.wireValue) {
                    return Result.failure(IllegalStateException("Your slot is already confirmed for this match."))
                }
                regRef.update(
                    mapOf(
                        "captainIgn" to cleanIgn,
                        "scarfallUid" to cleanSfUid,
                        "teamName" to cleanTeam,
                        "teammates" to cleanTeammates,
                        "agreedToRules" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                regRef.set(
                    mapOf(
                        "userId" to uid,
                        "captainIgn" to cleanIgn,
                        "scarfallUid" to cleanSfUid,
                        "teamName" to cleanTeam,
                        "teammates" to cleanTeammates,
                        "agreedToRules" to true,
                        "status" to RegistrationStatus.PENDING.wireValue,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertMatch(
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
        roomPassword: String
    ): Result<String> {
        var docPath = MATCHES_COLLECTION
        return try {
            requireUserId()
            val cleanTitle = title.trim()
            val cleanModeMap = modeMap.trim()
            val cleanPrize = prizeBadge.trim()
            val cleanYt = youtubeUrl.trim()
            val cleanRoomId = roomId.trim()
            val cleanRoomPwd = roomPassword.trim()

            require(cleanTitle.length in 3..100) { "Match title must be 3–100 characters." }
            require(cleanModeMap.length in 3..80) { "Mode & Map must be 3–80 characters." }
            require(maxSlots in 2L..100L) { "Max slots must be between 2 and 100." }
            require(cleanPrize.length in 1..50) { "Prize/Entry badge must be 1–50 characters." }
            require(cleanYt.length <= 300) { "YouTube URL is too long." }
            require(killPointValue in 0L..20L) { "Kill point value must be 0–20." }
            require(cleanRoomId.length <= 64 && cleanRoomPwd.length <= 64) { "Room credentials are too long." }

            val matchRef = if (existingMatchId.isNullOrBlank()) {
                db.collection(MATCHES_COLLECTION).document()
            } else {
                db.collection(MATCHES_COLLECTION).document(existingMatchId)
            }
            docPath = matchRef.path
            val roomRef = matchRef.collection(PRIVATE_SUBCOLLECTION).document(ROOM_DOC_ID)

            val batch = db.batch()
            if (existingMatchId.isNullOrBlank()) {
                batch.set(
                    matchRef,
                    mapOf(
                        "title" to cleanTitle,
                        "modeMap" to cleanModeMap,
                        "mapKey" to mapKey.wireValue,
                        "format" to format.wireValue,
                        "status" to status.wireValue,
                        "scheduledAtMillis" to scheduledAtMillis,
                        "maxSlots" to maxSlots,
                        "confirmedCount" to 0L,
                        "prizeBadge" to cleanPrize,
                        "youtubeUrl" to cleanYt,
                        "killPointValue" to killPointValue,
                        "roomLive" to roomLive,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    matchRef,
                    mapOf(
                        "title" to cleanTitle,
                        "modeMap" to cleanModeMap,
                        "mapKey" to mapKey.wireValue,
                        "format" to format.wireValue,
                        "status" to status.wireValue,
                        "scheduledAtMillis" to scheduledAtMillis,
                        "maxSlots" to maxSlots,
                        "prizeBadge" to cleanPrize,
                        "youtubeUrl" to cleanYt,
                        "killPointValue" to killPointValue,
                        "roomLive" to roomLive,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.set(
                roomRef,
                mapOf(
                    "roomId" to cleanRoomId,
                    "roomPassword" to cleanRoomPwd,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(matchRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleRoomLive(matchId: String, roomLive: Boolean): Result<Unit> {
        val docPath = "$MATCHES_COLLECTION/$matchId"
        return try {
            requireUserId()
            db.collection(MATCHES_COLLECTION).document(matchId)
                .update(
                    mapOf(
                        "roomLive" to roomLive,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun approveRegistration(matchId: String, registrationId: String): Result<Unit> {
        val docPath = "$MATCHES_COLLECTION/$matchId/$REGISTRATIONS_SUBCOLLECTION/$registrationId"
        return try {
            requireUserId()
            val matchRef = db.collection(MATCHES_COLLECTION).document(matchId)
            val regRef = matchRef.collection(REGISTRATIONS_SUBCOLLECTION).document(registrationId)

            db.runTransaction { tx ->
                val matchSnap = tx.get(matchRef)
                val regSnap = tx.get(regRef)
                if (!matchSnap.exists() || !regSnap.exists()) {
                    throw IllegalStateException("Match or registration not found.")
                }
                val currentStatus = regSnap.getString("status") ?: RegistrationStatus.PENDING.wireValue
                if (currentStatus == RegistrationStatus.CONFIRMED.wireValue) {
                    return@runTransaction null
                }
                val confirmed = matchSnap.getLong("confirmedCount") ?: 0L
                val maxSlots = matchSnap.getLong("maxSlots") ?: 25L
                if (confirmed >= maxSlots) {
                    throw IllegalStateException("All slots are already filled ($confirmed/$maxSlots).")
                }
                tx.update(
                    regRef,
                    mapOf(
                        "status" to RegistrationStatus.CONFIRMED.wireValue,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    matchRef,
                    mapOf(
                        "confirmedCount" to confirmed + 1L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                null
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeRegistration(matchId: String, registrationId: String): Result<Unit> {
        val docPath = "$MATCHES_COLLECTION/$matchId/$REGISTRATIONS_SUBCOLLECTION/$registrationId"
        return try {
            requireUserId()
            val matchRef = db.collection(MATCHES_COLLECTION).document(matchId)
            val regRef = matchRef.collection(REGISTRATIONS_SUBCOLLECTION).document(registrationId)

            db.runTransaction { tx ->
                val matchSnap = tx.get(matchRef)
                val regSnap = tx.get(regRef)
                if (!regSnap.exists()) return@runTransaction null

                val currentStatus = regSnap.getString("status") ?: RegistrationStatus.PENDING.wireValue
                if (matchSnap.exists() && currentStatus == RegistrationStatus.CONFIRMED.wireValue) {
                    val confirmed = matchSnap.getLong("confirmedCount") ?: 0L
                    if (confirmed > 0L) {
                        tx.update(
                            matchRef,
                            mapOf(
                                "confirmedCount" to confirmed - 1L,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                tx.delete(regRef)
                null
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun publishResults(
        matchId: String,
        killPointValue: Long,
        entries: List<QuickResultDraft>
    ): Result<Unit> {
        val path = "$MATCHES_COLLECTION/$matchId/$RESULTS_SUBCOLLECTION"
        return try {
            requireUserId()
            val matchRef = db.collection(MATCHES_COLLECTION).document(matchId)
            val batch = db.batch()
            entries.forEach { entry ->
                val safePlace = entry.placementPoints.coerceIn(0L, 1000L)
                val safeKills = entry.kills.coerceIn(0L, 200L)
                val killPts = (safeKills * killPointValue).coerceIn(0L, 4000L)
                val totalPts = (safePlace + killPts).coerceIn(0L, 5000L)
                val docRef = matchRef.collection(RESULTS_SUBCOLLECTION).document(entry.registrationId)
                batch.set(
                    docRef,
                    mapOf(
                        "registrationId" to entry.registrationId,
                        "teamName" to entry.teamName.take(40).ifBlank { "Squad" },
                        "placementPoints" to safePlace,
                        "kills" to safeKills,
                        "killPoints" to killPts,
                        "totalPoints" to totalPts,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun seedSampleTournaments(force: Boolean = false): Result<Boolean> {
        return try {
            requireUserId()
            if (!force) {
                val existing = db.collection(MATCHES_COLLECTION)
                    .whereIn("status", listOf("upcoming", "live", "completed"))
                    .limit(1)
                    .get()
                    .await()
                if (!existing.isEmpty) {
                    return Result.success(false)
                }
            }

            val now = System.currentTimeMillis()
            val batch = db.batch()

            // 1. UPCOMING MATCH: Andaman Classic BR Squads
            val upcomingId = "sf2_andaman_rising_s4"
            val upcomingRef = db.collection(MATCHES_COLLECTION).document(upcomingId)
            val upcomingTeams = listOf(
                Triple("sample_u1", "Garuda Esports", listOf("ViperSF2", "GhostIN", "BlazeOP", "NovaX")),
                Triple("sample_u2", "Andaman Wolves", listOf("Kratos99", "ZoroIN", "RazeOP", "Shadow7")),
                Triple("sample_u3", "Zero Ping", listOf("AceM4", "SnipeGod", "Kobra", "VoltSF")),
                Triple("sample_u4", "Phantom Unit", listOf("PhantomX", "Specter", "Drift", "Orion")),
                Triple("sample_u5", "Iron Vanguard", listOf("Titan01", "RogueSF", "Havoc", "Zenith"))
            )
            batch.set(
                upcomingRef,
                mapOf(
                    "title" to "Andaman Rising Cup S4",
                    "modeMap" to "Classic BR • Andaman • 40 Players",
                    "mapKey" to MapKey.ANDAMAN.wireValue,
                    "format" to MatchFormat.SQUAD.wireValue,
                    "status" to MatchStatus.UPCOMING.wireValue,
                    "scheduledAtMillis" to now + 45 * 60_000L,
                    "maxSlots" to 10L,
                    "confirmedCount" to upcomingTeams.size.toLong(),
                    "prizeBadge" to "₹2,500 Prize • Free Entry",
                    "youtubeUrl" to "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                    "killPointValue" to 1L,
                    "roomLive" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                upcomingRef.collection(PRIVATE_SUBCOLLECTION).document(ROOM_DOC_ID),
                mapOf(
                    "roomId" to "749201",
                    "roomPassword" to "ANDAMAN4",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            upcomingTeams.forEachIndexed { idx, (id, teamName, roster) ->
                batch.set(
                    upcomingRef.collection(REGISTRATIONS_SUBCOLLECTION).document(id),
                    mapOf(
                        "userId" to id,
                        "captainIgn" to roster.first(),
                        "scarfallUid" to "SF204${110 + idx}",
                        "teamName" to teamName,
                        "teammates" to roster.drop(1),
                        "agreedToRules" to true,
                        "status" to RegistrationStatus.CONFIRMED.wireValue,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            // Add one pending squad awaiting Admin approval
            batch.set(
                upcomingRef.collection(REGISTRATIONS_SUBCOLLECTION).document("sample_u_pending"),
                mapOf(
                    "userId" to "sample_u_pending",
                    "captainIgn" to "DakshYT",
                    "scarfallUid" to "SF209874",
                    "teamName" to "Amber Strikers",
                    "teammates" to listOf("Maverick", "KiraSF", "Pulse"),
                    "agreedToRules" to true,
                    "status" to RegistrationStatus.PENDING.wireValue,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // 2. LIVE MATCH: Mumbai Hardcore Duo
            val liveId = "sf2_mumbai_hardcore_duo"
            val liveRef = db.collection(MATCHES_COLLECTION).document(liveId)
            val liveDuos = listOf(
                Triple("sample_l1", "Marine Drive Duo", listOf("BombayKing", "AresSF")),
                Triple("sample_l2", "Dadar Snipers", listOf("SniperRaj", "NyxOP")),
                Triple("sample_l3", "Bandra Breakers", listOf("Echo99", "KiteSF")),
                Triple("sample_l4", "Colaba Clutch", listOf("ClutchGod", "VexIN"))
            )
            batch.set(
                liveRef,
                mapOf(
                    "title" to "Mumbai Hardcore Pro Duo",
                    "modeMap" to "Hardcore • Mumbai • 100 Players",
                    "mapKey" to MapKey.MUMBAI.wireValue,
                    "format" to MatchFormat.DUO.wireValue,
                    "status" to MatchStatus.LIVE.wireValue,
                    "scheduledAtMillis" to now - 10 * 60_000L,
                    "maxSlots" to 20L,
                    "confirmedCount" to liveDuos.size.toLong(),
                    "prizeBadge" to "₹5,000 Prize • ₹50 Entry",
                    "youtubeUrl" to "https://www.youtube.com/live/jfKfPfyJRdk",
                    "killPointValue" to 2L,
                    "roomLive" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                liveRef.collection(PRIVATE_SUBCOLLECTION).document(ROOM_DOC_ID),
                mapOf(
                    "roomId" to "884210",
                    "roomPassword" to "MUMBAI20",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            liveDuos.forEachIndexed { idx, (id, teamName, roster) ->
                batch.set(
                    liveRef.collection(REGISTRATIONS_SUBCOLLECTION).document(id),
                    mapOf(
                        "userId" to id,
                        "captainIgn" to roster.first(),
                        "scarfallUid" to "SF288${300 + idx}",
                        "teamName" to teamName,
                        "teammates" to roster.drop(1),
                        "agreedToRules" to true,
                        "status" to RegistrationStatus.CONFIRMED.wireValue,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val liveScores = listOf(
                Triple("sample_l1", "Marine Drive Duo", 10L to 6L),
                Triple("sample_l2", "Dadar Snipers", 6L to 8L),
                Triple("sample_l3", "Bandra Breakers", 8L to 3L),
                Triple("sample_l4", "Colaba Clutch", 4L to 4L)
            )
            liveScores.forEach { (regId, teamName, placeAndKills) ->
                val place = placeAndKills.first
                val kills = placeAndKills.second
                val killPts = kills * 2L
                batch.set(
                    liveRef.collection(RESULTS_SUBCOLLECTION).document(regId),
                    mapOf(
                        "registrationId" to regId,
                        "teamName" to teamName,
                        "placementPoints" to place,
                        "kills" to kills,
                        "killPoints" to killPts,
                        "totalPoints" to (place + killPts),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // 3. COMPLETED MATCH: Snow Park 4v4 TDM Clash
            val completedId = "sf2_snowpark_tdm_clash"
            val completedRef = db.collection(MATCHES_COLLECTION).document(completedId)
            val completedSquads = listOf(
                Triple("sample_c1", "Frostbite 4", listOf("Glacier", "FrostOP", "IceVex", "Tundra")),
                Triple("sample_c2", "Apex Predators", listOf("ApexLead", "Raven", "Kodiak", "Bolt")),
                Triple("sample_c3", "Valkyrie Squad", listOf("Valkyrie", "SoraSF", "Lynx", "Zed")),
                Triple("sample_c4", "Nightwatch", listOf("Watchman", "Dusk", "Cinder", "Rex")),
                Triple("sample_c5", "Redline Esports", listOf("Redline1", "Turbo", "Nitro", "Spark"))
            )
            batch.set(
                completedRef,
                mapOf(
                    "title" to "Snow Park 4v4 Clash",
                    "modeMap" to "TDM • 4v4 Snow Park",
                    "mapKey" to MapKey.SNOWPARK.wireValue,
                    "format" to MatchFormat.SQUAD.wireValue,
                    "status" to MatchStatus.COMPLETED.wireValue,
                    "scheduledAtMillis" to now - 3 * 3600_000L,
                    "maxSlots" to 8L,
                    "confirmedCount" to completedSquads.size.toLong(),
                    "prizeBadge" to "₹1,500 Pool • Free",
                    "youtubeUrl" to "",
                    "killPointValue" to 1L,
                    "roomLive" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                completedRef.collection(PRIVATE_SUBCOLLECTION).document(ROOM_DOC_ID),
                mapOf(
                    "roomId" to "331905",
                    "roomPassword" to "SNOWTDM",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            completedSquads.forEachIndexed { idx, (id, teamName, roster) ->
                batch.set(
                    completedRef.collection(REGISTRATIONS_SUBCOLLECTION).document(id),
                    mapOf(
                        "userId" to id,
                        "captainIgn" to roster.first(),
                        "scarfallUid" to "SF255${700 + idx}",
                        "teamName" to teamName,
                        "teammates" to roster.drop(1),
                        "agreedToRules" to true,
                        "status" to RegistrationStatus.CONFIRMED.wireValue,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val completedScores = listOf(
                Triple("sample_c1", "Frostbite 4", 15L to 14L), // 29 total
                Triple("sample_c2", "Apex Predators", 12L to 12L), // 24 total (12 kills)
                Triple("sample_c3", "Valkyrie Squad", 14L to 10L), // 24 total (10 kills - tests tie-breaker!)
                Triple("sample_c4", "Nightwatch", 8L to 9L), // 17 total
                Triple("sample_c5", "Redline Esports", 5L to 7L) // 12 total
            )
            completedScores.forEach { (regId, teamName, placeAndKills) ->
                val place = placeAndKills.first
                val kills = placeAndKills.second
                batch.set(
                    completedRef.collection(RESULTS_SUBCOLLECTION).document(regId),
                    mapOf(
                        "registrationId" to regId,
                        "teamName" to teamName,
                        "placementPoints" to place,
                        "kills" to kills,
                        "killPoints" to kills,
                        "totalPoints" to (place + kills),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, MATCHES_COLLECTION)
            Result.failure(e)
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    private fun logStreamErrorIfActive(
        uid: String,
        error: Throwable,
        op: OperationType,
        path: String
    ) {
        val firestoreError = unwrapFirestoreError(error)
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
