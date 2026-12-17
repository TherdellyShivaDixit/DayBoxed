package com.dayboxed.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dayboxed.app.R
import com.dayboxed.app.data.local.AppLanguages
import com.dayboxed.app.data.local.DailyTracker
import com.dayboxed.app.data.local.ProfileEntity
import com.dayboxed.app.data.repository.ProfileCreationResult
import com.dayboxed.app.ui.components.rememberHapticsManager
import com.dayboxed.app.ui.theme.CharcoalBg
import com.dayboxed.app.ui.theme.HairlineBorder
import com.dayboxed.app.ui.theme.LetterboxdGreen
import com.dayboxed.app.ui.theme.SlateElevated
import com.dayboxed.app.ui.theme.SlateSurface
import com.dayboxed.app.ui.theme.TextMuted
import com.dayboxed.app.ui.theme.TextPrimary
import com.dayboxed.app.ui.theme.TextSecondary
import com.dayboxed.app.ui.viewmodel.DayBoxedViewModel
import com.dayboxed.app.ui.viewmodel.SettingsUiState
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.common.api.ApiException
import java.util.UUID

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    viewModel: DayBoxedViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = rememberHapticsManager()
    val profiles by viewModel.allProfiles.collectAsState()
    val selectedProfileId by viewModel.selectedProfileId.collectAsState()
    val selectedProfile = profiles.firstOrNull { it.id == selectedProfileId }
    val signInCancelled = stringResource(R.string.sign_in_cancelled)
    var pendingTrackerId by remember(selectedProfileId) { mutableStateOf<String?>(null) }
    var showCreateProfileDialog by remember { mutableStateOf(false) }

    val signInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
            try {
                val account = task.getResult(ApiException::class.java)
                viewModel.onGoogleSignInSuccess(account.email)
            } catch (e: ApiException) {
                viewModel.onGoogleSignInFailed(
                    "Google sign-in failed (${e.statusCode}). Check the Google Cloud OAuth setup."
                )
            }
        } else {
            viewModel.onGoogleSignInFailed(signInCancelled)
        }
    }

    val recoveryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onDriveRecoveryResult(result.resultCode == Activity.RESULT_OK)
    }

    LaunchedEffect(state.pendingAuthRecoveryIntent) {
        state.pendingAuthRecoveryIntent?.let(recoveryLauncher::launch)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(CharcoalBg),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.settings_title),
                color = TextPrimary,
                style = MaterialTheme.typography.headlineMedium.copy(fontSize = 28.sp)
            )
        }

        item {
            SettingsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cloud,
                        contentDescription = null,
                        tint = LetterboxdGreen
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.backup_title),
                            color = TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (state.backupEnabled && state.connectedEmail != null) {
                                state.connectedEmail
                            } else {
                                stringResource(R.string.backup_description)
                            },
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    if (state.isSyncing) {
                        androidx.compose.material3.CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = LetterboxdGreen,
                            strokeWidth = 2.dp
                        )
                    }
                    Switch(
                        checked = state.backupEnabled,
                        enabled = !state.isSyncing,
                        onCheckedChange = { enabled ->
                            haptics.selection()
                            if (viewModel.setBackupEnabled(enabled)) {
                                signInLauncher.launch(viewModel.getGoogleSignInIntent())
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CharcoalBg,
                            checkedTrackColor = LetterboxdGreen
                        )
                    )
                }
                if (!state.statusMessage.isNullOrBlank()) {
                    Text(
                        text = state.statusMessage,
                        color = TextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(SlateElevated)
                            .padding(10.dp)
                    )
                }
            }
        }

        item {
            SettingsCard {
                SettingsSectionTitle(
                    title = stringResource(R.string.daily_trackers_title),
                    subtitle = stringResource(R.string.daily_trackers_description)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    profiles.forEach { profile ->
                        FilterChip(
                            selected = profile.id == selectedProfileId,
                            onClick = {
                                if (profile.id != selectedProfileId) {
                                    haptics.selection()
                                    viewModel.setSelectedProfileId(profile.id)
                                }
                            },
                            label = {
                                val labelColor by animateColorAsState(
                                    targetValue = if (profile.id == selectedProfileId) {
                                        LetterboxdGreen
                                    } else {
                                        TextSecondary
                                    },
                                    animationSpec = spring(stiffness = 750f, dampingRatio = 0.9f),
                                    label = "Profile selection color"
                                )
                                Text(profile.name, color = labelColor)
                            }
                        )
                    }
                    IconButton(
                        onClick = { showCreateProfileDialog = true },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(SlateElevated)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.add_profile),
                            tint = LetterboxdGreen
                        )
                    }
                }
                val trackers = selectedProfile?.dailyTrackers.orEmpty()
                if (trackers.isEmpty() && pendingTrackerId == null) {
                    Text(
                        text = stringResource(R.string.no_trackers),
                        color = TextMuted,
                        fontSize = 13.sp
                    )
                }
                trackers.forEach { tracker ->
                    TrackerEditorRow(
                        tracker = tracker,
                        onNameCommit = { newName ->
                            haptics.confirm()
                            updateTrackers(viewModel, selectedProfile, trackers, tracker.id) { current ->
                                current.copy(name = newName)
                            }
                        },
                        onRemove = {
                            if (selectedProfile != null) {
                                haptics.reject()
                                viewModel.setDailyTrackers(
                                    selectedProfile.id,
                                    trackers.filterNot { it.id == tracker.id }
                                )
                            }
                        }
                    )
                }
                pendingTrackerId?.let { trackerId ->
                    selectedProfile?.let { profile ->
                        TrackerEditorRow(
                            tracker = DailyTracker(trackerId, ""),
                            isDraft = true,
                            onNameCommit = { name ->
                                haptics.confirm()
                                viewModel.setDailyTrackers(
                                    profile.id,
                                    trackers + DailyTracker(trackerId, name)
                                )
                                pendingTrackerId = null
                            },
                            onRemove = { pendingTrackerId = null }
                        )
                    }
                }
                Button(
                    onClick = {
                        pendingTrackerId = UUID.randomUUID().toString()
                    },
                    enabled = selectedProfile != null &&
                        trackers.size < 5 &&
                        pendingTrackerId == null,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SlateElevated,
                        contentColor = LetterboxdGreen
                    )
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(stringResource(R.string.add_tracker))
                }
            }

        }

        item {
            SettingsCard {
                SettingsSectionTitle(title = stringResource(R.string.language_title))
                LanguagePicker(
                    selectedTag = state.languageTag,
                    onLanguageSelected = { language ->
                        haptics.selection()
                        viewModel.setAppLanguage(language)
                        context.findActivity()?.recreate()
                    }
                )
            }
        }

        item {
            SettingsCard {
                SettingsSectionTitle(title = stringResource(R.string.notifications_title))
                SettingSwitchRow(
                    title = stringResource(R.string.daily_reminders_title),
                    subtitle = stringResource(R.string.daily_reminders_description),
                    checked = state.remindersEnabled,
                    onCheckedChange = {
                        haptics.selection()
                        viewModel.setRemindersEnabled(it)
                    }
                )
                Spacer(Modifier.height(6.dp))
                SettingSwitchRow(
                    title = stringResource(R.string.memory_reminder_title),
                    subtitle = stringResource(R.string.memory_reminder_description),
                    checked = state.memoryAlertEnabled,
                    onCheckedChange = {
                        haptics.selection()
                        viewModel.setMemoryAlertEnabled(it)
                    }
                )
            }
        }

    }

    if (showCreateProfileDialog) {
        CreateProfileDialog(
            viewModel = viewModel,
            onDismiss = { showCreateProfileDialog = false }
        )
    }
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SlateSurface)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

