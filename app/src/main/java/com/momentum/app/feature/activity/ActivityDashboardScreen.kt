package com.momentum.app.feature.activity

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.momentum.app.domain.model.ActivityHealthPermissions
import com.momentum.app.domain.model.HealthConnectAvailability
import com.momentum.app.domain.model.PreferredActivitySource
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

@Composable
fun ActivityDashboardScreen(
    onBack: () -> Unit,
    viewModel: ActivityViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    var pendingBackgroundSyncPermission by remember { mutableStateOf(false) }
    var showGoalDialog by remember { mutableStateOf(false) }
    var goalText by remember { mutableStateOf("") }
    var goalError by remember { mutableStateOf<String?>(null) }
    var selectedTrend by remember { mutableStateOf(TrendPeriod.WEEK) }

    val healthPermissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) { grantedPermissions ->
        viewModel.onPermissionChanged()
        if (pendingBackgroundSyncPermission) {
            pendingBackgroundSyncPermission = false
            if (ActivityHealthPermissions.READ_STEPS in grantedPermissions &&
                ActivityHealthPermissions.READ_IN_BACKGROUND in grantedPermissions
            ) {
                viewModel.setAutomaticSyncEnabled(true)
            }
        }
    }
    val recognitionPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { viewModel.onPermissionChanged() }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onScreenResumed()
    }
    Scaffold(
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                }
                Text(
                    "Activity",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                )
                IconButton(
                    onClick = viewModel::refresh,
                    enabled = !state.isRefreshing,
                ) {
                    if (state.isRefreshing) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh activity")
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { insets ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Text(
                    state.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            item { StepsHeroCard(state) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActivityMetricCard(
                        title = "Distance",
                        value = "%.2f km".format((state.activity?.distanceMeters ?: 0.0) / 1000.0),
                        supporting = "Estimate",
                        modifier = Modifier.weight(1f),
                    )
                    ActivityMetricCard(
                        title = "Calories",
                        value = "%.0f kcal".format(state.activity?.estimatedCalories ?: 0.0),
                        supporting = "Estimate",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActivityMetricCard(
                        title = "Active time",
                        value = "${state.activity?.activeMinutes ?: 0} min",
                        supporting = "Estimated from steps",
                        modifier = Modifier.weight(1f),
                    )
                    ActivityMetricCard(
                        title = "Daily average",
                        value = state.averageSteps.formatSteps(),
                        supporting = "On tracked days",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            item { HourlyActivitySection(state) }
            item {
                TrendSection(
                    state = state,
                    selected = selectedTrend,
                    onSelect = { selectedTrend = it },
                )
            }
            item { PersonalRecordCard(state) }
            item {
                PermissionStatusCard(
                    state = state,
                    onRequestHealthConnect = {
                        healthPermissionLauncher.launch(setOf(ActivityHealthPermissions.READ_STEPS))
                    },
                    onInstallHealthConnect = {
                        val marketIntent = Intent(
                            Intent.ACTION_VIEW,
                            "market://details?id=com.google.android.apps.healthdata".toUri(),
                        )
                        val browserIntent = Intent(
                            Intent.ACTION_VIEW,
                            "https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata".toUri(),
                        )
                        when {
                            marketIntent.resolveActivity(context.packageManager) != null ->
                                context.startActivity(marketIntent)
                            browserIntent.resolveActivity(context.packageManager) != null ->
                                context.startActivity(browserIntent)
                            else -> Toast.makeText(
                                context,
                                "No app is available to install Health Connect.",
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    onRequestActivityRecognition = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                            ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.ACTIVITY_RECOGNITION,
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {
                            recognitionPermissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                        } else {
                            viewModel.onPermissionChanged()
                        }
                    },
                )
            }
            item {
                ActivitySettingsCard(
                    state = state,
                    onSetGoal = {
                        goalText = state.settings.dailyStepGoal.toString()
                        goalError = null
                        showGoalDialog = true
                    },
                    onSelectSource = viewModel::updatePreferredSource,
                    onSetAutomaticSync = { enabled ->
                        if (!enabled) {
                            viewModel.setAutomaticSyncEnabled(false)
                        } else {
                            val capabilities = state.capabilities
                            if (capabilities?.healthConnectBackgroundReadAvailable != true) {
                                return@ActivitySettingsCard
                            }
                            if (capabilities.canReadHealthConnectSteps &&
                                capabilities.canReadHealthConnectInBackground
                            ) {
                                viewModel.setAutomaticSyncEnabled(true)
                            } else {
                                pendingBackgroundSyncPermission = true
                                healthPermissionLauncher.launch(
                                    buildSet {
                                        add(ActivityHealthPermissions.READ_STEPS)
                                        add(ActivityHealthPermissions.READ_IN_BACKGROUND)
                                    },
                                )
                            }
                        }
                    },
                )
            }
            item {
                Text(
                    "Health data is read from Health Connect when available. The phone sensor is used only as a fallback, never added to Health Connect totals, and is collected only while Momentum is open. If Health Connect is unavailable, steps before the first sensor reading of a day may be missed. Android may delay background sync; step updates are not guaranteed in real time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            state.error?.let { message ->
                item {
                    Text(
                        message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
    if (showGoalDialog) {
        AlertDialog(
            onDismissRequest = { showGoalDialog = false },
            title = { Text("Daily step goal") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Choose a goal from 100 to 100,000 steps.")
                    OutlinedTextField(
                        value = goalText,
                        onValueChange = { input ->
                            goalText = input.filter(Char::isDigit).take(6)
                            goalError = null
                        },
                        label = { Text("Steps per day") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = goalError != null,
                    )
                    goalError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val goal = goalText.toIntOrNull()
                    if (goal == null || goal !in 100..100_000) {
                        goalError = "Enter a goal between 100 and 100,000."
                    } else {
                        viewModel.updateStepGoal(goal)
                        showGoalDialog = false
                    }
                }) { Text("Save goal") }
            },
            dismissButton = {
                TextButton(onClick = { showGoalDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun StepsHeroCard(state: ActivityDashboardUiState) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "STEPS TODAY",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    state.stepCount.formatSteps(),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    "of ${state.stepGoal.formatSteps()} steps",
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(12.dp))
                state.activity?.let {
                    Text(
                        "Synced ${it.lastSyncedAt.atZone(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a"))}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                } ?: Text(
                    "No step data synced yet",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Box(
                modifier = Modifier.size(112.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    progress = { state.progress },
                    modifier = Modifier.fillMaxSize(),
                    strokeWidth = 8.dp,
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f),
                )
                Text(
                    "${(state.progress * 100).roundToInt()}%",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

@Composable
private fun ActivityMetricCard(
    title: String,
    value: String,
    supporting: String,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge)
            Text(supporting, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun HourlyActivitySection(state: ActivityDashboardUiState) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp)) {
            Text("Activity by hour", style = MaterialTheme.typography.titleMedium)
            Text(
                "Tracked step totals grouped by hour",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.hourlyActivity.isEmpty()) {
                Text(
                    "Hourly activity will appear after Health Connect syncs today's step records.",
                    modifier = Modifier.padding(top = 18.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                StepsBarChart(state.hourlyActivity.toHourlyChartValues(), Modifier.padding(top = 12.dp))
                ChartLabels(state.hourlyActivity.takeIf { it.size <= 8 }
                    ?.map { it.hourStart.atZone(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("ha")) }
                    .orEmpty())
            }
        }
    }
}

private enum class TrendPeriod { WEEK, MONTH }

@Composable
private fun TrendSection(
    state: ActivityDashboardUiState,
    selected: TrendPeriod,
    onSelect: (TrendPeriod) -> Unit,
) {
    val activities = if (selected == TrendPeriod.WEEK) state.week else state.month
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Step trends", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = selected == TrendPeriod.WEEK,
                        onClick = { onSelect(TrendPeriod.WEEK) },
                        label = { Text("Week") },
                    )
                    FilterChip(
                        selected = selected == TrendPeriod.MONTH,
                        onClick = { onSelect(TrendPeriod.MONTH) },
                        label = { Text("Month") },
                    )
                }
            }
            if (activities.isEmpty()) {
                Text(
                    "Trend data will appear as steps are synced.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                StepsBarChart(activities.toDailyChartValues())
                val labels = if (selected == TrendPeriod.WEEK) {
                    activities.map { it.date.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, java.util.Locale.getDefault()) }
                } else {
                    activities.filterIndexed { index, _ ->
                        index == 0 || index == activities.lastIndex || index % 5 == 0
                    }.map { it.date.dayOfMonth.toString() }
                }
                ChartLabels(labels)
                Text(
                    "${activities.size} tracked ${if (activities.size == 1) "day" else "days"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PersonalRecordCard(state: ActivityDashboardUiState) {
    val record = state.personalRecord
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Personal step record", style = MaterialTheme.typography.titleMedium)
            if (record == null) {
                Text(
                    "Your best tracked day will appear here.",
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            } else {
                Text(
                    "${record.totalSteps.formatSteps()} steps",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                    record.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

@Composable
private fun PermissionStatusCard(
    state: ActivityDashboardUiState,
    onRequestHealthConnect: () -> Unit,
    onInstallHealthConnect: () -> Unit,
    onRequestActivityRecognition: () -> Unit,
) {
    val capabilities = state.capabilities
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Automatic tracking", style = MaterialTheme.typography.titleMedium)
            Text(
                "Momentum reads step totals from Health Connect, with the phone's step counter as a fallback. You can disconnect either source at any time.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            when {
                capabilities == null -> CircularProgressIndicator(Modifier.size(22.dp))
                capabilities.healthConnectAvailability != HealthConnectAvailability.AVAILABLE -> {
                    Text(
                        if (capabilities.healthConnectAvailability == HealthConnectAvailability.UPDATE_REQUIRED) {
                            "Health Connect needs an update."
                        } else {
                            "Health Connect is not available on this device."
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(onClick = onInstallHealthConnect) { Text("Get Health Connect") }
                }
                capabilities.canReadHealthConnectSteps -> {
                    Text("Health Connect connected", color = MaterialTheme.colorScheme.primary)
                    TextButton(onClick = onRequestHealthConnect) { Text("Reconnect or review access") }
                }
                else -> Button(onClick = onRequestHealthConnect) {
                    Text("Connect Health Connect")
                }
            }
            when {
                capabilities == null -> Unit
                !capabilities.hasStepCounterSensor -> Text(
                    "This device has no step counter sensor. Health Connect can still provide step totals.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                !capabilities.hasActivityRecognitionPermission -> Button(
                    onClick = onRequestActivityRecognition,
                ) { Text("Allow physical activity access") }
                else -> Text(
                    "Phone step counter ready",
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun ActivitySettingsCard(
    state: ActivityDashboardUiState,
    onSetGoal: () -> Unit,
    onSelectSource: (PreferredActivitySource) -> Unit,
    onSetAutomaticSync: (Boolean) -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Activity settings", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Daily step goal", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "${state.settings.dailyStepGoal.formatSteps()} steps",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onSetGoal) { Text("Change") }
            }
            Text("Preferred data source", style = MaterialTheme.typography.bodyLarge)
            PreferredActivitySource.entries.forEach { source ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = state.settings.preferredDataSource == source,
                        onClick = { onSelectSource(source) },
                    )
                    Text(
                        when (source) {
                            PreferredActivitySource.AUTOMATIC -> "Automatic (Health Connect first)"
                            PreferredActivitySource.HEALTH_CONNECT -> "Health Connect"
                            PreferredActivitySource.PHONE_SENSOR -> "Phone sensor"
                        },
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Periodic background sync", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Android may defer updates; this is not real-time.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = state.settings.automaticSyncEnabled,
                    onCheckedChange = onSetAutomaticSync,
                    enabled = state.capabilities?.healthConnectBackgroundReadAvailable == true ||
                        state.settings.automaticSyncEnabled,
                )
            }
            if (state.capabilities?.healthConnectBackgroundReadAvailable == false) {
                Text(
                    "Background health reads are not supported by this Health Connect provider. App-open refresh remains available.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
