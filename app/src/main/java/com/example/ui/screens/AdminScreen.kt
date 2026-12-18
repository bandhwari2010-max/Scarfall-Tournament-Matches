package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.MapKey
import com.example.data.model.MatchFormat
import com.example.data.model.MatchStatus
import com.example.data.model.RegistrationStatus
import com.example.data.model.RoomCredentials
import com.example.data.model.TeamRegistration
import com.example.data.model.TournamentMatch
import com.example.data.model.UiState
import com.example.data.repository.QuickResultDraft
import com.example.ui.components.StatusPill
import com.example.ui.components.TacticalBadge
import com.example.ui.components.TacticalErrorView
import com.example.ui.components.TacticalLoadingView
import com.example.ui.components.formatMatchDateTime
import com.example.ui.viewmodel.AdminDashboardModel
import com.example.ui.viewmodel.AdminViewModel
import kotlinx.coroutines.launch

private enum class AdminSubTab(val label: String) {
    MATCHES("Matches"),
    SLOTS("Slots"),
    RESULTS("Results"),
    ANNOUNCE("Announce")
}

@Composable
fun AdminScreen(
    viewModel: AdminViewModel,
    userEmail: String,
    modifier: Modifier = Modifier
) {
    val isUnlocked by viewModel.isUnlocked.collectAsStateWithLifecycle()
    val pinError by viewModel.pinError.collectAsStateWithLifecycle()
    val dashboardState by viewModel.dashboardState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.statusBars,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (!isUnlocked) {
                AdminPinGate(
                    pinError = pinError,
                    onUnlock = { viewModel.verifyPin(it) },
                    modifier = Modifier.widthIn(max = 460.dp)
                )
            } else {
                when (val state = dashboardState) {
                    UiState.Loading -> TacticalLoadingView()
                    is UiState.Error -> TacticalErrorView(message = state.message)
                    is UiState.Success -> {
                        AdminConsoleContent(
                            model = state.data,
                            userEmail = userEmail,
                            isBusy = isBusy,
                            onLock = { viewModel.lockPanel() },
                            onSelectMatch = { viewModel.selectMatch(it) },
                            onToggleRoomLive = { matchId, live -> viewModel.toggleRoomLive(matchId, live) },
                            onSaveMatch = { existingId, title, modeMap, mapKey, format, status, sched, maxSlots, prize, yt, killPts, roomLive, rId, rPwd, onDone ->
                                viewModel.saveMatch(
                                    existingId, title, modeMap, mapKey, format, status, sched,
                                    maxSlots, prize, yt, killPts, roomLive, rId, rPwd, onDone
                                )
                            },
                            onApproveReg = { matchId, regId -> viewModel.approveRegistration(matchId, regId) },
                            onRemoveReg = { matchId, regId -> viewModel.removeRegistration(matchId, regId) },
                            onPublishResults = { matchId, killPts, drafts -> viewModel.publishResults(matchId, killPts, drafts) },
                            onSeedSample = { viewModel.seedSampleData() },
                            onShowToast = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminPinGate(
    pinError: String?,
    onUnlock: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var pinInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(14.dp)
                            .size(32.dp)
                    )
                }

                Text(
                    text = stringResource(R.string.admin_pin_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.admin_pin_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { if (it.length <= 6) pinInput = it.filter(Char::isDigit) },
                    label = { Text("4-Digit PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_pin_input")
                )

                if (pinError != null) {
                    Text(
                        text = pinError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Button(
                    onClick = { onUnlock(pinInput) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("admin_pin_unlock_button"),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(Icons.Filled.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("UNLOCK ADMIN PANEL", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun AdminConsoleContent(
    model: AdminDashboardModel,
    userEmail: String,
    isBusy: Boolean,
    onLock: () -> Unit,
    onSelectMatch: (String) -> Unit,
    onToggleRoomLive: (String, Boolean) -> Unit,
    onSaveMatch: (String?, String, String, MapKey, MatchFormat, MatchStatus, Long, Long, String, String, Long, Boolean, String, String, () -> Unit) -> Unit,
    onApproveReg: (String, String) -> Unit,
    onRemoveReg: (String, String) -> Unit,
    onPublishResults: (String, Long, List<QuickResultDraft>) -> Unit,
    onSeedSample: () -> Unit,
    onShowToast: (String) -> Unit
) {
    var activeTab by remember { mutableStateOf(AdminSubTab.MATCHES) }
    var editingMatch by remember { mutableStateOf<TournamentMatch?>(null) }
    var showMatchDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "ORGANIZER CONSOLE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Admin Deck",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(
                    onClick = onSeedSample,
                    enabled = !isBusy,
                    modifier = Modifier.testTag("admin_seed_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Seed Sample Matches",
                        tint = MaterialTheme.colorScheme.secondary
                    )
                }
                IconButton(
                    onClick = onLock,
                    modifier = Modifier.testTag("admin_lock_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "Lock Admin Panel",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (!model.isAdminAccount) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
            ) {
                Text(
                    text = "Signed in as $userEmail (Read-Only). Cloud writes require an authorized organizer Google account.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        // Sub-Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AdminSubTab.entries.forEach { tab ->
                val selected = activeTab == tab
                FilterChip(
                    selected = selected,
                    onClick = { activeTab = tab },
                    label = {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("admin_tab_${tab.name.lowercase()}"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
        }

        when (activeTab) {
            AdminSubTab.MATCHES -> {
                AdminMatchesSubTab(
                    matches = model.matches,
                    selectedMatch = model.selectedMatch,
                    onSelectMatch = onSelectMatch,
                    onCreateMatch = {
                        editingMatch = null
                        showMatchDialog = true
                    },
                    onEditMatch = { match ->
                        onSelectMatch(match.id)
                        editingMatch = match
                        showMatchDialog = true
                    },
                    onToggleRoomLive = onToggleRoomLive
                )
            }
            AdminSubTab.SLOTS -> {
                AdminSlotsSubTab(
                    matches = model.matches,
                    selectedMatch = model.selectedMatch,
                    registrations = model.registrations,
                    isBusy = isBusy,
                    onSelectMatch = onSelectMatch,
                    onApprove = onApproveReg,
                    onRemove = onRemoveReg
                )
            }
            AdminSubTab.RESULTS -> {
                AdminResultsSubTab(
                    matches = model.matches,
                    selectedMatch = model.selectedMatch,
                    registrations = model.registrations,
                    existingResults = model.results,
                    isBusy = isBusy,
                    onSelectMatch = onSelectMatch,
                    onPublish = onPublishResults
                )
            }
            AdminSubTab.ANNOUNCE -> {
                AdminAnnounceSubTab(
                    matches = model.matches,
                    selectedMatch = model.selectedMatch,
                    roomCredentials = model.roomCredentials,
                    onSelectMatch = onSelectMatch,
                    onCopied = { onShowToast("Announcement copied for WhatsApp / Discord!") }
                )
            }
        }
    }

    if (showMatchDialog) {
        val initialCreds = if (editingMatch?.id == model.selectedMatch?.id) model.roomCredentials else null
        MatchEditorDialog(
            existingMatch = editingMatch,
            existingRoom = initialCreds,
            isBusy = isBusy,
            onDismiss = { showMatchDialog = false },
            onSave = { title, modeMap, mapKey, format, status, sched, maxSlots, prize, yt, killPts, roomLive, rId, rPwd ->
                onSaveMatch(
                    editingMatch?.id, title, modeMap, mapKey, format, status, sched,
                    maxSlots, prize, yt, killPts, roomLive, rId, rPwd
                ) {
                    showMatchDialog = false
                }
            }
        )
    }
}

@Composable
private fun AdminMatchesSubTab(
    matches: List<TournamentMatch>,
    selectedMatch: TournamentMatch?,
    onSelectMatch: (String) -> Unit,
    onCreateMatch: () -> Unit,
    onEditMatch: (TournamentMatch) -> Unit,
    onToggleRoomLive: (String, Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Button(
                onClick = onCreateMatch,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("admin_create_match_button"),
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("CREATE NEW MATCH", style = MaterialTheme.typography.labelLarge)
            }
        }

        items(matches, key = { it.id }) { match ->
            val isSelected = match.id == selectedMatch?.id
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectMatch(match.id) },
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(
                    1.dp,
                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusPill(status = match.parsedStatus)
                                Text(
                                    text = "${match.confirmedCount}/${match.maxSlots} ${match.parsedFormat.wireValue}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = match.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = match.modeMap,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(
                            onClick = { onEditMatch(match) },
                            modifier = Modifier.testTag("admin_edit_match_${match.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "Edit Match",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    // Room Live Switch Row
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Room Live (Unlock Vault)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (match.roomLive) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (match.roomLive) "Confirmed teams can see Room ID & Password" else "Locked for all players",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = match.roomLive,
                                onCheckedChange = { onToggleRoomLive(match.id, it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onTertiary,
                                    checkedTrackColor = MaterialTheme.colorScheme.tertiary
                                ),
                                modifier = Modifier.testTag("admin_room_live_switch_${match.id}")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminSlotsSubTab(
    matches: List<TournamentMatch>,
    selectedMatch: TournamentMatch?,
    registrations: List<TeamRegistration>,
    isBusy: Boolean,
    onSelectMatch: (String) -> Unit,
    onApprove: (String, String) -> Unit,
    onRemove: (String, String) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (matches.isNotEmpty() && selectedMatch != null) {
            AdminMatchPicker(
                matches = matches,
                selectedMatch = selectedMatch,
                onSelect = onSelectMatch,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (selectedMatch == null) {
                item {
                    Text(
                        text = "Create or select a match first.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (registrations.isEmpty()) {
                item {
                    Text(
                        text = "No team registrations for ${selectedMatch.title} yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(registrations, key = { it.id }) { reg ->
                    val isConfirmed = reg.parsedStatus == RegistrationStatus.CONFIRMED
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = reg.displayTeamName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    TacticalBadge(
                                        text = reg.parsedStatus.label,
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
                                Text(
                                    text = "Captain: ${reg.captainIgn} • UID: ${reg.scarfallUid}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!isConfirmed) {
                                    IconButton(
                                        onClick = { onApprove(selectedMatch.id, reg.id) },
                                        enabled = !isBusy,
                                        modifier = Modifier.testTag("admin_approve_${reg.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = "Approve Team",
                                            tint = MaterialTheme.colorScheme.tertiary
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onRemove(selectedMatch.id, reg.id) },
                                    enabled = !isBusy,
                                    modifier = Modifier.testTag("admin_remove_${reg.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = "Remove Entry",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminResultsSubTab(
    matches: List<TournamentMatch>,
    selectedMatch: TournamentMatch?,
    registrations: List<TeamRegistration>,
    existingResults: List<com.example.data.model.LeaderboardEntry>,
    isBusy: Boolean,
    onSelectMatch: (String) -> Unit,
    onPublish: (String, Long, List<QuickResultDraft>) -> Unit
) {
    val confirmedTeams = remember(registrations) {
        registrations.filter { it.parsedStatus == RegistrationStatus.CONFIRMED }
    }
    val placementMap = remember(selectedMatch?.id, confirmedTeams, existingResults) {
        mutableStateMapOf<String, String>().apply {
            confirmedTeams.forEach { reg ->
                val prev = existingResults.firstOrNull { it.registrationId == reg.id }
                put(reg.id, (prev?.placementPoints ?: 0L).toString())
            }
        }
    }
    val killsMap = remember(selectedMatch?.id, confirmedTeams, existingResults) {
        mutableStateMapOf<String, String>().apply {
            confirmedTeams.forEach { reg ->
                val prev = existingResults.firstOrNull { it.registrationId == reg.id }
                put(reg.id, (prev?.kills ?: 0L).toString())
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (matches.isNotEmpty() && selectedMatch != null) {
            AdminMatchPicker(
                matches = matches,
                selectedMatch = selectedMatch,
                onSelect = onSelectMatch,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (selectedMatch == null) {
                item {
                    Text(
                        text = "Select a match to enter results.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (confirmedTeams.isEmpty()) {
                item {
                    Text(
                        text = "Approve at least one team in Slots before entering match results.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                item {
                    Text(
                        text = "Kill Value: ${selectedMatch.killPointValue} pt/kill • Total = Placement + (Kills × ${selectedMatch.killPointValue})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                items(confirmedTeams, key = { it.id }) { team ->
                    val placeStr = placementMap[team.id] ?: "0"
                    val killsStr = killsMap[team.id] ?: "0"
                    val placeVal = placeStr.toLongOrNull() ?: 0L
                    val killsVal = killsStr.toLongOrNull() ?: 0L
                    val previewTotal = placeVal + (killsVal * selectedMatch.killPointValue)

                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = team.displayTeamName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Total: $previewTotal pts",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = placeStr,
                                    onValueChange = { v -> placementMap[team.id] = v.filter(Char::isDigit).take(4) },
                                    label = { Text("Place Pts") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = killsStr,
                                    onValueChange = { v -> killsMap[team.id] = v.filter(Char::isDigit).take(3) },
                                    label = { Text("Kills") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                item {
                    Button(
                        onClick = {
                            val drafts = confirmedTeams.map { team ->
                                QuickResultDraft(
                                    registrationId = team.id,
                                    teamName = team.displayTeamName,
                                    placementPoints = (placementMap[team.id]?.toLongOrNull() ?: 0L),
                                    kills = (killsMap[team.id]?.toLongOrNull() ?: 0L)
                                )
                            }
                            onPublish(selectedMatch.id, selectedMatch.killPointValue, drafts)
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("admin_publish_results_button"),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("SAVE & PUBLISH LEADERBOARD", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminAnnounceSubTab(
    matches: List<TournamentMatch>,
    selectedMatch: TournamentMatch?,
    roomCredentials: RoomCredentials?,
    onSelectMatch: (String) -> Unit,
    onCopied: () -> Unit
) {
    val clipboard = LocalClipboardManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (matches.isNotEmpty() && selectedMatch != null) {
            AdminMatchPicker(
                matches = matches,
                selectedMatch = selectedMatch,
                onSelect = onSelectMatch
            )

            val roomId = roomCredentials?.roomId?.ifBlank { "TBD" } ?: "TBD"
            val roomPwd = roomCredentials?.roomPassword?.ifBlank { "TBD" } ?: "TBD"
            val message = buildString {
                appendLine("🔥 *SCARFALL 2.0 TOURNAMENT ROOM LIVE* 🔥")
                appendLine("🏆 *Match:* ${selectedMatch.title}")
                appendLine("🗺️ *Mode:* ${selectedMatch.modeMap} (${selectedMatch.parsedFormat.wireValue})")
                appendLine("⏰ *Time:* ${formatMatchDateTime(selectedMatch.scheduledAtMillis)}")
                appendLine("💰 *Prize/Entry:* ${selectedMatch.prizeBadge}")
                appendLine("────────────────────")
                appendLine("🔑 *Room ID:* `$roomId`")
                appendLine("🔒 *Password:* `$roomPwd`")
                if (selectedMatch.youtubeUrl.isNotBlank()) {
                    appendLine("📺 *Watch Live:* ${selectedMatch.youtubeUrl}")
                }
                appendLine("⚠️ *Rules:* Mobile only (No Emulators). Top 3 must keep full screen recording.")
            }.trimEnd()

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(16.dp)
                )
            }

            Button(
                onClick = {
                    clipboard.setText(AnnotatedString(message))
                    onCopied()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("admin_copy_announcement_button"),
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.copy_announcement), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun AdminMatchPicker(
    matches: List<TournamentMatch>,
    selectedMatch: TournamentMatch,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxWidth()) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true },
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
                Text(
                    text = selectedMatch.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Filled.ArrowDropDown,
                    contentDescription = "Choose Match",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            matches.forEach { m ->
                DropdownMenuItem(
                    text = { Text(m.title, color = MaterialTheme.colorScheme.onSurface) },
                    onClick = {
                        expanded = false
                        onSelect(m.id)
                    }
                )
            }
        }
    }
}

@Composable
private fun MatchEditorDialog(
    existingMatch: TournamentMatch?,
    existingRoom: RoomCredentials?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, MapKey, MatchFormat, MatchStatus, Long, Long, String, String, Long, Boolean, String, String) -> Unit
) {
    var title by remember { mutableStateOf(existingMatch?.title ?: "") }
    var modeMap by remember { mutableStateOf(existingMatch?.modeMap ?: "Classic BR • Andaman • 40 Players") }
    var mapKey by remember { mutableStateOf(existingMatch?.parsedMapKey ?: MapKey.ANDAMAN) }
    var format by remember { mutableStateOf(existingMatch?.parsedFormat ?: MatchFormat.SQUAD) }
    var status by remember { mutableStateOf(existingMatch?.parsedStatus ?: MatchStatus.UPCOMING) }
    var maxSlots by remember { mutableStateOf((existingMatch?.maxSlots ?: 25L).toString()) }
    var minutesFromNow by remember { mutableStateOf("60") }
    var prizeBadge by remember { mutableStateOf(existingMatch?.prizeBadge ?: "₹2,000 Pool • Free") }
    var youtubeUrl by remember { mutableStateOf(existingMatch?.youtubeUrl ?: "") }
    var killPointValue by remember { mutableStateOf((existingMatch?.killPointValue ?: 1L).toString()) }
    var roomId by remember { mutableStateOf(existingRoom?.roomId ?: "") }
    var roomPassword by remember { mutableStateOf(existingRoom?.roomPassword ?: "") }
    var roomLive by remember { mutableStateOf(existingMatch?.roomLive ?: false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = if (existingMatch == null) "Create Tournament" else "Edit Tournament",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; errorText = null },
                    label = { Text("Tournament Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = modeMap,
                    onValueChange = { modeMap = it; errorText = null },
                    label = { Text("Mode & Map Badge") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Map Theme", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MapKey.entries.forEach { mk ->
                        FilterChip(
                            selected = mapKey == mk,
                            onClick = { mapKey = mk },
                            label = { Text(mk.displayName) }
                        )
                    }
                }

                Text("Format", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MatchFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = format == fmt,
                            onClick = { format = fmt },
                            label = { Text(fmt.wireValue) }
                        )
                    }
                }

                Text("Status", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MatchStatus.entries.forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = { Text(st.label) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = maxSlots,
                        onValueChange = { maxSlots = it.filter(Char::isDigit).take(3) },
                        label = { Text("Max Slots") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = killPointValue,
                        onValueChange = { killPointValue = it.filter(Char::isDigit).take(2) },
                        label = { Text("Kill Pts") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                if (existingMatch == null) {
                    OutlinedTextField(
                        value = minutesFromNow,
                        onValueChange = { minutesFromNow = it.filter(Char::isDigit).take(4) },
                        label = { Text("Starts in (minutes)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = prizeBadge,
                    onValueChange = { prizeBadge = it },
                    label = { Text("Prize / Entry Badge") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = youtubeUrl,
                    onValueChange = { youtubeUrl = it },
                    label = { Text("YouTube Live URL (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = roomId,
                        onValueChange = { roomId = it },
                        label = { Text("Room ID") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = roomPassword,
                        onValueChange = { roomPassword = it },
                        label = { Text("Password") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Room Live (Unlock for Confirmed)", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = roomLive, onCheckedChange = { roomLive = it })
                }

                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val slotsNum = maxSlots.toLongOrNull() ?: 0L
                    val killPtsNum = killPointValue.toLongOrNull() ?: 1L
                    val mins = minutesFromNow.toLongOrNull() ?: 60L
                    val schedMillis = existingMatch?.scheduledAtMillis
                        ?: (System.currentTimeMillis() + mins * 60_000L)
                    when {
                        title.trim().length < 3 -> errorText = "Title must be at least 3 characters."
                        modeMap.trim().length < 3 -> errorText = "Mode & Map is required."
                        slotsNum !in 2L..100L -> errorText = "Max slots must be 2–100."
                        prizeBadge.trim().isEmpty() -> errorText = "Prize/Entry badge is required."
                        else -> onSave(
                            title, modeMap, mapKey, format, status, schedMillis,
                            slotsNum, prizeBadge, youtubeUrl, killPtsNum, roomLive, roomId, roomPassword
                        )
                    }
                },
                enabled = !isBusy
            ) {
                Text("Save Match")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