@Composable
private fun SettingsSectionTitle(title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            title,
            color = TextPrimary,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 16.sp)
        )
        if (subtitle != null) {
            Text(subtitle, color = TextMuted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun TrackerEditorRow(
    tracker: DailyTracker,
    isDraft: Boolean = false,
    onNameCommit: (String) -> Unit,
    onRemove: () -> Unit
) {
    var draftName by remember(tracker.id, tracker.name) {
        mutableStateOf(tracker.name)
    }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val committedName = draftName.trim().take(32)
    val canCommit = committedName.isNotEmpty() &&
        (isDraft || committedName != tracker.name)
    val commit = {
        if (canCommit) {
            onNameCommit(committedName)
            focusManager.clearFocus()
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = draftName,
            onValueChange = { draftName = it.take(32) },
            singleLine = true,
            placeholder = { Text(stringResource(R.string.tracker_name_placeholder)) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { commit() }),
            modifier = Modifier.weight(1f),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                focusedBorderColor = LetterboxdGreen,
                unfocusedBorderColor = HairlineBorder,
                cursorColor = LetterboxdGreen
            )
        )
        IconButton(onClick = { commit() }, enabled = canCommit) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = stringResource(R.string.save_tracker),
                tint = if (canCommit) LetterboxdGreen else TextMuted
            )
        }
        IconButton(onClick = onRemove) {
            Icon(
                Icons.Rounded.DeleteOutline,
                contentDescription = stringResource(R.string.remove_tracker),
                tint = TextMuted
            )
        }
    }
}

