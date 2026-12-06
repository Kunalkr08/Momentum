package com.momentum.app.feature.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.momentum.app.domain.model.ThemeMode

@Composable
fun ProfileScreen(
    onOpenGoals: () -> Unit,
    onOpenInsights: () -> Unit,
    onOpenJournal: () -> Unit,
    onOpenFinance: () -> Unit,
    onOpenAccount: () -> Unit,
    viewModel: PreferencesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val preferences = state.preferences
    var showSettings by remember { mutableStateOf(false) }
    var displayName by remember(preferences.displayName) { mutableStateOf(preferences.displayName) }
    var selectedTheme by remember(preferences.themeMode) { mutableStateOf(preferences.themeMode) }
    val dismissSettings = {
        displayName = preferences.displayName
        selectedTheme = preferences.themeMode
        showSettings = false
    }

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("YOUR SPACE", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text("Profile", style = MaterialTheme.typography.headlineLarge)
        }
        Card(shape = RoundedCornerShape(24.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Icon(
                        Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.padding(14.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Column {
                    Text(
                        preferences.displayName.ifBlank { "Your momentum" },
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        preferences.interestAreas.takeIf { it.isNotEmpty() }?.joinToString(" · ")
                            ?: "A little better, every day.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Text("YOUR JOURNEY", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ProfileLink(
            title = "Goals & milestones",
            subtitle = "Keep your bigger picture in view",
            icon = Icons.Outlined.Flag,
            onClick = onOpenGoals,
        )
        ProfileLink(
            title = "Progress insights",
            subtitle = "See your consistency over time",
            icon = Icons.Outlined.Insights,
            onClick = onOpenInsights,
        )
        ProfileLink(
            title = "Daily journal",
            subtitle = "Look back on your reflections",
            icon = Icons.Outlined.EditNote,
            onClick = onOpenJournal,
        )
        ProfileLink(
            title = "Personal finance",
            subtitle = "Track spending, budgets and savings",
            icon = Icons.Outlined.AccountBalanceWallet,
            onClick = onOpenFinance,
        )
        ProfileLink(
            title = "Account",
            subtitle = "Connect to your Momentum backend account",
            icon = Icons.Outlined.AccountCircle,
            onClick = onOpenAccount,
        )
        Card(
            modifier = Modifier.clickable { showSettings = true },
            shape = RoundedCornerShape(20.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Outlined.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text("Preferences", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Appearance · ${preferences.themeMode.name.lowercase().replaceFirstChar(Char::uppercase)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(Icons.Outlined.ChevronRight, contentDescription = "Open preferences")
            }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Text(
            "Momentum · Version 1.0",
            modifier = Modifier.align(Alignment.CenterHorizontally),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = dismissSettings,
            title = { Text("Preferences") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("Display name") },
                        singleLine = true,
                    )
                    Text("Appearance", style = MaterialTheme.typography.titleMedium)
                    ThemeMode.entries.forEach { mode ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = selectedTheme == mode,
                                onClick = { selectedTheme = mode },
                            )
                            Text(
                                mode.name.lowercase().replaceFirstChar(Char::uppercase),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { selectedTheme = mode },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.updateProfile(displayName, preferences.interestAreas)
                        viewModel.updateThemeMode(selectedTheme)
                        showSettings = false
                    },
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = dismissSettings) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun ProfileLink(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    Card(shape = RoundedCornerShape(20.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Outlined.ChevronRight, contentDescription = "Open $title")
        }
    }
}
