package com.dayboxed.app.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dayboxed.app.data.local.ProfileEntity
import com.dayboxed.app.ui.theme.LetterboxdGreen
import com.dayboxed.app.ui.theme.TextPrimary
import com.dayboxed.app.ui.theme.TextSecondary

@Composable
fun ProfileSwitcherRow(
    profiles: List<ProfileEntity>,
    selectedProfileId: String,
    onSelectProfile: (String) -> Unit,
    onAddProfile: (String) -> Unit,
    showAddProfile: Boolean = true,
    modifier: Modifier = Modifier
) {
    var showAddDialog by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        profiles.forEach { profile ->
            FilterChip(
                selected = selectedProfileId == profile.id,
                onClick = { onSelectProfile(profile.id) },
                label = {
                    Text(
                        profile.name,
                        color = if (selectedProfileId == profile.id) LetterboxdGreen else TextSecondary
                    )
                }
            )
        }
        if (showAddProfile) {
            FilterChip(
                selected = false,
                onClick = { showAddDialog = true },
                label = { Text("+ New", color = TextPrimary, fontWeight = FontWeight.Medium) }
            )
        }
    }

    if (showAddProfile && showAddDialog) {
        AddProfileDialog(
            onDismiss = { showAddDialog = false },
            onAddProfile = {
                onAddProfile(it)
                showAddDialog = false
            }
        )
    }
}

@Composable
fun AddProfileDialog(
    onDismiss: () -> Unit,
    onAddProfile: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Profile", color = TextPrimary) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(40) },
                label = { Text("Profile name") },
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onAddProfile(name.trim()) },
                enabled = name.isNotBlank()
            ) {
                Text("Add", color = LetterboxdGreen)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
        }
    )
}
