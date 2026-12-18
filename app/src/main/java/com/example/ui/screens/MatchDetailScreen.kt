package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.MatchFormat
import com.example.data.model.MatchStatus
import com.example.data.model.RegistrationStatus
import com.example.data.model.RoomCredentials
import com.example.data.model.TeamRegistration
import com.example.data.model.TournamentMatch
import com.example.data.model.UiState
import com.example.ui.components.SlotProgressBar
import com.example.ui.components.StatusPill
import com.example.ui.components.TacticalBadge
import com.example.ui.components.TacticalErrorView
import com.example.ui.components.TacticalLoadingView
import com.example.ui.components.formatCountdown
import com.example.ui.components.formatMatchDateTime
import com.example.ui.components.mapDrawableRes
import com.example.ui.viewmodel.MatchDetailViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun MatchDetailScreen(
    viewModel: MatchDetailViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()
    val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(feedback) {
        feedback?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearFeedback()
        }
    }

    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.navigationBars,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            when (val state = uiState) {
                UiState.Loading -> TacticalLoadingView()
                is UiState.Error -> Column(Modifier.widthIn(max = 720.dp)) {
                    IconButton(onClick = onBack, modifier = Modifier.padding(8.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                    TacticalErrorView(message = state.message)
                }
                is UiState.Success -> {
                    val model = state.data
                    val match = model.match
                    val context = LocalContext.current
                    val clipboard = LocalClipboardManager.current

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp),
                        contentPadding = PaddingValues(bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // 1. Hero Header with Back Button, Map Art, and Countdown Timer
                        item {
                            MatchHeroHeader(
                                match = match,
                                nowMillis = nowMillis,
                                onBack = onBack
                            )
                        }

                        // 2. Optional Watch Live YouTube Banner
                        if (match.youtubeUrl.isNotBlank()) {
                            item {
                                WatchLiveBanner(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(match.youtubeUrl))
                                            )
                                        }.onFailure {
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Unable to open livestream URL.")
                                            }
                                        }
                                    },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }

                        // 3. Pinned Rules & Anti-Cheat Box
                        item {
                            RulesAndAntiCheatCard(
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }

                        // 4. Hidden Room ID & Password Vault
                        item {
                            RoomCredentialsBox(
                                canViewRoom = model.canViewRoom,
                                roomLive = match.roomLive,
                                userRegistration = model.userRegistration,
                                credentials = model.roomCredentials,
                                onCopy = { label, value ->
                                    clipboard.setText(AnnotatedString(value))
                                    scope.launch {
                                        snackbarHostState.showSnackbar("$label copied to clipboard")
                                    }
                                },
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }

                        // 5. Registration Form (if match is upcoming/live)
                        if (match.parsedStatus != MatchStatus.COMPLETED) {
                            item {
                                RegistrationFormCard(
                                    match = match,
                                    existingRegistration = model.userRegistration,
                                    isSubmitting = isSubmitting,
                                    onSubmit = { ign, uid, team, mates, agreed ->
                                        viewModel.submitRegistration(ign, uid, team, mates, agreed)
                                    },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }

                        // 6. Live Slot List Header
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            ) {
                                Text(
                                    text = "REGISTERED SLOTS (${model.registrations.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                SlotProgressBar(
                                    confirmed = match.confirmedCount,
                                    max = match.maxSlots,
                                    format = match.parsedFormat
                                )
                            }
                        }

                        if (model.registrations.isEmpty()) {
                            item {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                ) {
                                    Text(
                                        text = "No teams registered yet. Be the first squad to lock a slot!",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(16.dp)
                                    )
                                }
                            }
                        } else {
                            itemsIndexed(model.registrations, key = { _, r -> r.id }) { index, reg ->
                                SlotRowCard(
                                    slotNumber = index + 1,
                                    registration = reg,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchHeroHeader(
    match: TournamentMatch,
    nowMillis: Long,
    onBack: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(224.dp)
    ) {
        Image(
            painter = painterResource(id = mapDrawableRes(match.parsedMapKey)),
            contentDescription = match.modeMap,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
                            MaterialTheme.colorScheme.background.copy(alpha = 0.96f)
                        )
                    )
                )
        )

        IconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(8.dp)
                .testTag("detail_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = MaterialTheme.colorScheme.onBackground
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(status = match.parsedStatus)
                TacticalBadge(
                    text = match.modeMap,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.secondary
                )
                TacticalBadge(
                    text = match.parsedFormat.wireValue,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            }

            Text(
                text = match.title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatMatchDateTime(match.scheduledAtMillis),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Timer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = formatCountdown(match.scheduledAtMillis, nowMillis),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WatchLiveBanner(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("watch_live_button")
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = stringResource(R.string.watch_live),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = "Official ScarFall 2.0 stream link",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f)
                    )
                }
            }
            Text(
                text = "OPEN",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun RulesAndAntiCheatCard(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.rules_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = stringResource(R.string.rules_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RoomCredentialsBox(
    canViewRoom: Boolean,
    roomLive: Boolean,
    userRegistration: TeamRegistration?,
    credentials: RoomCredentials?,
    onCopy: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val unlocked = canViewRoom && credentials != null && credentials.roomId.isNotBlank()
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("room_credentials_box"),
        shape = MaterialTheme.shapes.medium,
        color = if (unlocked) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            1.dp,
            if (unlocked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (unlocked) Icons.Filled.LockOpen else Icons.Filled.Lock,
                        contentDescription = null,
                        tint = if (unlocked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.room_locked_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (unlocked) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (unlocked && credentials != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CredentialChip(
                        label = "ROOM ID",
                        value = credentials.roomId,
                        onCopy = { onCopy("Room ID", credentials.roomId) },
                        modifier = Modifier.weight(1f)
                    )
                    CredentialChip(
                        label = "PASSWORD",
                        value = credentials.roomPassword.ifBlank { "NONE" },
                        onCopy = { onCopy("Room Password", credentials.roomPassword) },
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                val hint = when {
                    userRegistration == null -> stringResource(R.string.room_locked_message)
                    userRegistration.parsedStatus == RegistrationStatus.PENDING ->
                        "Your registration is Pending Admin approval. Unlocks once confirmed & Room Live is ON."
                    !roomLive -> stringResource(R.string.room_locked_message)
                    else -> "Waiting for organizer to publish Room ID & Password..."
                }
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CredentialChip(
    label: String,
    value: String,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            IconButton(onClick = onCopy) {
                Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = "Copy $label",
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun RegistrationFormCard(
    match: TournamentMatch,
    existingRegistration: TeamRegistration?,
    isSubmitting: Boolean,
    onSubmit: (String, String, String, List<String>, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val format = match.parsedFormat
    val teammateCount = when (format) {
        MatchFormat.SOLO -> 0
        MatchFormat.DUO -> 1
        MatchFormat.SQUAD -> 3
    }

    var captainIgn by remember(existingRegistration?.id) {
        mutableStateOf(existingRegistration?.captainIgn ?: "")
    }
    var scarfallUid by remember(existingRegistration?.id) {
        mutableStateOf(existingRegistration?.scarfallUid ?: "")
    }
    var teamName by remember(existingRegistration?.id) {
        mutableStateOf(existingRegistration?.teamName ?: "")
    }
    val teammates = remember(existingRegistration?.id, teammateCount) {
        mutableStateListOf<String>().apply {
            repeat(teammateCount) { idx ->
                add(existingRegistration?.teammates?.getOrNull(idx) ?: "")
            }
        }
    }
    var agreed by remember(existingRegistration?.id) {
        mutableStateOf(existingRegistration?.agreedToRules ?: false)
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    val isConfirmed = existingRegistration?.parsedStatus == RegistrationStatus.CONFIRMED
    val isFull = match.confirmedCount >= match.maxSlots && existingRegistration == null

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TEAM REGISTRATION",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (existingRegistration != null) {
                    val status = existingRegistration.parsedStatus
                    TacticalBadge(
                        text = status.label,
                        containerColor = if (status == RegistrationStatus.CONFIRMED) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        contentColor = if (status == RegistrationStatus.CONFIRMED) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        icon = if (status == RegistrationStatus.CONFIRMED) {
                            Icons.Filled.CheckCircle
                        } else {
                            Icons.Filled.HourglassTop
                        }
                    )
                }
            }

            if (isConfirmed) {
                Text(
                    text = "Your slot is confirmed by the organizer! Keep an eye on the Room Vault before match start.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.tertiary
                )
            } else {
                OutlinedTextField(
                    value = captainIgn,
                    onValueChange = { captainIgn = it; validationError = null },
                    label = { Text("Captain IGN") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reg_captain_ign_input")
                )

                OutlinedTextField(
                    value = scarfallUid,
                    onValueChange = { scarfallUid = it; validationError = null },
                    label = { Text("ScarFall UID") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reg_scarfall_uid_input")
                )

                if (format != MatchFormat.SOLO) {
                    OutlinedTextField(
                        value = teamName,
                        onValueChange = { teamName = it; validationError = null },
                        label = { Text("Team Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reg_team_name_input")
                    )

                    teammates.forEachIndexed { idx, value ->
                        OutlinedTextField(
                            value = value,
                            onValueChange = {
                                teammates[idx] = it
                                validationError = null
                            },
                            label = { Text("Teammate ${idx + 2} IGN") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reg_teammate_${idx}_input")
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { agreed = !agreed; validationError = null },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = agreed,
                        onCheckedChange = { agreed = it; validationError = null },
                        colors = CheckboxDefaults.colors(
                            checkedColor = MaterialTheme.colorScheme.primary,
                            checkmarkColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("reg_agree_rules_checkbox")
                    )
                    Text(
                        text = stringResource(R.string.agree_rules),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Button(
                    onClick = {
                        when {
                            captainIgn.trim().length < 2 -> validationError = "Enter a valid Captain IGN (min 2 chars)."
                            scarfallUid.trim().length < 4 -> validationError = "Enter a valid ScarFall UID (min 4 chars)."
                            format != MatchFormat.SOLO && teamName.trim().length < 2 ->
                                validationError = "Enter your Team Name."
                            format != MatchFormat.SOLO && teammates.any { it.trim().length < 2 } ->
                                validationError = "Enter all teammate IGNs for ${format.wireValue}."
                            !agreed -> validationError = "You must agree to the tournament rules."
                            else -> onSubmit(captainIgn, scarfallUid, teamName, teammates.toList(), agreed)
                        }
                    },
                    enabled = !isSubmitting && !isFull,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("reg_submit_button"),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            text = when {
                                isFull -> "LOBBY FULL"
                                existingRegistration != null -> "UPDATE PENDING REGISTRATION"
                                else -> "SUBMIT REGISTRATION"
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SlotRowCard(
    slotNumber: Int,
    registration: TeamRegistration,
    modifier: Modifier = Modifier
) {
    val isConfirmed = registration.parsedStatus == RegistrationStatus.CONFIRMED
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = "#${slotNumber.toString().padStart(2, '0')}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = registration.displayTeamName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val rosterText = buildString {
                        append("C: ${registration.captainIgn} (${registration.scarfallUid})")
                        if (registration.teammates.isNotEmpty()) {
                            append(" • ${registration.teammates.joinToString(", ")}")
                        }
                    }
                    Text(
                        text = rosterText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))
            TacticalBadge(
                text = registration.parsedStatus.label,
                containerColor = if (isConfirmed) {
                    MaterialTheme.colorScheme.tertiaryContainer
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                contentColor = if (isConfirmed) {
                    MaterialTheme.colorScheme.tertiary
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )
        }
    }
}
