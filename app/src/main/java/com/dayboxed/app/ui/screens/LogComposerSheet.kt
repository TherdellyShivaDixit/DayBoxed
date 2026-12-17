package com.dayboxed.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dayboxed.app.data.local.DiaryEntry
import com.dayboxed.app.ui.components.InteractiveStarRatingPicker
import com.dayboxed.app.ui.theme.CharcoalBg
import com.dayboxed.app.ui.theme.DangerRed
import com.dayboxed.app.ui.theme.HairlineBorder
import com.dayboxed.app.ui.theme.LetterboxdGreen
import com.dayboxed.app.ui.theme.SlateElevated
import com.dayboxed.app.ui.theme.SlateSurface
import com.dayboxed.app.ui.theme.TextMuted
import com.dayboxed.app.ui.theme.TextPrimary
import com.dayboxed.app.ui.theme.TextSecondary
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private const val MAX_NOTE_CHARS = 200

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogComposerSheet(
    initialDate: LocalDate,
    allEntriesByDate: Map<String, DiaryEntry>,
    onDismiss: () -> Unit,
    onSave: (date: String, note: String, rating: Float) -> Unit,
    onDelete: (date: String) -> Unit
) {
    var selectedDate by remember(initialDate) { mutableStateOf(initialDate) }
    val existingEntry = allEntriesByDate[selectedDate.toString()]

    var note by remember { mutableStateOf(existingEntry?.note.orEmpty()) }
    var rating by remember { mutableFloatStateOf(existingEntry?.rating ?: 3.5f) }
    var showDatePicker by remember { mutableStateOf(false) }

    // Determine if the selected date is a future date (planned) vs today/past (logged)
    val isFutureDate = selectedDate > LocalDate.now()
    val isPlannedEntry = existingEntry?.status == "planned"

    // Reload text & stars whenever the user changes the date in the composer
    LaunchedEffect(selectedDate, existingEntry) {
        note = existingEntry?.note.orEmpty()
        rating = existingEntry?.rating ?: 3.5f
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dateFormatter = remember { DateTimeFormatter.ofPattern("EEE, MMM d, yyyy") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SlateSurface,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 20.dp)
        ) {
            // Header + Date Picker Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        isFutureDate -> "Plan Day"
                        existingEntry != null -> "Edit Log"
                        else -> "Log Day"
                    },
                    color = TextPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(SlateElevated)
                            .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
                            .clickable { showDatePicker = true }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = "Select date",
                            tint = LetterboxdGreen,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = selectedDate.format(dateFormatter),
                            color = TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    if (existingEntry != null) {
                        IconButton(
                            onClick = {
                                onDelete(selectedDate.toString())
                                onDismiss()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Delete entry",
                                tint = DangerRed,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Future date indicator
            if (isFutureDate) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "Future date — will be saved as a planned target",
                        color = LetterboxdGreen,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Star Rating Section - HIDDEN for planned entries (shows status instead)
            if (!isPlannedEntry) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "RATE THE DAY",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "${if (rating % 1f == 0f) rating.toInt() else rating} / 5",
                        color = LetterboxdGreen,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                InteractiveStarRatingPicker(
                    rating = rating,
                    onRatingChange = { rating = it },
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    minRating = 0.5f
                )

                Spacer(modifier = Modifier.height(18.dp))
            } else {
                // Show planned status badge
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "Planned — rating & trackers hidden until logged",
                        color = TextMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
            }

            // 200-character diary note input
            OutlinedTextField(
                value = note,
                onValueChange = { if (it.length <= MAX_NOTE_CHARS) note = it },
                placeholder = {
                    Text(
                        text = if (isFutureDate) "What's the plan?" else "What happened today?",
                        color = TextMuted,
                        fontSize = 14.sp
                    )
                },
                minLines = 3,
                maxLines = 5,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedContainerColor = CharcoalBg,
                    unfocusedContainerColor = CharcoalBg,
                    focusedBorderColor = LetterboxdGreen,
                    unfocusedBorderColor = HairlineBorder,
                    cursorColor = LetterboxdGreen
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "${note.length} / $MAX_NOTE_CHARS",
                color = if (note.length >= 185) LetterboxdGreen else TextMuted,
                fontSize = 11.sp,
                modifier = Modifier.align(Alignment.End)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    onSave(selectedDate.toString(), note.trim(), rating)
                    onDismiss()
                },
                enabled = note.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LetterboxdGreen,
                    contentColor = CharcoalBg,
                    disabledContainerColor = HairlineBorder,
                    disabledContentColor = TextMuted
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = when {
                        isFutureDate -> "Save Plan"
                        existingEntry != null -> "Update Log"
                        else -> "Save Log"
                    },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (showDatePicker) {
        val todayMillis = LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val initialMillis = selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialMillis,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    // Allow future dates for planning
                    return true
                }
            }
        )

        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            selectedDate = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Select", color = LetterboxdGreen, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
