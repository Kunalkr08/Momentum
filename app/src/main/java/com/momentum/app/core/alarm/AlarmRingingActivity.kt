package com.momentum.app.core.alarm

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.momentum.app.R
import com.momentum.app.core.designsystem.theme.MomentumTheme
import com.momentum.app.domain.alarm.AlarmFormatter
import java.time.LocalDate

/** Full-screen alarm shown over the lock screen. Always dark, whatever the app theme. */
class AlarmRingingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        showOverLockScreen()
        setContent {
            MomentumTheme(darkTheme = true) {
                val ringing by AlarmRingingState.current.collectAsStateWithLifecycle()
                var shown by remember { mutableStateOf(ringing) }
                LaunchedEffect(ringing) {
                    // Close once the alarm is dismissed, snoozed or silenced from anywhere.
                    if (ringing == null) finish() else shown = ringing
                }
                shown?.let { alarm ->
                    RingingScreen(
                        alarm = alarm,
                        today = LocalDate.now(),
                        onDismiss = { send(AlarmRingingService.ACTION_DISMISS, alarm.id) },
                        onSnooze = { send(AlarmRingingService.ACTION_SNOOZE, alarm.id) },
                    )
                }
            }
        }
    }

    private fun send(action: String, alarmId: String) {
        startService(AlarmRingingService.actionIntent(this, action, alarmId))
        finish()
    }

    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            getSystemService(KeyguardManager::class.java)?.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    companion object {
        private const val EXTRA_ID = "alarm_id"

        fun intent(context: Context, alarmId: String): Intent =
            Intent(context, AlarmRingingActivity::class.java)
                .putExtra(EXTRA_ID, alarmId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
    }
}

@Composable
internal fun RingingScreen(
    alarm: RingingAlarm,
    today: LocalDate,
    onDismiss: () -> Unit,
    onSnooze: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val (digits, period) = AlarmFormatter.clockParts(alarm.time)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(24.dp))
            Box(
                modifier = Modifier.size(112.dp).border(1.dp, colors.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier.size(84.dp).border(1.dp, colors.primary.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier.size(60.dp).background(colors.primaryContainer, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.Alarm, contentDescription = null, tint = colors.primary, modifier = Modifier.size(30.dp))
                    }
                }
            }
            Text(
                AlarmFormatter.longDayAndDate(today),
                modifier = Modifier.padding(top = 20.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(digits, fontSize = 88.sp, lineHeight = 96.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-3).sp, color = colors.onBackground)
                Text(period, modifier = Modifier.padding(bottom = 16.dp), fontSize = 22.sp, fontWeight = FontWeight.Medium, color = colors.onSurfaceVariant)
            }
            Text(
                alarm.label.ifBlank { "Alarm" },
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = colors.onBackground,
            )
            if (alarm.repeatSummary.isNotBlank()) {
                Surface(
                    modifier = Modifier.padding(top = 10.dp),
                    shape = RoundedCornerShape(999.dp),
                    color = colors.surfaceContainerHigh,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Outlined.Repeat, contentDescription = null, tint = colors.primary, modifier = Modifier.size(14.dp))
                        Text(alarm.repeatSummary, style = MaterialTheme.typography.labelLarge, color = colors.primary)
                    }
                }
            }
            if (alarm.description.isNotBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(top = 28.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = colors.surfaceContainerHigh,
                ) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.AutoMirrored.Outlined.Notes, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            Text("Description", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                        }
                        Text(alarm.description, fontSize = 18.sp, lineHeight = 26.sp, color = colors.onSurface)
                    }
                }
            }
        }
        Column(modifier = Modifier.fillMaxWidth().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().height(64.dp),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
            ) {
                Text(androidx.compose.ui.res.stringResource(R.string.alarm_dismiss), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            if (alarm.snoozesLeft <= 0) {
                Text(
                    androidx.compose.ui.res.stringResource(R.string.alarm_no_snoozes_left),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            } else OutlinedButton(
                onClick = onSnooze,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, colors.outline),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = colors.surfaceContainerHigh, contentColor = colors.onSurface),
            ) {
                Icon(Icons.Outlined.Bedtime, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(
                    androidx.compose.ui.res.stringResource(R.string.alarm_snooze_minutes, alarm.snoozeMinutes),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (alarm.snoozesLeft in 1 until com.momentum.app.domain.model.Alarm.MAX_SNOOZES) {
                Text(
                    androidx.compose.ui.res.pluralStringResource(
                        R.plurals.alarm_snoozes_left,
                        alarm.snoozesLeft,
                        alarm.snoozesLeft,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}
