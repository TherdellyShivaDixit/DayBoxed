package com.dayboxed.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dayboxed.app.R
import com.dayboxed.app.ui.components.rememberHapticsManager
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

private enum class DayBoxedTab(val label: Int, val icon: ImageVector) {
    DIARY(R.string.nav_diary, Icons.Rounded.Book),
    PROGRESS(R.string.nav_progress, Icons.Rounded.BarChart),
    SETTINGS(R.string.settings_title, Icons.Rounded.Settings)
}

@Composable
fun DayBoxedApp(
    viewModel: DayBoxedViewModel,
    pendingLaunchDate: String?,
    pendingOpenComposer: Boolean,
    onLaunchIntentConsumed: () -> Unit
) {
    val entries by viewModel.allEntries.collectAsStateWithLifecycle()
    val memory by viewModel.onThisDayMemory.collectAsStateWithLifecycle()
    val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()
    val profiles by viewModel.allProfiles.collectAsStateWithLifecycle()
    val selectedProfileId by viewModel.selectedProfileId.collectAsStateWithLifecycle()
    val haptics = rememberHapticsManager()

    val entriesByDate = remember(entries) { entries.associateBy { it.date } }
    val selectedProfile = profiles.firstOrNull { it.id == selectedProfileId }

    var activeTab by remember { mutableStateOf(DayBoxedTab.DIARY) }
    var composerDate by remember { mutableStateOf<LocalDate?>(null) }

    // Open composer pre-locked to yesterday/today when launched from a notification
    LaunchedEffect(pendingOpenComposer, pendingLaunchDate) {
        if (pendingOpenComposer) {
            val target = runCatching {
                pendingLaunchDate?.let { LocalDate.parse(it) } ?: LocalDate.now()
            }.getOrDefault(LocalDate.now())
            activeTab = DayBoxedTab.DIARY
            composerDate = target
            onLaunchIntentConsumed()
        }
    }

    Scaffold(
        containerColor = CharcoalBg,
        floatingActionButton = {
            if (activeTab != DayBoxedTab.SETTINGS) {
                FloatingActionButton(
                    onClick = { composerDate = LocalDate.now() },
                    containerColor = LetterboxdGreen,
                    contentColor = CharcoalBg,
                    shape = CircleShape
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.log_today)
                    )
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
                    val label = stringResource(tab.label)
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            if (activeTab != tab) {
                                haptics.selection()
                                activeTab = tab
                            }
                        },
                        icon = {
                            Icon(imageVector = tab.icon, contentDescription = label)
                        },
                        label = { Text(label) },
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
        AnimatedContent(
            targetState = activeTab,
            transitionSpec = {
                (slideInHorizontally(
                    animationSpec = spring(stiffness = 700f, dampingRatio = 0.9f)
                ) { it / 18 } + fadeIn(animationSpec = tween(160))) togetherWith
                    (slideOutHorizontally(
                        animationSpec = spring(stiffness = 700f, dampingRatio = 0.9f)
                    ) { -it / 18 } + fadeOut(animationSpec = tween(120)))
            },
            label = "Main screen transition"
        ) { visibleTab ->
            when (visibleTab) {
                DayBoxedTab.DIARY -> DiaryFeedScreen(
                    entries = entries,
                    memory = memory,
                    onEntryClick = { dateStr -> composerDate = LocalDate.parse(dateStr) },
                    modifier = Modifier.padding(innerPadding)
                )

                DayBoxedTab.PROGRESS -> ProgressScreen(
                    entries = entries,
                    trackers = selectedProfile?.dailyTrackers.orEmpty(),
                    onDateClick = { dateStr -> composerDate = LocalDate.parse(dateStr) },
                    modifier = Modifier.padding(innerPadding)
                )

                DayBoxedTab.SETTINGS -> SettingsScreen(
                    state = settingsState,
                    viewModel = viewModel,
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }
    }

    composerDate?.let { date ->
        LogComposerSheet(
            initialDate = date,
            allEntriesByDate = entriesByDate,
            trackers = selectedProfile?.dailyTrackers.orEmpty(),
            onDismiss = { composerDate = null },
            onSave = { dateStr, note, rating, trackerValues ->
                viewModel.saveEntry(dateStr, note, rating, trackerValues)
            },
            onDelete = { dateStr ->
                viewModel.deleteEntry(dateStr)
            }
        )
    }
}
