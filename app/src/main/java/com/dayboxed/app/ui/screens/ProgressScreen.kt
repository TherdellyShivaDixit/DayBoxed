package com.dayboxed.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dayboxed.app.R
import com.dayboxed.app.data.local.DiaryEntry
import com.dayboxed.app.data.local.DailyTracker
import com.dayboxed.app.domain.ProgressCalculator
import com.dayboxed.app.ui.components.RatingHistogram
import com.dayboxed.app.ui.components.rememberHapticsManager
import com.dayboxed.app.ui.theme.CharcoalBg
import com.dayboxed.app.ui.theme.HairlineBorder
import com.dayboxed.app.ui.theme.LetterboxdGreen
import com.dayboxed.app.ui.theme.SlateElevated
import com.dayboxed.app.ui.theme.SlateSurface
import com.dayboxed.app.ui.theme.TextMuted
import com.dayboxed.app.ui.theme.TextPrimary
import com.dayboxed.app.ui.theme.TextSecondary
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

private enum class ProgressPeriod { WEEK, MONTH }

private val ratingColorStops = listOf(
    Color(0xFF8F4149),
    Color(0xFF99494A),
    Color(0xFFA4524A),
    Color(0xFFA85B46),
    Color(0xFFA96347),
    Color(0xFF966143),
    Color(0xFF576F51),
    Color(0xFF56734F),
    Color(0xFF4F7954),
    Color(0xFF376D4A)
)

