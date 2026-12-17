package com.dayboxed.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dayboxed.app.domain.OnThisDayMemory
import com.dayboxed.app.R
import com.dayboxed.app.ui.theme.HairlineBorder
import com.dayboxed.app.ui.theme.LetterboxdGreen
import com.dayboxed.app.ui.theme.LetterboxdGreenDim
import com.dayboxed.app.ui.theme.SlateSurface
import com.dayboxed.app.ui.theme.TextMuted
import com.dayboxed.app.ui.theme.TextPrimary
import com.dayboxed.app.ui.theme.TextSecondary
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Google Photos-inspired "On This Day" card showing the highest-rated past year(s)
 * and comparing them against today's rating once logged.
 */
@Composable
fun OnThisDayMemoryCard(
    memory: OnThisDayMemory,
    onEntryClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val todayLabel = LocalDate.now().format(DateTimeFormatter.ofPattern("MMMM d"))

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SlateSurface)
            .border(1.dp, LetterboxdGreen.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = LetterboxdGreen,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.on_this_day, todayLabel.uppercase()),
                    color = LetterboxdGreen,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp
                )
            }

            if (memory.topEntries.size > 1) {
                Text(
                    text = stringResource(R.string.tied_best, memory.topEntries.size),
                    color = TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            } else if (memory.totalPastYears > 1) {
                Text(
                    text = stringResource(R.string.best_of_years, memory.totalPastYears),
                    color = TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        memory.topEntries.forEachIndexed { idx, entry ->
            if (idx > 0) {
                HorizontalDivider(
                    color = HairlineBorder,
                    modifier = Modifier.padding(vertical = 10.dp)
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onEntryClick(entry.date) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = entry.date.take(4),
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    StarRatingDisplay(rating = entry.rating, starSize = 14.dp)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = entry.note,
                    color = TextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 19.sp
                )
            }
        }

        // Comparison badge against today's rating
        Spacer(modifier = Modifier.height(12.dp))
        val delta = memory.deltaFromBest
        val comparisonText = when {
            delta == null -> stringResource(
                R.string.memory_compare_no_today,
                formatHalf(memory.highestRating)
            )
            delta > 0f -> stringResource(R.string.memory_compare_beat, formatHalf(delta))
            delta < 0f -> stringResource(
                R.string.memory_compare_lower,
                formatHalf(delta),
                formatHalf(memory.highestRating)
            )
            else -> stringResource(
                R.string.memory_compare_equal,
                formatHalf(memory.highestRating)
            )
        }

        Text(
            text = comparisonText,
            color = if (delta != null && delta >= 0f) LetterboxdGreen else TextMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(if (delta != null && delta >= 0f) LetterboxdGreenDim else HairlineBorder.copy(alpha = 0.5f))
                .padding(horizontal = 10.dp, vertical = 7.dp)
        )
    }
}

private fun formatHalf(value: Float): String {
    return if (value % 1f == 0f) value.toInt().toString() else String.format("%.1f", value)
}
