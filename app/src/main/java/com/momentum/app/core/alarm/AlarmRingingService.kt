package com.momentum.app.core.alarm

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.ServiceCompat
import com.momentum.app.domain.alarm.AlarmActions
import dagger.hilt.android.AndroidEntryPoint
import java.time.LocalTime
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What the ringing screen and notification show. */
data class RingingAlarm(
    val id: String,
    val label: String,
    val description: String,
    val hour: Int,
    val minute: Int,
    val repeatSummary: String,
    val sound: String,
    val snoozeMinutes: Int,
    /** Snoozes still allowed in this ring; 0 means only Dismiss is offered. */
    val snoozesLeft: Int = com.momentum.app.domain.model.Alarm.MAX_SNOOZES,
) {
    val time: LocalTime get() = LocalTime.of(hour, minute)
}

/** The alarm that is ringing right now, if any; the ringing screen closes itself when this clears. */
object AlarmRingingState {
    private val mutableCurrent = MutableStateFlow<RingingAlarm?>(null)
    val current: StateFlow<RingingAlarm?> = mutableCurrent.asStateFlow()

    internal fun set(alarm: RingingAlarm?) {
        mutableCurrent.value = alarm
    }
}

/**
 * Foreground service that plays the alarm sound and vibration until the user dismisses or snoozes,
 * or it times out after [AUTO_SILENCE_MILLIS].
 */
@AndroidEntryPoint
class AlarmRingingService : Service() {
    @Inject lateinit var actions: AlarmActions

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    /** Nobody answered: stop ringing, treat it as dismissed and leave a "Missed alarm" notification. */
    private val autoSilence = Runnable {
        val ringing = AlarmRingingState.current.value
        if (ringing == null) {
            finishRinging(null)
        } else {
            AlarmNotifications.showMissed(this, ringing)
            dismiss(ringing.id)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_RING -> {
                val alarm = intent.toRingingAlarm()
                if (alarm == null) {
                    stopSelf()
                } else {
                    startRinging(alarm)
                }
            }
            ACTION_SNOOZE -> intent.getStringExtra(EXTRA_ID)?.let { snooze(it) } ?: finishRinging(null)
            ACTION_DISMISS -> intent.getStringExtra(EXTRA_ID)?.let { dismiss(it) } ?: finishRinging(null)
            else -> if (AlarmRingingState.current.value == null) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startRinging(alarm: RingingAlarm) {
        // Another alarm is still ringing: snooze it rather than drop it, so neither ring is lost.
        AlarmRingingState.current.value?.takeIf { it.id != alarm.id }?.let { previous ->
            scope.launch {
                try {
                    if (actions.snooze(previous.id) == null) {
                        // No snoozes left for it: count it as missed rather than lose it silently.
                        AlarmNotifications.showMissed(this@AlarmRingingService, previous)
                        actions.dismiss(previous.id)
                    }
                } catch (exception: Exception) {
                    Log.e(TAG, "Could not snooze the alarm that was ringing.", exception)
                }
            }
        }
        ServiceCompat.startForeground(
            this,
            AlarmNotifications.RINGING_NOTIFICATION_ID,
            AlarmNotifications.ringing(this, alarm),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED
            } else {
                0
            },
        )
        stopSound()
        AlarmRingingState.set(alarm)
        acquireWakeLock()
        playSound(alarm.sound)
        vibrate()
        handler.removeCallbacks(autoSilence)
        handler.postDelayed(autoSilence, AUTO_SILENCE_MILLIS)
        // Open the ringing screen directly when the app is allowed to; the full-screen intent covers the rest.
        if (AlarmPermissions.canUseFullScreenIntent(this)) {
            try {
                startActivity(AlarmRingingActivity.intent(this, alarm.id))
            } catch (exception: RuntimeException) {
                Log.i(TAG, "Relying on the full-screen notification to show the alarm.", exception)
            }
        }
    }

    private fun snooze(alarmId: String) {
        val ringing = AlarmRingingState.current.value
        // Out of snoozes (e.g. a stale notification action): keep ringing until it is dismissed.
        if (ringing?.id == alarmId && ringing.snoozesLeft <= 0) return
        finishRinging { actions.snooze(alarmId) }
    }

    private fun dismiss(alarmId: String) {
        finishRinging { actions.dismiss(alarmId) }
    }

    private fun finishRinging(afterStop: (suspend () -> Unit)?) {
        handler.removeCallbacks(autoSilence)
        stopSound()
        AlarmRingingState.set(null)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        // Also clears a ringing notification posted without the service (see AlarmNotifications.showRingingFallback).
        androidx.core.app.NotificationManagerCompat.from(this).cancel(AlarmNotifications.RINGING_NOTIFICATION_ID)
        if (afterStop == null) {
            stopSelf()
            return
        }
        scope.launch {
            try {
                afterStop()
            } catch (exception: Exception) {
                Log.e(TAG, "Could not reschedule after the alarm stopped.", exception)
            } finally {
                stopSelf()
            }
        }
    }

    private fun playSound(sound: String) {
        val uri = sound.takeIf { it.isNotBlank() }?.let(Uri::parse)
            ?: RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: return
        player = try {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                setDataSource(this@AlarmRingingService, uri)
                isLooping = true
                prepare()
                start()
            }
        } catch (exception: Exception) {
            Log.w(TAG, "Could not play the alarm sound $uri.", exception)
            null
        }
    }