@Composable
fun ProgressScreen(
    entries: List<DiaryEntry>,
    trackers: List<DailyTracker>,
    onDateClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var period by remember { mutableStateOf(ProgressPeriod.WEEK) }
    var weekOffset by remember { mutableIntStateOf(0) }
    var monthOffset by remember { mutableIntStateOf(0) }
    val haptics = rememberHapticsManager()

    val today = remember { LocalDate.now() }
    val currentWeekStart = remember(today, weekOffset) {
        today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(weekOffset.toLong())
    }
    val currentWeekEnd = remember(currentWeekStart) { currentWeekStart.plusDays(6) }
    val currentMonth = remember(today, monthOffset) { YearMonth.from(today).plusMonths(monthOffset.toLong()) }

    val stats = remember(entries, period, currentWeekStart, currentMonth) {
        when (period) {
            ProgressPeriod.WEEK -> ProgressCalculator.calculateForRange(entries, currentWeekStart, currentWeekEnd, today)
            ProgressPeriod.MONTH -> ProgressCalculator.calculateForMonth(entries, currentMonth, today)
        }
    }

    val entryMap = remember(entries, today) {
        entries
            .filter { it.status == "logged" && it.date <= today.toString() }
            .associateBy { it.date }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(CharcoalBg),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.nav_progress),
                color = TextPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.6).sp
            )
        }

        // Top Week | Month Switcher
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(SlateSurface)
                    .padding(4.dp)
            ) {
                PeriodTabButton(
                    label = stringResource(R.string.week_label),
                    selected = period == ProgressPeriod.WEEK,
                    onClick = {
                        if (period != ProgressPeriod.WEEK) {
                            haptics.selection()
                            period = ProgressPeriod.WEEK
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                PeriodTabButton(
                    label = stringResource(R.string.month_label),
                    selected = period == ProgressPeriod.MONTH,
                    onClick = {
                        if (period != ProgressPeriod.MONTH) {
                            haptics.selection()
                            period = ProgressPeriod.MONTH
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Period Navigation Bar
        item {
            val label = when (period) {
                ProgressPeriod.WEEK -> {
                    val fmt = DateTimeFormatter.ofPattern("MMM d")
                    "${currentWeekStart.format(fmt)} – ${currentWeekEnd.format(fmt)}, ${currentWeekEnd.year}"
                }
                ProgressPeriod.MONTH -> {
                    currentMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
                }
            }
            val canGoNext = when (period) {
                ProgressPeriod.WEEK -> weekOffset < 0
                ProgressPeriod.MONTH -> monthOffset < 0
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        haptics.selection()
                        if (period == ProgressPeriod.WEEK) weekOffset-- else monthOffset--
                    }
                ) {
                    Icon(
                        Icons.Rounded.ChevronLeft,
                        contentDescription = stringResource(R.string.previous_period),
                        tint = TextPrimary
                    )
                }

                AnimatedContent(
                    targetState = label,
                    transitionSpec = {
                        (slideInVertically(
                            animationSpec = spring(stiffness = 750f, dampingRatio = 0.9f)
                        ) { it / 5 } + fadeIn(animationSpec = tween(120))) togetherWith
                            (slideOutVertically(
                                animationSpec = spring(stiffness = 750f, dampingRatio = 0.9f)
                            ) { -it / 5 } + fadeOut(animationSpec = tween(100)))
                    },
                    label = "Progress period label"
                ) { visibleLabel ->
                    Text(
                        text = visibleLabel,
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                IconButton(
                    onClick = {
                        if (canGoNext) {
                            haptics.selection()
                            if (period == ProgressPeriod.WEEK) weekOffset++ else monthOffset++
                        }
                    },
                    enabled = canGoNext
                ) {
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = stringResource(R.string.next_period),
                        tint = if (canGoNext) TextPrimary else TextMuted.copy(alpha = 0.35f)
                    )
                }
            }
        }

        // Summary KPI Row (Average, Logged)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatTile(
                    label = stringResource(R.string.average_rating),
                    value = stats.averageRating?.let { String.format("%.2f★", it) } ?: "—",
                    accent = true,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    label = stringResource(R.string.logged_label),
                    value = "${stats.loggedCount}/${stats.totalDaysInPeriod}",
                    accent = false,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Week 7-day strip OR Month heatmap calendar
        item {
            AnimatedContent(
                targetState = period to when (period) {
                    ProgressPeriod.WEEK -> currentWeekStart.toString()
                    ProgressPeriod.MONTH -> currentMonth.toString()
                },
                transitionSpec = {
                    (slideInHorizontally(
                        animationSpec = spring(stiffness = 700f, dampingRatio = 0.9f)
                    ) { it / 14 } + fadeIn()) togetherWith
                        (slideOutHorizontally(
                            animationSpec = spring(stiffness = 700f, dampingRatio = 0.9f)
                        ) { -it / 14 } + fadeOut())
                },
                label = "Progress calendar transition"
            ) { visibleState ->
                when (visibleState.first) {
                    ProgressPeriod.WEEK -> WeekStripCard(
                        weekStart = LocalDate.parse(visibleState.second),
                        today = today,
                        entryMap = entryMap,
                        trackers = trackers,
                        onDateClick = onDateClick
                    )
                    ProgressPeriod.MONTH -> MonthHeatmapCard(
                        yearMonth = YearMonth.parse(visibleState.second),
                        today = today,
                        entryMap = entryMap,
                        trackers = trackers,
                        onDateClick = onDateClick
                    )
                }
            }
        }

        // Letterboxd-style Rating Histogram
        item {
            RatingHistogram(histogram = stats.histogram)
        }

        // Period entries list
        if (stats.entries.isNotEmpty()) {
            item {
                Text(
                    text = stringResource(
                        R.string.entries_in_period,
                        stringResource(
                            if (period == ProgressPeriod.WEEK) R.string.week_label else R.string.month_label
                        ).uppercase()
                    ),
                    color = TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            items(items = stats.entries, key = { "prog_${it.date}" }) { entry ->
                DiaryFeedRow(entry = entry, onClick = { onDateClick(entry.date) })
            }
        }
    }
}

@Composable
private fun PeriodTabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedColor by animateColorAsState(
        targetValue = if (selected) LetterboxdGreen else SlateSurface,
        animationSpec = spring(stiffness = 750f, dampingRatio = 0.9f),
        label = "Progress period selection"
    )
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(selectedColor)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) CharcoalBg else TextSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    accent: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(SlateSurface)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            color = if (accent) LetterboxdGreen else TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            color = TextMuted,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp
        )
    }
}

@Composable
private fun WeekStripCard(
    weekStart: LocalDate,
    today: LocalDate,
    entryMap: Map<String, DiaryEntry>,
    trackers: List<DailyTracker>,
    onDateClick: (String) -> Unit
) {
    val dayNames = listOf("M", "T", "W", "T", "F", "S", "S")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SlateSurface)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        for (i in 0 until 7) {
            val date = weekStart.plusDays(i.toLong())
            val entry = entryMap[date.toString()]
            val isFuture = date.isAfter(today)
            val entryColor = entry?.let { ratingColor(it.rating) }
            val tileColor by animateColorAsState(
                targetValue = entryColor
                    ?: SlateElevated.copy(alpha = if (isFuture) 0.35f else 0.8f),
                animationSpec = spring(stiffness = 800f, dampingRatio = 0.9f),
                label = "Week rating tile color"
            )
            val trackerStatuses = trackerStatuses(entry, trackers)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(tileColor)
                    .then(
                        if (date == today) Modifier.border(1.dp, TextPrimary, RoundedCornerShape(8.dp))
                        else Modifier
                    )
                    .clickable { onDateClick(date.toString()) }
                    .padding(vertical = 8.dp, horizontal = 1.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = dayNames[i],
                    color = entryColor?.let(::contrastingTextColor) ?: TextMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (entry != null) {
                        if (entry.rating % 1f == 0f) "${entry.rating.toInt()}★" else "${entry.rating}"
                    } else {
                        date.dayOfMonth.toString()
                    },
                    color = entryColor?.let(::contrastingTextColor) ?: TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                if (trackerStatuses.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    TrackerIndicatorDots(trackerStatuses)
                }
            }
        }
    }
}