@Composable
private fun CreateProfileDialog(
    viewModel: DayBoxedViewModel,
    onDismiss: () -> Unit
) {
    val haptics = rememberHapticsManager()
    var name by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isCreating by remember { mutableStateOf(false) }
    val emptyNameError = stringResource(R.string.profile_name_required)
    val duplicateNameError = stringResource(R.string.profile_name_duplicate)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.create_profile_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it.take(32)
                            errorMessage = null
                        },
                        singleLine = true,
                        label = { Text(stringResource(R.string.profile_name_placeholder)) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (name.isNotBlank() && !isCreating) {
                                    isCreating = true
                                    viewModel.createProfile(name) { result ->
                                        isCreating = false
                                        when (result) {
                                            is ProfileCreationResult.Created -> {
                                                haptics.confirm()
                                                onDismiss()
                                            }
                                            ProfileCreationResult.EmptyName -> {
                                                haptics.reject()
                                                errorMessage = emptyNameError
                                            }
                                            ProfileCreationResult.NameAlreadyExists -> {
                                                haptics.reject()
                                                errorMessage = duplicateNameError
                                            }
                                        }
                                    }
                                }
                            }
                        )
                )
                errorMessage?.let { message ->
                        Text(message, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && !isCreating,
                onClick = {
                        if (!isCreating) {
                            isCreating = true
                            viewModel.createProfile(name) { result ->
                                isCreating = false
                                when (result) {
                                    is ProfileCreationResult.Created -> {
                                        haptics.confirm()
                                        onDismiss()
                                    }
                                    ProfileCreationResult.EmptyName -> {
                                        haptics.reject()
                                        errorMessage = emptyNameError
                                    }
                                    ProfileCreationResult.NameAlreadyExists -> {
                                        haptics.reject()
                                        errorMessage = duplicateNameError
                                    }
                                }
                            }
                        }
                }
            ) {
                Text(stringResource(R.string.create_profile_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel_action))
            }
        }
    )
}

@Composable
private fun LanguagePicker(
    selectedTag: String,
    onLanguageSelected: (com.dayboxed.app.data.local.AppLanguage) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = AppLanguages.supported.firstOrNull { it.tag == selectedTag }
        ?: AppLanguages.supported.first()

    Box {
        TextButton(onClick = { expanded = true }) {
            Text(selected.nativeName, color = LetterboxdGreen, fontWeight = FontWeight.SemiBold)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            AppLanguages.supported.forEach { language ->
                DropdownMenuItem(
                    text = { Text(language.nativeName) },
                    onClick = {
                        expanded = false
                        onLanguageSelected(language)
                    }
                )
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = TextMuted, fontSize = 12.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = CharcoalBg,
                checkedTrackColor = LetterboxdGreen
            )
        )
    }
}

private fun updateTrackers(
    viewModel: DayBoxedViewModel,
    profile: ProfileEntity?,
    trackers: List<DailyTracker>,
    trackerId: String,
    transform: (DailyTracker) -> DailyTracker
) {
    if (profile == null) return
    viewModel.setDailyTrackers(
        profile.id,
        trackers.map { tracker ->
            if (tracker.id == trackerId) transform(tracker) else tracker
        }
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
