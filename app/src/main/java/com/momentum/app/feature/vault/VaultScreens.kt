package com.momentum.app.feature.vault

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.autofill.AutofillManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.momentum.app.core.designsystem.components.MomentumBackHeader
import com.momentum.app.core.designsystem.components.MomentumChip
import com.momentum.app.core.designsystem.components.MomentumCircleButton
import com.momentum.app.core.designsystem.components.MomentumListCard
import com.momentum.app.core.designsystem.components.MomentumPrimaryButton
import com.momentum.app.core.designsystem.components.MomentumRowDivider
import com.momentum.app.core.designsystem.components.MomentumSurface
import com.momentum.app.data.vault.PasswordStrength
import com.momentum.app.data.vault.VaultEntry
import com.momentum.app.data.vault.VaultKind
import com.momentum.app.data.vault.VaultSyncStatus
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val avatarColors = listOf(
    0xFFC2185B, 0xFF2F62A8, 0xFF1B6B49, 0xFFB25E09, 0xFF6A4BC4, 0xFF0B7A75, 0xFF8D3B2F, 0xFF455A64,
).map { Color(it) }

private fun avatarColor(label: String) = avatarColors[(label.lowercase().hashCode() and Int.MAX_VALUE) % avatarColors.size]

@Composable
private fun EntryAvatar(label: String, size: androidx.compose.ui.unit.Dp = 40.dp) {
    Box(
        modifier = Modifier.size(size).background(avatarColor(label), RoundedCornerShape(size * 0.3f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label.trim().take(1).uppercase().ifBlank { "?" },
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            fontSize = (size.value * 0.42f).sp,
        )
    }
}

private fun autofillEnabled(context: Context): Boolean? {
    val manager = context.getSystemService(AutofillManager::class.java) ?: return null
    if (!manager.isAutofillSupported) return null
    return manager.hasEnabledAutofillServices()
}

@Composable
fun VaultScreen(
    onBack: () -> Unit,
    onOpenEntry: (String) -> Unit,
    onAdd: () -> Unit,
    onSetUpSync: () -> Unit = {},
    viewModel: VaultListViewModel = hiltViewModel(),
) {
    SecureScreen()
    val context = LocalContext.current
    val unlocked by viewModel.isUnlocked.collectAsStateWithLifecycle()
    var availability by remember { mutableStateOf(vaultAvailability(context)) }
    var autofillOn by remember { mutableStateOf(autofillEnabled(context)) }
    var error by remember { mutableStateOf<String?>(null) }
    LifecycleResumeEffect(Unit) {
        availability = vaultAvailability(context)
        autofillOn = autofillEnabled(context)
        onPauseOrDispose { }
    }
    val leave = {
        viewModel.lock()
        onBack()
    }
    BackHandler(onBack = leave)

    fun unlock() {
        val activity = context.findFragmentActivity() ?: return
        error = null
        showUnlockPrompt(activity, onSuccess = viewModel::unlock, onError = { error = it })
    }

    var autoPrompted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(unlocked, availability) {
        if (!unlocked && availability == VaultAvailability.READY && !autoPrompted) {
            autoPrompted = true
            unlock()
        }
    }

    if (!unlocked) {
        LockedContent(
            availability = availability,
            error = error,
            onBack = leave,
            onUnlock = ::unlock,
            onOpenSecuritySettings = {
                context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
            },
        )
    } else {
        val entries by viewModel.entries.collectAsStateWithLifecycle()
        val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
        VaultListContent(
            entries = entries,
            autofillOn = autofillOn,
            syncStatus = syncStatus,
            onSetUpSync = onSetUpSync,
            onBack = leave,
            onOpenEntry = onOpenEntry,
            onAdd = onAdd,
            onTurnOnAutofill = {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE)
                            .setData(Uri.parse("package:${context.packageName}")),
                    )
                }
            },
        )
    }
}