@Composable
private fun MonthHeatmapCard(
    yearMonth: YearMonth,
    today: LocalDate,
    entryMap: Map<String, DiaryEntry>,
    trackers: List<DailyTracker>,
    onDateClick: (String) -> Unit
) {
    val firstDayOfMonth = yearMonth.atDay(1)
    val leadingBlanks = (firstDayOfMonth.dayOfWeek.value - 1) // Monday = 0
    val daysInMonth = yearMonth.lengthOfMonth()
    val totalCells = leadingBlanks + daysInMonth
    val rows = (totalCells + 6) / 7

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SlateSurface)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach { d ->
                Text(
                    text = d,
                    color = TextMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        for (r in 0 until rows) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (c in 0 until 7) {
                    val cellIndex = r * 7 + c
                    val dayNum = cellIndex - leadingBlanks + 1
                    if (dayNum in 1..daysInMonth) {
                        val date = yearMonth.atDay(dayNum)
                        val entry = entryMap[date.toString()]
                        val isFuture = date.isAfter(today)
                        val entryColor = entry?.let { ratingColor(it.rating) }
                        val tileColor by animateColorAsState(
                            targetValue = entryColor
                                ?: if (isFuture) CharcoalBg.copy(alpha = 0.45f)
                                else HairlineBorder.copy(alpha = 0.65f),
                            animationSpec = spring(stiffness = 800f, dampingRatio = 0.9f),
                            label = "Month rating tile color"
                        )
                        val statuses = trackerStatuses(entry, trackers)

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(tileColor)
                                .then(
                                    if (date == today) Modifier.border(1.dp, TextPrimary, RoundedCornerShape(6.dp))
                                    else Modifier
                                )
                                .clickable { onDateClick(date.toString()) },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = dayNum.toString(),
                                    color = entryColor?.let(::contrastingTextColor)
                                        ?: if (isFuture) TextMuted.copy(alpha = 0.4f)
                                        else TextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = if (entry != null) FontWeight.Bold else FontWeight.Normal
                                )
                                if (statuses.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    TrackerIndicatorDots(statuses)
                                }
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                    }
                }
            }
        }
    }
}

private fun ratingColor(rating: Float): Color {
    val position = (rating.coerceIn(0.5f, 5f) - 0.5f) * 2f
    val startIndex = position.toInt().coerceIn(0, ratingColorStops.lastIndex - 1)
    val fraction = position - startIndex
    val start = ratingColorStops[startIndex]
    val end = ratingColorStops[startIndex + 1]
    return Color(
        red = start.red + (end.red - start.red) * fraction,
        green = start.green + (end.green - start.green) * fraction,
        blue = start.blue + (end.blue - start.blue) * fraction
    )
}

private fun contrastingTextColor(background: Color): Color =
    if ((1.05f / (background.luminance() + 0.05f)) >=
        ((background.luminance() + 0.05f) / (CharcoalBg.luminance() + 0.05f))
    ) TextPrimary else CharcoalBg

private fun trackerStatuses(
    entry: DiaryEntry?,
    trackers: List<DailyTracker>
): List<Boolean> = entry?.let { loggedEntry ->
    trackers.map { tracker -> loggedEntry.trackerValues[tracker.id] == true }
}.orEmpty()

@Composable
private fun TrackerIndicatorDots(statuses: List<Boolean>) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        statuses.forEach { completed ->
            val color = if (completed) Color(0xFF00B66A) else Color(0xFFFF6B70)
            val animatedColor by androidx.compose.animation.animateColorAsState(
                targetValue = color,
                animationSpec = spring(stiffness = 700f, dampingRatio = 0.9f),
                label = "Tracker dot color"
            )
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(animatedColor)
            )
        }
    }
}
