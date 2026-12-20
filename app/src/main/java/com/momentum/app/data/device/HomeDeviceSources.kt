package com.momentum.app.data.device

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** A rough location for the weather brief, from fixes the phone already has. Nothing is tracked. */
@Singleton
class CoarseLocationSource @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * The newest last-known fix from any provider. When the phone has none (just restarted, say),
     * asks the network provider once for a current rough fix, giving up after a few seconds.
     */
    @SuppressLint("MissingPermission")
    suspend fun lastKnown(): Location? {
        if (!hasPermission()) return null
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        val known = withContext(Dispatchers.IO) {
            runCatching {
                manager.getProviders(true)
                    .mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
                    .maxByOrNull { it.time }
            }.getOrNull()
        }
        if (known != null || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return known
        val providers = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
        if (providers.isEmpty()) return null
        // Ask every enabled provider at once and keep the first fix: which one answers first
        // differs between phones (and the emulator only answers on GPS).
        return withTimeoutOrNull(CURRENT_FIX_TIMEOUT_MILLIS) {
            suspendCancellableCoroutine { continuation ->
                val cancel = CancellationSignal()
                continuation.invokeOnCancellation { cancel.cancel() }
                var unanswered = providers.size
                val onResult: (Location?) -> Unit = { location ->
                    unanswered--
                    if (continuation.isActive && (location != null || unanswered == 0)) {
                        cancel.cancel()
                        continuation.resume(location)
                    }
                }
                providers.forEach { provider ->
                    runCatching {
                        manager.getCurrentLocation(provider, cancel, ContextCompat.getMainExecutor(context), onResult)
                    }.onFailure { onResult(null) }
                }
            }
        }
    }

    private companion object {
        const val CURRENT_FIX_TIMEOUT_MILLIS = 8_000L
    }
}

data class CalendarEvent(val title: String, val start: Instant)

/** Reads today's next timed event from the phone's calendars. */
@Singleton
class CalendarEventSource @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    /** The first event starting between [from] and [until] that is not all-day, or null. */
    suspend fun nextEvent(from: Instant, until: Instant): CalendarEvent? = withContext(Dispatchers.IO) {
        if (!hasPermission() || !until.isAfter(from)) return@withContext null
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also { builder ->
            ContentUris.appendId(builder, from.toEpochMilli())
            ContentUris.appendId(builder, until.toEpochMilli())
        }.build()
        val projection = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.ALL_DAY,
        )
        val selection = "${CalendarContract.Instances.BEGIN} >= ? AND ${CalendarContract.Instances.ALL_DAY} = 0 AND " +
            "(${CalendarContract.Instances.STATUS} IS NULL OR " +
            "${CalendarContract.Instances.STATUS} != ${CalendarContract.Instances.STATUS_CANCELED})"
        runCatching {
            context.contentResolver.query(
                uri,
                projection,
                selection,
                arrayOf(from.toEpochMilli().toString()),
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                CalendarEvent(
                    title = cursor.getString(0)?.trim().takeUnless { it.isNullOrEmpty() } ?: "Event",
                    start = Instant.ofEpochMilli(cursor.getLong(1)),
                )
            }
        }.getOrNull()
    }
}