    private fun vibrate() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
        }
        if (!vibrator.hasVibrator()) return
        this.vibrator = vibrator
        vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 600), 0))
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Momentum:AlarmRinging")
            .apply { acquire(AUTO_SILENCE_MILLIS + 60_000L) }
    }

    private fun stopSound() {
        player?.run {
            try {
                stop()
            } catch (_: IllegalStateException) {
            }
            release()
        }
        player = null
        vibrator?.cancel()
        vibrator = null
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    override fun onDestroy() {
        handler.removeCallbacks(autoSilence)
        stopSound()
        if (AlarmRingingState.current.value != null) AlarmRingingState.set(null)
        scope.cancel()
        super.onDestroy()
    }

    private fun Intent.toRingingAlarm(): RingingAlarm? {
        val id = getStringExtra(EXTRA_ID) ?: return null
        return RingingAlarm(
            id = id,
            label = getStringExtra(EXTRA_LABEL).orEmpty(),
            description = getStringExtra(EXTRA_DESCRIPTION).orEmpty(),
            hour = getIntExtra(EXTRA_HOUR, 0),
            minute = getIntExtra(EXTRA_MINUTE, 0),
            repeatSummary = getStringExtra(EXTRA_REPEAT).orEmpty(),
            sound = getStringExtra(EXTRA_SOUND).orEmpty(),
            snoozeMinutes = getIntExtra(EXTRA_SNOOZE, DEFAULT_SNOOZE_MINUTES),
            snoozesLeft = getIntExtra(EXTRA_SNOOZES_LEFT, com.momentum.app.domain.model.Alarm.MAX_SNOOZES),
        )
    }

    companion object {
        const val ACTION_RING = "com.momentum.app.action.ALARM_RING"
        const val ACTION_SNOOZE = "com.momentum.app.action.ALARM_SNOOZE"
        const val ACTION_DISMISS = "com.momentum.app.action.ALARM_DISMISS"
        private const val EXTRA_ID = "alarm_id"
        private const val EXTRA_LABEL = "alarm_label"
        private const val EXTRA_DESCRIPTION = "alarm_description"
        private const val EXTRA_HOUR = "alarm_hour"
        private const val EXTRA_MINUTE = "alarm_minute"
        private const val EXTRA_REPEAT = "alarm_repeat"
        private const val EXTRA_SOUND = "alarm_sound"
        private const val EXTRA_SNOOZE = "alarm_snooze"
        private const val EXTRA_SNOOZES_LEFT = "alarm_snoozes_left"
        private const val DEFAULT_SNOOZE_MINUTES = 10
        private const val AUTO_SILENCE_MINUTES = 10
        private const val AUTO_SILENCE_MILLIS = AUTO_SILENCE_MINUTES * 60_000L
        private const val TAG = "MomentumAlarm"

        fun ringIntent(context: Context, alarm: RingingAlarm): Intent =
            Intent(context, AlarmRingingService::class.java)
                .setAction(ACTION_RING)
                .putExtra(EXTRA_ID, alarm.id)
                .putExtra(EXTRA_LABEL, alarm.label)
                .putExtra(EXTRA_DESCRIPTION, alarm.description)
                .putExtra(EXTRA_HOUR, alarm.hour)
                .putExtra(EXTRA_MINUTE, alarm.minute)
                .putExtra(EXTRA_REPEAT, alarm.repeatSummary)
                .putExtra(EXTRA_SOUND, alarm.sound)
                .putExtra(EXTRA_SNOOZE, alarm.snoozeMinutes)
                .putExtra(EXTRA_SNOOZES_LEFT, alarm.snoozesLeft)

        fun actionIntent(context: Context, action: String, alarmId: String): Intent =
            Intent(context, AlarmRingingService::class.java).setAction(action).putExtra(EXTRA_ID, alarmId)

        fun pendingAction(context: Context, action: String, alarmId: String): PendingIntent =
            PendingIntent.getService(
                context,
                (action + alarmId).hashCode(),
                actionIntent(context, action, alarmId),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
    }
}
