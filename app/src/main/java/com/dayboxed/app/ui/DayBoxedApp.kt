package com.dayboxed.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dayboxed.app.ui.screens.DiaryFeedScreen
import com.dayboxed.app.ui.screens.LogComposerSheet
import com.dayboxed.app.ui.screens.ProgressScreen
import com.dayboxed.app.ui.screens.SettingsScreen
import com.dayboxed.app.ui.theme.CharcoalBg
import com.dayboxed.app.ui.theme.LetterboxdGreen
import com.dayboxed.app.ui.theme.SlateSurface
import com.dayboxed.app.ui.theme.TextMuted
import com.dayboxed.app.ui.viewmodel.DayBoxedViewModel
import java.time.LocalDate

private enum class DayBoxedTab(val label: String, val icon: ImageVector) {
    DIARY("Diary", Icons.Rounded.Book),
    PROGRESS("Progress", Icons.Rounded.BarChart),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

@Composable
fun DayBoxedApp(
    viewModel: DayBoxedViewModel,
    pendingLaunchDate: String?,
    pendingLaunchProfileId: String?,
    pendingOpenComposer: Boolean,
    onLaunchIntentConsumed: () -> Unit
) {
    val entries by viewModel.activeProfileEntries.collectAsStateWithLifecycle()
    val entriesAcrossProfiles by viewModel.allEntries.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val activeProfileId by viewModel.activeProfileId.collectAsStateWithLifecycle()
    val memory by viewModel.onThisDayMemory.collectAsStateWithLifecycle()
    val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()

    val entriesByDate = remember(entriesAcrossProfiles) {
        entriesAcrossProfiles.associateBy { it.profileId to it.date }
    }

    var activeTab by remember { mutableStateOf(DayBoxedTab.DIARY) }
    var composerDate by remember { mutableStateOf<LocalDate?>(null) }
    var composerProfileId by remember { mutableStateOf<String?>(null) }

    // Open composer pre-locked to yesterday/today when launched from a notification
    LaunchedEffect(pendingOpenComposer, pendingLaunchDate, pendingLaunchProfileId) {
        if (pendingOpenComposer) {
            val target = runCatching {
                pendingLaunchDate?.let { LocalDate.parse(it) } ?: LocalDate.now()
            }.getOrDefault(LocalDate.now())
            activeTab = DayBoxedTab.DIARY
            composerDate = target
            composerProfileId = pendingLaunchProfileId
            onLaunchIntentConsumed()
        }
    }

    Scaffold(
        containerColor = CharcoalBg,
        floatingActionButton = {
            if (activeTab != DayBoxedTab.SETTINGS) {
                FloatingActionButton(
                    onClick = {
                        composerProfileId = null
                        composerDate = LocalDate.now()
                    },
                    containerColor = LetterboxdGreen,
                    contentColor = CharcoalBg,
                    shape = CircleShape
                ) {
                    Icon(imageVector = Icons.Rounded.Add, contentDescription = "Log today")
                }
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = SlateSurface,
                tonalElevation = 0.dp
            ) {
                DayBoxedTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    NavigationBarItem(
                        selected = selected,
                        onClick = { activeTab = tab },
                        icon = {
                            Icon(imageVector = tab.icon, contentDescription = tab.label)
                        },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = LetterboxdGreen,
                            selectedTextColor = LetterboxdGreen,
                            unselectedIconColor = TextMuted,
                            unselectedTextColor = TextMuted,
                            indicatorColor = CharcoalBg
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        when (activeTab) {
            DayBoxedTab.DIARY -> DiaryFeedScreen(
                entries = entries,
                memory = memory,
                profiles = profiles,
                activeProfileId = activeProfileId,
                onSelectProfile = viewModel::selectProfile,
                onAddProfile = viewModel::addProfile,
                onEntryClick = { dateStr -> composerDate = LocalDate.parse(dateStr) },
                modifier = Modifier.padding(innerPadding)
            )

            DayBoxedTab.PROGRESS -> ProgressScreen(
                entries = entries,
                profiles = profiles,
                activeProfileId = activeProfileId,
                onSelectProfile = viewModel::selectProfile,
                onAddProfile = viewModel::addProfile,
                onDateClick = { dateStr -> composerDate = LocalDate.parse(dateStr) },
                modifier = Modifier.padding(innerPadding)
            )

            DayBoxedTab.SETTINGS -> SettingsScreen(
                state = settingsState,
                profiles = profiles,
                viewModel = viewModel,
                modifier = Modifier.padding(innerPadding)
            )
        }
    }

    composerDate?.let { date ->
        LogComposerSheet(
            initialDate = date,
            profiles = profiles,
            initialProfileId = composerProfileId ?: activeProfileId,
            allEntriesByDate = entriesByDate,
            onDismiss = { composerDate = null },
            onSave = { profileId, dateStr, note, rating ->
                viewModel.saveEntry(profileId, dateStr, note, rating)
            },
            onDelete = { profileId, dateStr ->
                viewModel.deleteEntry(profileId, dateStr)
            }
        )
    }
}
