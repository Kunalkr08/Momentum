package com.momentum.app.feature.alarms

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.AlarmOff
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.momentum.app.core.designsystem.components.MomentumBackHeader
import com.momentum.app.core.designsystem.components.MomentumRowDivider
import com.momentum.app.core.designsystem.components.SectionHeader
import com.momentum.app.core.alarm.AlarmPermissionState
import com.momentum.app.core.alarm.AlarmPermissions
import com.momentum.app.domain.alarm.AlarmFormatter
import com.momentum.app.domain.model.Alarm
import java.time.LocalDate

@Composable
fun AlarmsScreen(
    onBack: () -> Unit,
    onCreate: () -> Unit,
    onEdit: (String) -> Unit,
    viewModel: AlarmsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var permissions by remember { mutableStateOf(AlarmPermissions.state(context)) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permissions = AlarmPermissions.state(context)
    }
    LifecycleResumeEffect(Unit) {
        permissions = AlarmPermissions.state(context)
        viewModel.refresh()
        onPauseOrDispose { }
    }
    fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && AlarmPermissions.needsNotificationRuntimePermission(context)) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            context.openSettings(AlarmPermissions.notificationSettingsIntent(context))
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            item {
                MomentumBackHeader(eyebrow = "", title = "Alarms", onBack = onBack)
                if (state.rows.isNotEmpty()) {
                    Text(
                        "${state.activeCount} on · ${state.pausedCount} off",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 56.dp, top = 2.dp),
                    )
                }
            }
            if (!permissions.allGranted && (state.rows.isNotEmpty() || !permissions.notificationsAllowed)) {
                item {
                    PermissionCard(
                        permissions = permissions,
                        onNotifications = ::requestNotifications,
                        onExactAlarms = { context.openSettings(AlarmPermissions.exactAlarmSettingsIntent(context)) },
                        onFullScreen = { context.openSettings(AlarmPermissions.fullScreenSettingsIntent(context)) },
                        modifier = Modifier.padding(top = 20.dp),
                    )
                }
            }
            state.next?.let { next ->
                item { NextAlarmCard(next, Modifier.padding(top = 20.dp)) }
            }
            state.error?.let { error ->
                item {
                    Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 16.dp).clickable { viewModel.clearError() })
                }
            }
            if (!state.isLoading && state.rows.isEmpty()) {
                item { EmptyAlarms(Modifier.padding(top = 32.dp)) }
            }
            if (state.rows.isNotEmpty()) {
                item { SectionHeader(title = "All alarms", modifier = Modifier.padding(top = 24.dp, bottom = 8.dp)) }
                itemsIndexed(state.rows, key = { _, row -> row.alarm.id }) { index, row ->
                    val shape = when {
                        state.rows.size == 1 -> RoundedCornerShape(20.dp)
                        index == 0 -> RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                        index == state.rows.lastIndex -> RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp)
                        else -> RoundedCornerShape(0.dp)
                    }
                    Surface(shape = shape, color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                        Column {
                            AlarmRowItem(
                                row = row,
                                onClick = { onEdit(row.alarm.id) },
                                onToggle = { enabled ->
                                    if (enabled && AlarmPermissions.needsNotificationRuntimePermission(context)) requestNotifications()
                                    viewModel.setEnabled(row.alarm, enabled)
                                },
                            )
                            if (index != state.rows.lastIndex) MomentumRowDivider(startInset = 16.dp)
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = {
                if (AlarmPermissions.needsNotificationRuntimePermission(context)) requestNotifications()
                onCreate()
            },
            icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
            text = { Text("New alarm", fontWeight = FontWeight.SemiBold) },
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 28.dp),
        )
    }
}

@Composable
private fun NextAlarmCard(next: NextAlarm, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val (digits, period) = AlarmFormatter.clockParts(next.at.toLocalTime())
    Surface(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = colors.primary) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Alarm, contentDescription = null, tint = colors.onPrimary.copy(alpha = 0.85f), modifier = Modifier.size(16.dp))
                Text("Next alarm · ${next.countdown}", style = MaterialTheme.typography.bodyMedium, color = colors.onPrimary.copy(alpha = 0.85f))
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(digits, fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp, color = colors.onPrimary)
                Text(period, modifier = Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.titleMedium, color = colors.onPrimary)
                Spacer(Modifier.weight(1f))
                Text(
                    AlarmFormatter.dayAndDate(next.at.toLocalDate(), LocalDate.now(next.at.zone)),
                    modifier = Modifier.padding(bottom = 6.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.onPrimary.copy(alpha = 0.85f),
                )
            }
            Text(
                next.row.alarm.label.ifBlank { "Alarm" },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                color = colors.onPrimary,
            )
        }
    }
}

@Composable
private fun AlarmRowItem(row: AlarmRow, onClick: () -> Unit, onToggle: (Boolean) -> Unit) {
    val alarm: Alarm = row.alarm
    val colors = MaterialTheme.colorScheme
    val content = if (alarm.enabled) colors.onSurface else colors.onSurfaceVariant
    val (digits, period) = AlarmFormatter.clockParts(alarm.time)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(digits, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold, color = content)
                Text(period, modifier = Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.labelLarge, color = content)
            }
            Text(alarm.label.ifBlank { "Alarm" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = content)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (alarm.enabled) {
                    Icon(Icons.Outlined.Repeat, contentDescription = null, tint = colors.primary, modifier = Modifier.size(14.dp))
                }
                Text(
                    row.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (alarm.enabled) colors.primary else colors.onSurfaceVariant,
                )
            }
        }
        Switch(
            checked = alarm.enabled,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(checkedTrackColor = colors.primary, checkedThumbColor = colors.onPrimary),
            modifier = Modifier.semantics {
                contentDescription = alarm.label.ifBlank { "Alarm" } + " at " + AlarmFormatter.clock(alarm.time)
            },
        )
    }
}

@Composable
private fun EmptyAlarms(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier.size(64.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.AlarmOff, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(4.dp))
        Text("No alarms yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
            "Schedule one for a date, every week, the 1st of every month or any repeat you like — with a note that shows when it rings.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun PermissionCard(
    permissions: AlarmPermissionState,
    onNotifications: () -> Unit,
    onExactAlarms: () -> Unit,
    onFullScreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = colors.secondaryContainer) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = colors.onSecondaryContainer, modifier = Modifier.size(18.dp))
                Text("Let alarms ring on time", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.onSecondaryContainer)
            }
            if (!permissions.notificationsAllowed) {
                PermissionLine("Notifications are off, so alarms can't show or ring.", "Allow", onNotifications)
            }
            if (!permissions.exactAlarmsAllowed) {
                PermissionLine("Exact alarms are off, so alarms may ring late.", "Open settings", onExactAlarms)
            }
            if (!permissions.fullScreenAllowed) {
                PermissionLine("Full-screen alarms are off, so a ringing alarm shows only as a notification.", "Open settings", onFullScreen)
            }
        }
    }
}

@Composable
private fun PermissionLine(text: String, action: String, onClick: () -> Unit) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.12f))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Text(
                text,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            TextButton(onClick = onClick) { Text(action) }
        }
    }
}

internal fun Context.openSettings(intent: Intent) {
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        startActivity(
            Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
