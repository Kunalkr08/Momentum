package com.momentum.app.feature.alarms

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.momentum.app.domain.alarm.AlarmFormatter
import com.momentum.app.domain.model.Alarm
import com.momentum.app.domain.model.AlarmRecurrence
import com.momentum.app.domain.model.WeekOrdinal
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun AlarmEditorScreen(
    onClose: () -> Unit,
    viewModel: AlarmEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.savedEvents.collect { onClose() } }
    LaunchedEffect(state.notFound) { if (state.notFound) onClose() }
    val draft = state.draft ?: return
    AlarmEditorContent(
        state = state,
        draft = draft,
        onClose = onClose,
        onUpdate = viewModel::update,
        onTime = viewModel::setTime,
        onOnceDate = viewModel::setOnceDate,
        onSave = viewModel::save,
        onDelete = viewModel::delete,
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun AlarmEditorContent(
    state: AlarmEditorState,
    draft: AlarmDraft,
    onClose: () -> Unit,
    onUpdate: ((AlarmDraft) -> AlarmDraft) -> Unit,
    onTime: (Int, Int) -> Unit,
    onOnceDate: (LocalDate) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var showTimePicker by remember { mutableStateOf(false) }
    var dateTarget by remember { mutableStateOf<DateTarget?>(null) }
    var showCustomSheet by remember { mutableStateOf(false) }
    var showSnooze by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RoundIconButton(Icons.Outlined.Close, "Close", onClose)
            Text(
                if (state.isNew) "New alarm" else "Edit alarm",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            if (!state.isNew) {
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete alarm", tint = colors.onSurfaceVariant)
                }
            }
        }

        TimeCard(draft, state.firstRing, onPickTime = { showTimePicker = true }, onTime = onTime)

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Alarm name", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            OutlinedTextField(
                value = draft.label,
                onValueChange = { value -> onUpdate { it.copy(label = value.take(Alarm.MAX_LABEL_LENGTH)) } },
                placeholder = { Text("e.g. Pay rent & bills") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTitle("Repeat")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RepeatKind.entries.forEach { kind ->
                    val selected = draft.repeatKind == kind
                    FilterChip(
                        selected = selected,
                        onClick = {
                            if (kind == RepeatKind.CUSTOM) showCustomSheet = true else onUpdate { it.copy(repeatKind = kind) }
                        },
                        label = { Text(kind.label, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium) },
                        leadingIcon = if (selected) {
                            { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else {
                            null
                        },
                        shape = RoundedCornerShape(20.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = colors.surface,
                            selectedContainerColor = colors.primary,
                            selectedLabelColor = colors.onPrimary,
                            selectedLeadingIconColor = colors.onPrimary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = colors.outlineVariant,
                            selectedBorderColor = colors.primary,
                        ),
                        modifier = Modifier.height(40.dp),
                    )
                }
            }
            RepeatPanel(
                draft = draft,
                summary = state.summary,
                onUpdate = onUpdate,
                onPickDate = { dateTarget = it },
                onEditCustom = { showCustomSheet = true },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle("Description")
            Text(
                "Shown on the screen when this alarm rings.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            OutlinedTextField(
                value = draft.description,
                onValueChange = { value -> onUpdate { it.copy(description = value.take(Alarm.MAX_DESCRIPTION_LENGTH)) } },
                placeholder = { Text("What should you do when it rings?") },
                minLines = 3,
                maxLines = 8,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "${draft.description.length} / ${Alarm.MAX_DESCRIPTION_LENGTH}",
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.End,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
            )
        }

        Surface(shape = AlarmCardShape, color = colors.surface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                SettingRow("Next rings", state.upcoming.ifEmpty { "—" }, onClick = null)
                RowDivider()
                SoundRow(draft.sound) { sound -> onUpdate { it.copy(sound = sound) } }
                RowDivider()
                SettingRow("Snooze", "${draft.snoozeMinutes} min", onClick = { showSnooze = true })
                RowDivider()
                SettingRow(
                    "Remind me a day before",
                    "",
                    onClick = { onUpdate { it.copy(remindDayBefore = !it.remindDayBefore) } },
                    trailing = {
                        Switch(
                            checked = draft.remindDayBefore,
                            onCheckedChange = { checked -> onUpdate { it.copy(remindDayBefore = checked) } },
                            colors = SwitchDefaults.colors(checkedTrackColor = colors.primary, checkedThumbColor = colors.onPrimary),
                        )
                    },
                )
            }
        }

        if (state.showErrors) {
            state.errors.forEach { error ->
                Text(error, style = MaterialTheme.typography.bodyMedium, color = colors.error)
            }
        }

        Spacer(Modifier.height(4.dp))
        Button(
            onClick = onSave,
            enabled = !state.isSaving,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
        ) {
            Text(if (state.isNew) "Save alarm" else "Save changes", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }

    if (showTimePicker) {
        TimePickerDialog(draft.hour, draft.minute, onDismiss = { showTimePicker = false }) { hour, minute ->
            onTime(hour, minute)
            showTimePicker = false
        }
    }
    dateTarget?.let { target ->
        val initial = when (target) {
            DateTarget.ONCE -> draft.onceDate
            DateTarget.YEARLY -> LocalDate.of(LocalDate.now().year, draft.yearlyMonth, 1)
                .let { it.withDayOfMonth(draft.yearlyDay.coerceAtMost(it.lengthOfMonth())) }
        }
        AlarmDatePickerDialog(
            initial = initial,
            futureOnly = target == DateTarget.ONCE,
            onDismiss = { dateTarget = null },
        ) { date ->
            when (target) {
                DateTarget.ONCE -> onOnceDate(date)
                DateTarget.YEARLY -> onUpdate { it.copy(yearlyMonth = date.month, yearlyDay = date.dayOfMonth) }
            }
            dateTarget = null
        }
    }
    if (showCustomSheet) {
        CustomRepeatSheet(
            initialCustom = draft.custom,
            initialEnd = draft.endRule,
            time = draft.time,
            onDismiss = { showCustomSheet = false },
            onDone = { custom, end ->
                onUpdate { it.copy(repeatKind = RepeatKind.CUSTOM, custom = custom, endRule = end) }
                showCustomSheet = false
            },
        )
    }
    if (showSnooze) {
        SnoozeDialog(draft.snoozeMinutes, onDismiss = { showSnooze = false }) { minutes ->
            onUpdate { it.copy(snoozeMinutes = minutes) }
            showSnooze = false
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this alarm?") },
            text = { Text("It won't ring again. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Delete", color = colors.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

private enum class DateTarget { ONCE, YEARLY }

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
)

@Composable
private fun TimeCard(draft: AlarmDraft, firstRing: String?, onPickTime: () -> Unit, onTime: (Int, Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val hour12 = (draft.hour % 12).let { if (it == 0) 12 else it }
    val isAm = draft.hour < 12
    AlarmCard(contentPadding = 20.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            TimeTile(hour12.toString().padStart(2, '0'), "Hour, $hour12", highlighted = true, onClick = onPickTime)
            Text(":", modifier = Modifier.padding(horizontal = 6.dp), fontSize = 48.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurfaceVariant)
            TimeTile(draft.minute.toString().padStart(2, '0'), "Minutes, ${draft.minute}", highlighted = false, onClick = onPickTime)
            Column(modifier = Modifier.padding(start = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PeriodButton("AM", selected = isAm) { if (!isAm) onTime(draft.hour - 12, draft.minute) }
                PeriodButton("PM", selected = !isAm) { if (isAm) onTime(draft.hour + 12, draft.minute) }
            }
        }
        Text(
            firstRing ?: "Won't ring with these settings",
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall,
            color = if (firstRing == null) colors.error else colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun TimeTile(text: String, description: String, highlighted: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (highlighted) colors.primaryContainer else colors.surfaceContainerHigh,
        modifier = Modifier.semantics { contentDescription = "$description. Change time" },
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            fontSize = 56.sp,
            lineHeight = 64.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-1).sp,
            color = if (highlighted) colors.onPrimaryContainer else colors.onSurface,
        )
    }
}

@Composable
private fun PeriodButton(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) colors.primary else colors.surface,
        border = if (selected) null else BorderStroke(1.dp, colors.outlineVariant),
        modifier = Modifier.width(48.dp).height(36.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RepeatPanel(
    draft: AlarmDraft,
    summary: String,
    onUpdate: ((AlarmDraft) -> AlarmDraft) -> Unit,
    onPickDate: (DateTarget) -> Unit,
    onEditCustom: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    AlarmCard {
        when (draft.repeatKind) {
            RepeatKind.ONCE -> DateField("Date", AlarmFormatter.dayAndDateWithYear(draft.onceDate)) { onPickDate(DateTarget.ONCE) }
            RepeatKind.DAILY -> Unit
            RepeatKind.WEEKLY -> {
                Text("Pick the days", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                WeekdayToggles(draft.weeklyDays, onToggle = { day ->
                    onUpdate { it.copy(weeklyDays = it.weeklyDays.toggle(day)) }
                })
            }
            RepeatKind.MONTHLY -> MonthlyPicker(draft.monthly) { choice -> onUpdate { it.copy(monthly = choice) } }
            RepeatKind.YEARLY -> DateField("Every year on", "${draft.yearlyDay} ${AlarmFormatter.monthName(draft.yearlyMonth)}") {
                onPickDate(DateTarget.YEARLY)
            }
            RepeatKind.CUSTOM -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    AlarmFormatter.ruleSummary(draft.rule(LocalDate.now())),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                )
                TextButton(onClick = onEditCustom) { Text("Edit") }
            }
        }
        InfoLine(if (draft.repeatKind == RepeatKind.CUSTOM) Icons.Outlined.Repeat else Icons.Outlined.Info, summary)
    }
}

@Composable
private fun DateField(label: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
    }
}

/** "On a date" day grid (1–31 + Last day) or "On a weekday" (first…last + weekday). */
@Composable
internal fun MonthlyPicker(choice: MonthlyChoice, onChange: (MonthlyChoice) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Segmented(
        options = listOf(MonthlyMode.ON_DATE to "On a date", MonthlyMode.ON_WEEKDAY to "On a weekday"),
        selected = choice.mode,
        onSelect = { onChange(choice.copy(mode = it)) },
    )
    when (choice.mode) {
        MonthlyMode.ON_DATE -> {
            Text("Pick the day of the month", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..31).chunked(7).forEach { week ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        week.forEach { day ->
                            DayCell(day, selected = choice.day == day, modifier = Modifier.weight(1f)) {
                                onChange(choice.copy(day = day))
                            }
                        }
                        if (week.size < 7) {
                            val lastSelected = choice.day == AlarmRecurrence.Monthly.LAST_DAY
                            Surface(
                                onClick = { onChange(choice.copy(day = AlarmRecurrence.Monthly.LAST_DAY)) },
                                shape = RoundedCornerShape(20.dp),
                                color = if (lastSelected) colors.primary else colors.surface,
                                border = if (lastSelected) null else BorderStroke(1.dp, colors.outlineVariant),
                                modifier = Modifier.weight((7 - week.size).toFloat()).height(40.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        "Last day",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (lastSelected) colors.onPrimary else colors.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (choice.day in 29..31) {
                Text(
                    "In shorter months it rings on the last day.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        MonthlyMode.ON_WEEKDAY -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DropdownField(
                value = choice.ordinal,
                options = WeekOrdinal.entries,
                label = { AlarmFormatter.ordinalName(it).replaceFirstChar(Char::uppercase) },
                onSelect = { onChange(choice.copy(ordinal = it)) },
                contentDescription = "Week of the month",
                modifier = Modifier.weight(1f),
            )
            DropdownField(
                value = choice.weekday,
                options = DayOfWeek.entries,
                label = AlarmFormatter::dayName,
                onSelect = { onChange(choice.copy(weekday = it)) },
                contentDescription = "Day of the week",
                modifier = Modifier.weight(1.3f),
            )
        }
    }
}

@Composable
private fun DayCell(day: Int, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(modifier = modifier.height(40.dp), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(if (selected) colors.primary else colors.surface, CircleShape)
                .clickable(role = Role.RadioButton, onClick = onClick)
                .semantics { contentDescription = "Day $day" + if (selected) ", selected" else "" },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                day.toString(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) colors.onPrimary else colors.onSurface,
            )
        }
    }
}

@Composable
private fun SoundRow(sound: String, onPicked: (String) -> Unit) {
    val context = LocalContext.current
    val title = remember(sound) {
        if (sound.isBlank()) {
            "Default alarm"
        } else {
            try {
                RingtoneManager.getRingtone(context, sound.toUri())?.getTitle(context) ?: "Custom sound"
            } catch (_: Exception) {
                "Custom sound"
            }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val uri = result.data?.let {
            IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
        }
        onPicked(if (uri == null || uri == Settings.System.DEFAULT_ALARM_ALERT_URI) "" else uri.toString())
    }
    SettingRow("Sound", title, onClick = {
        val existing = if (sound.isBlank()) Settings.System.DEFAULT_ALARM_ALERT_URI else sound.toUri()
        picker.launch(
            Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Alarm sound")
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Settings.System.DEFAULT_ALARM_ALERT_URI)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existing),
        )
    })
}

@Composable
private fun SnoozeDialog(current: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Snooze length") },
        text = {
            Column {
                listOf(5, 10, 15, 20, 30).forEach { minutes ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.RadioButton) { onPick(minutes) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = current == minutes, onClick = { onPick(minutes) })
                        Text("$minutes minutes", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerDialog(hour: Int, minute: Int, onDismiss: () -> Unit, onConfirm: (Int, Int) -> Unit) {
    val pickerState = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = false)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Alarm time") },
        text = {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TimePicker(
                    state = pickerState,
                    colors = TimePickerDefaults.colors(
                        periodSelectorSelectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        periodSelectorSelectedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        periodSelectorUnselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        periodSelectorBorderColor = MaterialTheme.colorScheme.outline,
                    ),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(pickerState.hour, pickerState.minute) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AlarmDatePickerDialog(
    initial: LocalDate,
    futureOnly: Boolean,
    onDismiss: () -> Unit,
    onPick: (LocalDate) -> Unit,
) {
    val today = LocalDate.now()
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                !futureOnly || !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isBefore(today)
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                pickerState.selectedDateMillis?.let {
                    onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                } ?: onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        DatePicker(state = pickerState)
    }
}

internal fun Set<DayOfWeek>.toggle(day: DayOfWeek): Set<DayOfWeek> = if (day in this) this - day else this + day