@Composable
private fun LockedContent(
    availability: VaultAvailability,
    error: String?,
    onBack: () -> Unit,
    onUnlock: () -> Unit,
    onOpenSecuritySettings: () -> Unit,
) {
    val ready = availability == VaultAvailability.READY
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MomentumCircleButton(
                icon = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = "Back",
                onClick = onBack,
            )
            Spacer(Modifier.weight(1f))
            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Outlined.Lock, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text("Locked", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        }
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        ) {
            Box(
                modifier = Modifier
                    .size(160.dp)
                    .background(MaterialTheme.colorScheme.surface, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (ready) Icons.Outlined.Face else Icons.Outlined.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(80.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                if (ready) "Your passwords are locked" else "Set up a screen lock first",
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            Text(
                if (ready) {
                    "Look at your phone to unlock. You can also use your fingerprint or PIN."
                } else {
                    "Passwords are protected by your phone's face, fingerprint or PIN. Add a screen lock in Settings, then come back."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            if (error != null) {
                Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (ready) {
                Button(
                    onClick = onUnlock,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(50),
                ) {
                    Icon(Icons.Outlined.Face, contentDescription = null)
                    Text("Unlock with face", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 10.dp))
                }
            } else {
                MomentumPrimaryButton(text = "Open security settings", onClick = onOpenSecuritySettings)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Shield, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "Encrypted on this phone. Never sent to our servers.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun VaultListContent(
    entries: List<VaultEntry>?,
    autofillOn: Boolean?,
    syncStatus: VaultSyncStatus?,
    onSetUpSync: () -> Unit,
    onBack: () -> Unit,
    onOpenEntry: (String) -> Unit,
    onAdd: () -> Unit,
    onTurnOnAutofill: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf<VaultKind?>(null) }
    val all = entries.orEmpty()
    val shown = all.filter { entry ->
        (filter == null || entry.kind == filter) &&
            (query.isBlank() || entry.label.contains(query, true) || entry.username.contains(query, true))
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        MomentumBackHeader(
            eyebrow = "",
            title = "Passwords",
            onBack = onBack,
            action = {
                MomentumCircleButton(
                    icon = Icons.Outlined.Add,
                    contentDescription = "Add a password",
                    onClick = onAdd,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            },
        )
        AutofillBanner(autofillOn = autofillOn, onTurnOn = onTurnOnAutofill)
        SyncBanner(status = syncStatus, onSetUp = onSetUpSync)
        TextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search ${all.size} passwords") },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(50),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MomentumChip(label = "All", selected = filter == null, onClick = { filter = null })
            VaultKind.entries.forEach { kind ->
                MomentumChip(label = kind.label, selected = filter == kind, onClick = { filter = kind })
            }
        }
        when {
            entries == null -> Unit
            all.isEmpty() -> EmptyVault(autofillOn = autofillOn)
            shown.isEmpty() -> Text(
                "No passwords match.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(8.dp),
            )
            else -> MomentumListCard {
                shown.forEachIndexed { index, entry ->
                    if (index > 0) MomentumRowDivider()
                    com.momentum.app.core.designsystem.components.MomentumListRow(
                        title = entry.label,
                        subtitle = entry.username.ifBlank { "No username" },
                        leading = { EntryAvatar(entry.label) },
                        trailing = {
                            if (entry.strength == PasswordStrength.WEAK) {
                                Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.errorContainer) {
                                    Text(
                                        "Weak",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        },
                        showChevron = true,
                        onClick = { onOpenEntry(entry.id) },
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Lock, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "Locks again when you leave this page",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
    }
}

@Composable
private fun AutofillBanner(autofillOn: Boolean?, onTurnOn: () -> Unit) {
    if (autofillOn == null) return
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (autofillOn) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(
                        if (autofillOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (autofillOn) Icons.Outlined.CheckCircle else Icons.Outlined.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = if (autofillOn) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (autofillOn) "Auto-save is on" else "Auto-save is off",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (autofillOn) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    if (autofillOn) {
                        "When you sign in to another app, we offer to save it here."
                    } else {
                        "Turn it on to save passwords when you sign in to other apps."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (autofillOn) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!autofillOn) {
                Button(onClick = onTurnOn, shape = RoundedCornerShape(50), modifier = Modifier.height(40.dp)) {
                    Text("Turn on", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun SyncBanner(status: VaultSyncStatus?, onSetUp: () -> Unit) {
    if (status == null) return
    if (!status.enabled) {
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier.size(36.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.CloudOff, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Sync is off", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Set a vault password to back up your passwords and use them on a new phone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(onClick = onSetUp, shape = RoundedCornerShape(50), modifier = Modifier.height(40.dp)) {
                    Text("Set up", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        return
    }
    val text = when {
        status.lastError != null && status.pending > 0 -> "${status.lastError} ${status.pending} waiting."
        status.pending > 0 -> "Syncing ${status.pending} change${if (status.pending == 1) "" else "s"}…"
        status.lastSyncedAt != null -> "Synced · end-to-end encrypted"
        else -> "Sync is on · end-to-end encrypted"
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            if (status.pending > 0 && status.lastError != null) Icons.Outlined.CloudOff else Icons.Outlined.CloudDone,
            null,
            Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EmptyVault(autofillOn: Boolean?) {
    MomentumSurface(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Outlined.Lock, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
            Text("No passwords yet", style = MaterialTheme.typography.titleMedium)
            Text(
                if (autofillOn == true) {
                    "Sign in to any app and tap Save when Android asks. Or add one with the + button."
                } else {
                    "Add one with the + button, or turn on auto-save above."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun VaultDetailScreen(
    onBack: () -> Unit,
    viewModel: VaultDetailViewModel = hiltViewModel(),
) {
    SecureScreen()
    val context = LocalContext.current
    val unlocked by viewModel.isUnlocked.collectAsStateWithLifecycle()
    val entry by viewModel.entry.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(unlocked) { if (!unlocked) onBack() }
    LifecycleResumeEffect(Unit) { onPauseOrDispose { viewModel.hide() } }
    val current = entry ?: return

    fun reveal() {
        val activity = context.findFragmentActivity() ?: return
        val cipher = viewModel.prepareReveal() ?: return
        showRevealPrompt(activity, cipher, onSuccess = viewModel::onRevealed, onError = viewModel::onAuthError)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        MomentumBackHeader(eyebrow = "", title = "", onBack = onBack)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            EntryAvatar(current.label, size = 56.dp)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(current.label, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    sourceText(current),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        MomentumListCard {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Username", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(current.username.ifBlank { "None" }, style = MaterialTheme.typography.bodyLarge)
                }
                if (current.username.isNotBlank()) {
                    CopyButton(contentDescription = "Copy username", onClick = viewModel::copyUsername)
                }
            }
            MomentumRowDivider(startInset = 16.dp)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Password", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val revealed = state.revealed
                    if (revealed != null) {
                        Text(revealed, style = MaterialTheme.typography.bodyLarge, fontFamily = FontFamily.Monospace)
                    } else {
                        Text("••••••••••••", style = MaterialTheme.typography.bodyLarge, letterSpacing = 2.sp)
                    }
                }
                if (state.revealed != null) {
                    CopyButton(contentDescription = "Copy password", onClick = viewModel::copyPassword)
                }
                Button(
                    onClick = { if (state.revealed != null) viewModel.hide() else reveal() },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.height(40.dp),
                ) {
                    Icon(
                        if (state.revealed != null) Icons.Outlined.VisibilityOff else Icons.Outlined.Face,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        if (state.revealed != null) "Hide" else "Show",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            }
        }
        if (state.revealed != null) {
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                Text(
                    "Verified. The password hides again in ${state.secondsLeft} s.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }
        state.message?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        MomentumListCard {
            InfoRow("Strength") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val color = when (current.strength) {
                        PasswordStrength.WEAK -> MaterialTheme.colorScheme.error
                        PasswordStrength.FAIR -> MaterialTheme.colorScheme.tertiary
                        PasswordStrength.STRONG -> MaterialTheme.colorScheme.primary
                    }
                    Box(Modifier.width(48.dp).height(6.dp).background(color, RoundedCornerShape(3.dp)))
                    Text(current.strength.label, style = MaterialTheme.typography.titleSmall)
                }
            }
            MomentumRowDivider(startInset = 16.dp)
            InfoRow("Saved from") {
                Text(
                    if (current.savedAutomatically) current.source else "Added by you",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            MomentumRowDivider(startInset = 16.dp)
            InfoRow("Last changed") {
                Text(formatDate(current.updatedAt), style = MaterialTheme.typography.bodyMedium)
            }
        }
        OutlinedButton(
            onClick = { confirmDelete = true },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) {
            Text("Delete password", style = MaterialTheme.typography.titleSmall)
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this password?") },
            text = { Text("${current.label} will be removed from Momentum. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.delete(onBack)
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

private fun sourceText(entry: VaultEntry): String = when {
    !entry.savedAutomatically -> "Added by you"
    entry.kind == VaultKind.WEBSITE -> "Saved automatically from the website"
    else -> "Saved automatically from the app"
}

private fun formatDate(millis: Long): String =
    DateTimeFormatter.ofPattern("d MMM yyyy").format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

@Composable
private fun CopyButton(contentDescription: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(44.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
    ) {
        Icon(Icons.Outlined.ContentCopy, contentDescription = contentDescription, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun InfoRow(label: String, value: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        value()
    }
}

@Composable
fun VaultEditorScreen(
    onBack: () -> Unit,
    viewModel: VaultEditorViewModel = hiltViewModel(),
) {
    SecureScreen()
    val unlocked by viewModel.isUnlocked.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showPassword by remember { mutableStateOf(false) }
    LaunchedEffect(unlocked) { if (!unlocked) onBack() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        MomentumBackHeader(eyebrow = "", title = "Add a password", onBack = onBack)
        OutlinedTextField(
            value = state.label,
            onValueChange = viewModel::setLabel,
            label = { Text("App or website") },
            placeholder = { Text("Instagram") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = state.username,
            onValueChange = viewModel::setUsername,
            label = { Text("Username or email") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = state.password,
            onValueChange = viewModel::setPassword,
            label = { Text("Password") },
            singleLine = true,
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = {
                IconButton(onClick = { showPassword = !showPassword }) {
                    Icon(
                        if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = if (showPassword) "Hide password" else "Show password",
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VaultKind.entries.forEach { kind ->
                MomentumChip(label = kind.label, selected = state.kind == kind, onClick = { viewModel.setKind(kind) })
            }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        MomentumPrimaryButton(
            text = if (state.isSaving) "Saving…" else "Save password",
            onClick = { viewModel.save(onBack) },
            enabled = !state.isSaving,
        )
    }
}

@Composable
fun VaultSyncSetupScreen(
    onBack: () -> Unit,
    onOpenAccount: () -> Unit,
    viewModel: VaultSyncSetupViewModel = hiltViewModel(),
) {
    SecureScreen()
    val unlocked by viewModel.isUnlocked.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(unlocked) { if (!unlocked) onBack() }
    LaunchedEffect(state.step) { if (state.step == VaultSyncStep.DONE) onBack() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        MomentumBackHeader(eyebrow = "", title = "Sync passwords", onBack = onBack)
        when (state.step) {
            VaultSyncStep.CHECKING, VaultSyncStep.DONE -> Text(
                "Checking your account…",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            VaultSyncStep.SIGN_IN -> {
                Text(
                    state.error ?: "Sign in to your Momentum account first.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                MomentumPrimaryButton(text = "Go to account", onClick = onOpenAccount)
                TextButton(onClick = viewModel::check) { Text("Try again") }
            }
            VaultSyncStep.CREATE, VaultSyncStep.ENTER, VaultSyncStep.WORKING -> {
                val creating = state.step == VaultSyncStep.CREATE ||
                    (state.step == VaultSyncStep.WORKING && state.confirm.isNotEmpty())
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primaryContainer) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Outlined.Shield, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(
                            if (creating) {
                                "Your passwords are encrypted on this phone with a key only your vault password can unlock. " +
                                    "Momentum's servers can't read them, and we can't reset this password for you."
                            } else {
                                "This account already syncs passwords. Enter the vault password you set on your other phone."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                OutlinedTextField(
                    value = state.password,
                    onValueChange = viewModel::setPassword,
                    label = { Text(if (creating) "New vault password" else "Vault password") },
                    singleLine = true,
                    enabled = state.step != VaultSyncStep.WORKING,
                    visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { show = !show }) {
                            Icon(
                                if (show) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (show) "Hide password" else "Show password",
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (creating) {
                    OutlinedTextField(
                        value = state.confirm,
                        onValueChange = viewModel::setConfirm,
                        label = { Text("Type it again") },
                        singleLine = true,
                        enabled = state.step != VaultSyncStep.WORKING,
                        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "At least 10 characters. Use something you'll remember: you'll need it on a new phone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                MomentumPrimaryButton(
                    text = when {
                        state.step == VaultSyncStep.WORKING -> "Securing your vault…"
                        creating -> "Turn on sync"
                        else -> "Unlock and sync"
                    },
                    onClick = viewModel::submit,
                    enabled = state.step != VaultSyncStep.WORKING,
                )
            }
        }
    }
}

