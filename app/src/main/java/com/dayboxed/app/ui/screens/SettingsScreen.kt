package com.dayboxed.app.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dayboxed.app.notifications.AlarmScheduler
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    viewModel: DayBoxedViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val exactAlarmsAllowed = remember(state) { AlarmScheduler.canScheduleExactAlarms(context) }

    val signInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
            try {
                val account = task.getResult(ApiException::class.java)
                viewModel.onGoogleSignInSuccess(account.email)
            } catch (e: ApiException) {
                viewModel.onGoogleSignInFailed("Google Sign-In failed (code ${e.statusCode}). Check SHA-1 OAuth client in Google Cloud.")
            }
        } else {
            viewModel.onGoogleSignInFailed("Google Sign-In cancelled.")
        }
    }

    val recoveryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.backupNow()
        }
    }

    LaunchedEffect(state.pendingAuthRecoveryIntent) {
        state.pendingAuthRecoveryIntent?.let { intent ->
            viewModel.consumePendingAuthIntent()
            recoveryLauncher.launch(intent)
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(CharcoalBg),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Settings",
                color = TextPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.6).sp
            )
        }

        // Google Drive ("My Diaries") Sync Section
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SlateSurface)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (state.connectedEmail != null) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                        contentDescription = null,
                        tint = if (state.connectedEmail != null) LetterboxdGreen else TextMuted
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Google Drive Backup",
                            color = TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = state.connectedEmail ?: "Not connected • Saves to My Diaries folder",
                            color = if (state.connectedEmail != null) LetterboxdGreen else TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    if (state.isSyncing) {
                        CircularProgressIndicator(
                            color = LetterboxdGreen,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                if (state.connectedEmail == null) {
                    Button(
                        onClick = { signInLauncher.launch(viewModel.getGoogleSignInIntent()) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LetterboxdGreen,
                            contentColor = CharcoalBg
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Connect Gmail & Google Drive", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Text(
                        text = if (state.lastSyncTimestamp > 0L) {
                            val fmt = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
                            "Folder: My Diaries/dayboxed_backup.json • Last synced ${fmt.format(Date(state.lastSyncTimestamp))}"
                        } else {
                            "Folder: My Diaries/dayboxed_backup.json"
                        },
                        color = TextMuted,
                        fontSize = 11.sp
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-backup on save", color = TextPrimary, fontSize = 14.sp)
                            Text("Uploads automatically after each log", color = TextMuted, fontSize = 12.sp)
                        }
                        Switch(
                            checked = state.autoSyncEnabled,
                            onCheckedChange = viewModel::setAutoSync,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = CharcoalBg,
                                checkedTrackColor = LetterboxdGreen
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = viewModel::backupNow,
                            enabled = !state.isSyncing,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LetterboxdGreen,
                                contentColor = CharcoalBg
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Backup", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }

                        OutlinedButton(
                            onClick = viewModel::restoreNow,
                            enabled = !state.isSyncing,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Restore", color = TextPrimary, fontSize = 13.sp)
                        }
                    }

                    TextButton(
                        onClick = viewModel::signOutGoogle,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Disconnect Gmail", color = TextMuted, fontSize = 12.sp)
                    }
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

        // Daily Notifications Schedule Section
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SlateSurface)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Notifications, contentDescription = null, tint = LetterboxdGreen)
                    Text(
                        text = "Daily Schedule",
                        color = TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("11:00 PM & 5:00 AM Log Alerts", color = TextPrimary, fontSize = 14.sp)
                        Text(
                            "11:00 PM if today is unlogged • 5:00 AM fallback if yesterday was missed",
                            color = TextMuted,
                            fontSize = 12.sp
                        )
                    }
                    Switch(
                        checked = state.remindersEnabled,
                        onCheckedChange = viewModel::setRemindersEnabled,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CharcoalBg,
                            checkedTrackColor = LetterboxdGreen
                        )
                    )
                }

                HorizontalDivider(color = HairlineBorder)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = LetterboxdGreen,
                                modifier = Modifier.size(14.dp)
                            )
                            Text("3:00 AM On This Day Memory", color = TextPrimary, fontSize = 14.sp)
                        }
                        Text(
                            "Shows highest-rated past year (or all tied top years) on home screen",
                            color = TextMuted,
                            fontSize = 12.sp
                        )
                    }
                    Switch(
                        checked = state.memoryAlertEnabled,
                        onCheckedChange = viewModel::setMemoryAlertEnabled,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CharcoalBg,
                            checkedTrackColor = LetterboxdGreen
                        )
                    )
                }

                if (!exactAlarmsAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    HorizontalDivider(color = HairlineBorder)
                    OutlinedButton(
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Allow Exact Alarm Timing", color = LetterboxdGreen, fontSize = 13.sp)
                    }
                }

                HorizontalDivider(color = HairlineBorder)

                // Quick local test triggers
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = viewModel::sendTestReminderNotification,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Test Log Alert", color = TextSecondary, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = viewModel::sendTestMemoryNotification,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Test Memory", color = TextSecondary, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}