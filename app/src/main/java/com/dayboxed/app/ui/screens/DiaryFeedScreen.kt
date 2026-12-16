package com.dayboxed.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dayboxed.app.data.local.DiaryEntry
import com.dayboxed.app.data.local.ProfileEntity
import com.dayboxed.app.domain.OnThisDayMemory
import com.dayboxed.app.ui.components.OnThisDayMemoryCard
import com.dayboxed.app.ui.components.ProfileSwitcherRow
import com.dayboxed.app.ui.components.StarRatingDisplay
import com.dayboxed.app.ui.theme.CharcoalBg
import com.dayboxed.app.ui.theme.HairlineBorder
import com.dayboxed.app.ui.theme.LetterboxdGreen
import com.dayboxed.app.ui.theme.SlateSurface
import com.dayboxed.app.ui.theme.TextMuted
import com.dayboxed.app.ui.theme.TextPrimary
import com.dayboxed.app.ui.theme.TextSecondary
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@Composable
fun DiaryFeedScreen(
    entries: List<DiaryEntry>,
    memory: OnThisDayMemory?,
    profiles: List<ProfileEntity>,
    activeProfileId: String,
    onSelectProfile: (String) -> Unit,
    onAddProfile: (String) -> Unit,
    onEntryClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val grouped = remember(entries) {
        entries.groupBy { YearMonth.from(LocalDate.parse(it.date)) }
    }
    val monthHeaderFormatter = remember { DateTimeFormatter.ofPattern("MMMM yyyy") }
    val todayLogged = remember(entries) {
        val todayStr = LocalDate.now().toString()
        entries.any { it.date == todayStr }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(CharcoalBg),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ProfileSwitcherRow(
                profiles = profiles,
                selectedProfileId = activeProfileId,
                onSelectProfile = onSelectProfile,
                onAddProfile = onAddProfile,
                showAddProfile = false
            )
        }

        // Minimal Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(
                        text = "DayBoxed",
                        color = TextPrimary,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.6).sp
                    )
                    Text(
                        text = if (todayLogged) "Today logged" else "Today not logged yet",
                        color = if (todayLogged) LetterboxdGreen else TextMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Text(
                    text = "${entries.size} DAYS",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp
                )
            }
        }

        // On This Day Memory card (highest-rated past year or tied winners)
        if (memory != null) {
            item(key = "on_this_day") {
                OnThisDayMemoryCard(
                    memory = memory,
                    onEntryClick = onEntryClick
                )
            }
        }

        if (entries.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 64.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "No days logged yet",
                            color = TextPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Tap the green + button to record today in 200 characters.",
                            color = TextMuted,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        } else {
            grouped.forEach { (yearMonth, monthEntries) ->
                item(key = "header_$yearMonth") {
                    Text(
                        text = yearMonth.format(monthHeaderFormatter).uppercase(),
                        color = TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        modifier = Modifier.padding(top = 12.dp, bottom = 2.dp)
                    )
                }

                items(items = monthEntries, key = { it.date }) { entry ->
                    DiaryFeedRow(
                        entry = entry,
                        onClick = { onEntryClick(entry.date) }
                    )
                }
            }
        }
    }
}

@Composable
fun DiaryFeedRow(
    entry: DiaryEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val parsedDate = remember(entry.date) { LocalDate.parse(entry.date) }
    val dayOfMonth = remember(parsedDate) { String.format("%02d", parsedDate.dayOfMonth) }
    val dayOfWeek = remember(parsedDate) { parsedDate.format(DateTimeFormatter.ofPattern("EEE")).uppercase() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(SlateSurface)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Compact Letterboxd-style date tile
            Column(
                modifier = Modifier.width(38.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = dayOfMonth,
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = dayOfWeek,
                    color = TextMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Entry text + right-aligned stars
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = entry.note,
                        color = TextPrimary,
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp)
                    )
                    StarRatingDisplay(
                        rating = entry.rating,
                        starSize = 13.dp
                    )
                }
            }
        }
        HorizontalDivider(color = HairlineBorder.copy(alpha = 0.4f), thickness = 0.5.dp)
    }
}
