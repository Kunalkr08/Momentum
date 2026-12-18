package com.momentum.app.feature.finance

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.momentum.app.core.designsystem.components.MomentumPrimaryButton
import com.momentum.app.core.designsystem.components.MomentumRowDivider
import com.momentum.app.core.designsystem.components.MomentumSurface
import com.momentum.app.core.designsystem.components.ScreenContentPadding
import com.momentum.app.domain.repository.DetectedBank

/** First run and settings for bank SMS tracking. */
@Composable
fun BankSmsSetupScreen(
    onDone: () -> Unit,
    onAddByHand: () -> Unit,
    viewModel: BankSmsSetupViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    var askedOnce by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        askedOnce = true
        viewModel.onPermissionResult(result[Manifest.permission.READ_SMS] == true)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshPermission() }

    LazyColumn(
        contentPadding = ScreenContentPadding,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item {
            IconButton(onClick = onDone, modifier = Modifier.padding(top = 4.dp)) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back to Money")
            }
        }
        item {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.Chat,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Track money from your bank messages", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Momentum reads the SMS your bank sends after every payment, so money in and money out fill in by themselves.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            MomentumSurface(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Promise(Icons.Outlined.Check, "Only bank messages", "Personal chats and OTPs are skipped.")
                    MomentumRowDivider(startInset = 44.dp)
                    Promise(
                        Icons.Outlined.Lock,
                        "Only payment details are synced",
                        "Amount, payee, bank and reference sync to your Momentum account. The message text stays on your phone.",
                    )
                    MomentumRowDivider(startInset = 44.dp)
                    Promise(Icons.Outlined.History, "Last 90 days imported", "So this month isn't empty on day one.")
                }
            }
        }
        if (state.hasPermission) {
            item { BanksSection(state, onToggle = viewModel::setBankEnabled) }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                when {
                    state.isConnected -> {
                        MomentumPrimaryButton(text = "Done", onClick = onDone)
                        TextButton(onClick = viewModel::importAgain, modifier = Modifier.fillMaxWidth()) {
                            Text("Import the last 90 days again")
                        }
                        TextButton(onClick = viewModel::stopTracking, modifier = Modifier.fillMaxWidth()) {
                            Text("Stop reading bank SMS", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    state.hasPermission -> {
                        // Access is granted but tracking was switched off.
                        MomentumPrimaryButton(text = "Turn SMS tracking back on", onClick = viewModel::resumeTracking)
                        TextButton(onClick = onAddByHand, modifier = Modifier.fillMaxWidth()) {
                            Text("Add payments by hand instead")
                        }
                    }
                    else -> {
                        val blocked = askedOnce && !state.hasPermission
                        MomentumPrimaryButton(
                            text = if (blocked) "Open settings to allow SMS" else "Allow SMS access",
                            onClick = {
                                if (blocked) {
                                    context.startActivity(
                                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                                    )
                                } else {
                                    permissionLauncher.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS))
                                }
                            },
                        )
                        TextButton(onClick = onAddByHand, modifier = Modifier.fillMaxWidth()) {
                            Text("Add payments by hand instead")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Promise(icon: ImageVector, title: String, body: String) {
    Row(modifier = Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            modifier = Modifier.size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun BanksSection(state: BankSmsSetupState, onToggle: (String, Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Banks found on this phone", style = MaterialTheme.typography.titleMedium)
        MomentumSurface(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                when {
                    state.isScanning -> Row(
                        modifier = Modifier.padding(vertical = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Looking for bank messages…", style = MaterialTheme.typography.bodyMedium)
                    }
                    state.banks.isEmpty() -> Text(
                        "No bank messages from the last 90 days. New ones will be added as they arrive.",
                        modifier = Modifier.padding(vertical = 16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    else -> state.banks.forEachIndexed { index, bank ->
                        if (index > 0) MomentumRowDivider(startInset = 0.dp)
                        BankRow(
                            bank = bank,
                            checked = bank.code !in state.settings.disabledBankCodes,
                            onToggle = { onToggle(bank.code, it) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BankRow(bank: DetectedBank, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onToggle),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                bank.bankName + (bank.accountLast4?.let { " ••$it" } ?: ""),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                "${bank.sampleSender} · ${bank.messageCount} ${if (bank.messageCount == 1) "message" else "messages"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Checkbox(checked = checked, onCheckedChange = null)
    }
}
