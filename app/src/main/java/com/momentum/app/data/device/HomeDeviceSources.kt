package com.momentum.app.data.device

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A rough location for the weather brief, from fixes the phone already has. Nothing is tracked. */
@Singleton
class CoarseLocationSource @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /** The newest last-known fix from any provider, or null if there is none or no permission. */
    @SuppressLint("MissingPermission")
    suspend fun lastKnown(): Location? = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext null
        val manager = context.getSystemService(LocationManager::class.java) ?: return@withContext null
        runCatching {
            manager.getProviders(true)
                .mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
                .maxByOrNull { it.time }
        }.getOrNull()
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
