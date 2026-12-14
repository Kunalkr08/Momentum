package com.momentum.app.feature.alarms

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.momentum.app.domain.alarm.AlarmFormatter
import com.momentum.app.domain.alarm.RecurrenceCalculator
import com.momentum.app.domain.model.AlarmEndRule
import com.momentum.app.domain.model.AlarmRule
import com.momentum.app.domain.model.RepeatUnit
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

private enum class EndChoice { NEVER, ON_DATE, AFTER_COUNT }

/** "Every N days/weeks/months/years", what day, and when it ends. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CustomRepeatSheet(
    initialCustom: CustomRepeat,
    initialEnd: AlarmEndRule,
    time: LocalTime,
    onDismiss: () -> Unit,
    onDone: (CustomRepeat, AlarmEndRule) -> Unit,
) {
    val today = remember { LocalDate.now() }
    var custom by remember { mutableStateOf(initialCustom) }
    var endChoice by remember {
        mutableStateOf(
            when (initialEnd) {
                AlarmEndRule.Never -> EndChoice.NEVER
                is AlarmEndRule.OnDate -> EndChoice.ON_DATE
                is AlarmEndRule.AfterCount -> EndChoice.AFTER_COUNT
            },
        )
    }
    var endDate by remember { mutableStateOf((initialEnd as? AlarmEndRule.OnDate)?.date ?: today.plusMonths(6)) }
    var endCount by remember { mutableIntStateOf((initialEnd as? AlarmEndRule.AfterCount)?.count ?: 12) }
    var pickEndDate by remember { mutableStateOf(false) }
    val endRule = when (endChoice) {
        EndChoice.NEVER -> AlarmEndRule.Never
        EndChoice.ON_DATE -> AlarmEndRule.OnDate(endDate)
        EndChoice.AFTER_COUNT -> AlarmEndRule.AfterCount(endCount)
    }
    val rule = AlarmRule(time, custom.toRecurrence(), today, endRule)
    val upcoming = RecurrenceCalculator.nextOccurrences(rule, ZonedDateTime.now(ZoneId.systemDefault()), 3)
    val colors = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.background,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Custom repeat", modifier = Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                TextButton(onClick = {
                    custom = CustomRepeat(monthly = MonthlyChoice(day = today.dayOfMonth))
                    endChoice = EndChoice.NEVER
                }) { Text("Reset") }
            }

            AlarmCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Every", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Stepper(
                        value = custom.interval,
                        onChange = { custom = custom.copy(interval = it) },
                        range = 1..CustomRepeat.MAX_INTERVAL,
                        label = custom.unit.name.lowercase(),
                    )
                }
                Segmented(
                    options = listOf(
                        RepeatUnit.DAYS to "Days",
                        RepeatUnit.WEEKS to "Weeks",
                        RepeatUnit.MONTHS to "Months",
                        RepeatUnit.YEARS to "Years",
                    ),
                    selected = custom.unit,
                    onSelect = { custom = custom.copy(unit = it) },
                )
            }

            when (custom.unit) {
                RepeatUnit.WEEKS -> AlarmCard {
                    Text("On", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    WeekdayToggles(
                        selected = custom.daysOfWeek.ifEmpty { setOf(today.dayOfWeek) },
                        onToggle = { day ->
                            val current = custom.daysOfWeek.ifEmpty { setOf(today.dayOfWeek) }
                            custom = custom.copy(daysOfWeek = current.toggle(day).ifEmpty { current })
                        },
                    )
                }
                RepeatUnit.MONTHS -> AlarmCard {
                    Text("On", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    MonthlyPicker(custom.monthly) { custom = custom.copy(monthly = it) }
                }
                RepeatUnit.DAYS, RepeatUnit.YEARS -> Unit
            }

            AlarmCard(contentPadding = 16.dp) {
                Column {
                    Text("Ends", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, modifier = Modifier.padding(bottom = 4.dp))
                    EndOption("Never", endChoice == EndChoice.NEVER, { endChoice = EndChoice.NEVER })
                    EndOption("On a date", endChoice == EndChoice.ON_DATE, {
                        endChoice = EndChoice.ON_DATE
                        pickEndDate = true
                    }) {
                        TextButton(onClick = {
                            endChoice = EndChoice.ON_DATE
                            pickEndDate = true
                        }) { Text(AlarmFormatter.shortDateWithYear(endDate)) }
                    }
                    EndOption("After a number of times", endChoice == EndChoice.AFTER_COUNT, { endChoice = EndChoice.AFTER_COUNT }) {
                        if (endChoice == EndChoice.AFTER_COUNT) {
                            Stepper(endCount, { endCount = it }, 1..999, "times")
                        } else {
                            Text("$endCount", color = colors.onSurfaceVariant, modifier = Modifier.padding(end = 12.dp))
                        }
                    }
                }
            }

            val summary = AlarmFormatter.ruleSummary(rule) +
                if (upcoming.isEmpty()) " · won't ring" else " · next ${AlarmFormatter.upcomingDates(upcoming).replace(" · ", ", ")}"
            InfoLine(Icons.Outlined.Repeat, summary, emphasised = true)

            Button(
                onClick = { onDone(custom, endRule) },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
            ) { Text("Done", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
        }
    }

    if (pickEndDate) {
        AlarmDatePickerDialog(
            initial = endDate,
            futureOnly = true,
            onDismiss = { pickEndDate = false },
        ) {
            endDate = it
            pickEndDate = false
        }
    }
}

@Composable
private fun EndOption(
    label: String,
    selected: Boolean,
    onSelect: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.RadioButton, onClick = onSelect),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        trailing?.invoke()
    }
}
