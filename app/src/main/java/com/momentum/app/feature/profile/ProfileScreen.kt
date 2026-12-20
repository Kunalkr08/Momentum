package com.momentum.app.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.momentum.app.core.designsystem.components.MomentumAvatar
import com.momentum.app.core.designsystem.components.MomentumBackHeader
import com.momentum.app.core.designsystem.components.MomentumIcon
import com.momentum.app.core.designsystem.components.MomentumListCard
import com.momentum.app.core.designsystem.components.MomentumListRow
import com.momentum.app.core.designsystem.components.MomentumSegmented
import com.momentum.app.core.designsystem.components.MomentumSurface
import com.momentum.app.core.designsystem.components.SectionHeader
import com.momentum.app.domain.model.ThemeMode
import com.momentum.app.feature.account.AccountViewModel
import com.momentum.app.feature.onboarding.interestOptions

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    onBack: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenPasswords: () -> Unit = {},
    onOpenAlarms: () -> Unit,
    viewModel: PreferencesViewModel = hiltViewModel(),
    accountViewModel: AccountViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val accountState by accountViewModel.state.collectAsState()
    val preferences = state.preferences
    val account = accountState.account
    var showEditProfile by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        MomentumBackHeader(eyebrow = "", title = "Profile", onBack = onBack)

        MomentumSurface(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                MomentumAvatar(name = preferences.displayName, size = 64.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        preferences.displayName.ifBlank { "Your name" },
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        preferences.interestAreas.sorted().joinToString(" · ").ifBlank { "No focus areas yet" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(onClick = { showEditProfile = true }, modifier = Modifier.height(40.dp)) {
                    Text("Edit", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        MomentumSurface(modifier = Modifier.fillMaxWidth(), onClick = onOpenAccount) {
            MomentumListRow(
                title = if (account != null) "Backup & sync on" else "Back up your habits",
                subtitle = account?.email ?: "Sign in or create an account to sync across devices",
                leading = {
                    MomentumIcon(
                        if (account != null) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
                        if (account != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        neutral = account == null,
                    )
                },
                showChevron = true,
            )
        }

        MomentumSurface(modifier = Modifier.fillMaxWidth(), onClick = onOpenPasswords) {
            MomentumListRow(
                title = "Passwords",
                subtitle = "Saved logins, locked with your face",
                leading = { MomentumIcon(Icons.Outlined.Lock, MaterialTheme.colorScheme.primary) },
                showChevron = true,
            )
        }

        SectionHeader(title = "Appearance")
        MomentumSegmented(
            options = listOf(ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark", ThemeMode.SYSTEM to "System"),
            selected = preferences.themeMode,
            onSelect = viewModel::updateThemeMode,
        )

        SectionHeader(title = "Reminders")
        MomentumSurface(modifier = Modifier.fillMaxWidth(), onClick = onOpenAlarms) {
            MomentumListRow(
                title = "Scheduled alarms",
                subtitle = "Monthly, weekly and one-off alarms with notes",
                leading = { MomentumIcon(Icons.Outlined.Alarm, MaterialTheme.colorScheme.primary) },
                showChevron = true,
            )
        }

        if (account != null) {
            Button(
                onClick = accountViewModel::signOut,
                enabled = !accountState.isLoading,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.error,
                ),
            ) {
                Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null)
                Text("Sign out", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp))
            }
        }
        accountState.notice?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Text(
            "Momentum 1.0",
            modifier = Modifier.align(Alignment.CenterHorizontally),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (showEditProfile) {
        var displayName by remember(preferences.displayName) { mutableStateOf(preferences.displayName) }
        var areas by remember(preferences.interestAreas) { mutableStateOf(preferences.interestAreas) }
        AlertDialog(
            onDismissRequest = { showEditProfile = false },
            title = { Text("Edit profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Focus areas", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        interestOptions.forEach { option ->
                            FilterChip(
                                selected = option in areas,
                                onClick = { areas = if (option in areas) areas - option else areas + option },
                                label = { Text(option) },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.updateProfile(displayName, areas)
                        if (displayName.isNotBlank()) showEditProfile = false
                    },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showEditProfile = false }) { Text("Cancel") } },
        )
    }
}
