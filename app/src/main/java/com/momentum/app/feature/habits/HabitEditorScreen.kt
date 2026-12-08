package com.momentum.app.feature.habits

import android.Manifest
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.momentum.app.domain.model.HabitFrequency
import com.momentum.app.domain.model.HabitTrackingType
import com.momentum.app.domain.model.Reminder
import com.momentum.app.core.designsystem.components.MomentumBackHeader
import com.momentum.app.core.designsystem.components.MomentumSurface
import kotlinx.coroutines.flow.collect
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.DayOfWeek
import java.util.Locale
import androidx.compose.ui.unit.sp

@Composable
fun HabitEditorScreen(
    onBack: () -> Unit,
    viewModel: HabitEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val openTimePicker: (Reminder?) -> Unit = { reminder ->
        val initialTime = reminder?.timeMinutes ?: 9 * 60
        TimePickerDialog(
            context,
            { _, hour, minute ->
                val timeMinutes = hour * 60 + minute
                if (reminder == null) {
                    viewModel.addReminder(timeMinutes)
                } else {
                    viewModel.updateReminder(reminder.copy(timeMinutes = timeMinutes))
                }
            },
            initialTime / 60,
            initialTime % 60,
            false,
        ).show()
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            openTimePicker(null)
        } else {
            viewModel.showError("Allow notifications to add a habit reminder.")
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.savedEvents.collect { onBack() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        MomentumBackHeader(
            eyebrow = "HABIT SETUP",
            title = if (state.id == null) "New habit" else "Edit habit",
            onBack = onBack,
        )

        MomentumSurface(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("01 / BASICS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, letterSpacing = 1.2.sp)
                OutlinedTextField(
                    value = state.name,
                    onValueChange = viewModel::updateName,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Habit name") },
                    placeholder = { Text("e.g. Read for 20 minutes") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                )
                OutlinedTextField(
                    value = state.description,
                    onValueChange = viewModel::updateDescription,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Description") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(10.dp),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Category", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                    state.categories.firstOrNull { it.id == state.categoryId }?.let { Text(it.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.categories.forEach { category ->
                        FilterChip(
                            selected = state.categoryId == category.id,
                            onClick = { viewModel.updateCategory(if (state.categoryId == category.id) null else category.id) },
                            label = { Text(category.name) },
                        )
                    }
                }
            }
        }

        MomentumSurface(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("02 / TRACKING", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, letterSpacing = 1.2.sp)
            val types = listOf(
                HabitTrackingType.BOOLEAN to "Done",
                HabitTrackingType.NUMERIC to "Amount",
                HabitTrackingType.DURATION to "Duration",
                HabitTrackingType.COUNT to "Count",
                HabitTrackingType.TIME_BASED to "Time",
            )
            types.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (type, label) ->
                        FilterChip(
                            selected = state.trackingType == type,
                            onClick = { viewModel.updateTrackingType(type) },
                            label = { Text(label) },
                        )
                    }
                }
            }
            }
        }

        if (state.trackingType != HabitTrackingType.BOOLEAN) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = state.targetValue,
                    onValueChange = viewModel::updateTargetValue,
                    modifier = Modifier.weight(1f),
                    label = { Text("Target") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = MaterialTheme.shapes.large,
                )
                OutlinedTextField(
                    value = state.targetUnit,
                    onValueChange = viewModel::updateTargetUnit,
                    modifier = Modifier.weight(1f),
                    label = { Text("Unit") },
                    placeholder = { Text("min, ml, pages") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Frequency", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.frequency == HabitFrequency.DAILY,
                    onClick = { viewModel.updateFrequency(HabitFrequency.DAILY) },
                    label = { Text("Daily") },
                )
                FilterChip(
                    selected = state.frequency == HabitFrequency.WEEKLY,
                    onClick = { viewModel.updateFrequency(HabitFrequency.WEEKLY) },
                    label = { Text("Weekly") },
                )
            }
            if (state.frequency == HabitFrequency.WEEKLY) {
                OutlinedTextField(
                    value = state.targetCountPerWeek,
                    onValueChange = viewModel::updateTargetCountPerWeek,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Times per week") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                )
            }
            Text(
                "Choose days, or leave every day selected.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            DaySelector(
                mask = state.scheduleDaysMask,
                onToggle = viewModel::toggleScheduleDay,
                isDefaultEveryDay = state.scheduleDaysMask == 0,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Rest days", style = MaterialTheme.typography.titleMedium)
            DaySelector(mask = state.restDaysMask, onToggle = viewModel::toggleRestDay)
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Reminders", style = MaterialTheme.typography.titleMedium)
            Text(
                "Reminders follow this habit's scheduled days and time zone.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.reminders.forEach { reminder ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            LocalTime.of(reminder.timeMinutes / 60, reminder.timeMinutes % 60)
                                .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            if (reminder.daysOfWeekMask == 0) "Habit days" else "Custom weekdays",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { openTimePicker(reminder) }) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Edit reminder time")
                    }
                    Switch(
                        checked = reminder.enabled,
                        onCheckedChange = { viewModel.updateReminder(reminder.copy(enabled = it)) },
                    )
                    IconButton(onClick = { viewModel.removeReminder(reminder.id) }) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete reminder")
                    }
                }
            }
            Button(
                onClick = {
                    if (
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                        PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        openTimePicker(null)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape,
            ) {
                Text("Add reminder")
            }
        }

        state.error?.let { error ->
            Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        Button(
            onClick = viewModel::save,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            enabled = !state.isSaving,
            shape = CircleShape,
        ) {
            if (state.isSaving) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(0.35f),
                    color = MaterialTheme.colorScheme.onPrimary,
                    trackColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.24f),
                )
            } else {
                Text(if (state.id == null) "Create habit" else "Save changes")
            }
        }
        TextButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Cancel")
        }
    }
}

@Composable
private fun DaySelector(
    mask: Int,
    onToggle: (Int) -> Unit,
    isDefaultEveryDay: Boolean = false,
) {
    val days = listOf(
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
        DayOfWeek.SATURDAY,
        DayOfWeek.SUNDAY,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        days.forEachIndexed { index, day ->
            val selected = (mask and (1 shl index) != 0) || (isDefaultEveryDay && mask == 0)
            FilterChip(
                selected = selected,
                onClick = { onToggle(index) },
                label = {
                    Text(day.getDisplayName(java.time.format.TextStyle.NARROW, Locale.getDefault()))
                },
            )
        }
    }
}
