package com.caelis.app.agent

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class CalEvent(val title: String, val start: Long, val end: Long, val allDay: Boolean, val location: String?)

object CalendarSource {
    fun hasPermission(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun upcoming(ctx: Context, hoursAhead: Int = 24): List<CalEvent> {
        if (!hasPermission(ctx)) return emptyList()
        val now = System.currentTimeMillis()
        val startOfDay = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0) }.timeInMillis
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().apply {
            android.content.ContentUris.appendId(this, startOfDay)
            android.content.ContentUris.appendId(this, now + hoursAhead * 3_600_000L)
        }.build()
        val out = mutableListOf<CalEvent>()
        runCatching {
            ctx.contentResolver.query(
                uri,
                arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END,
                    CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.EVENT_LOCATION),
                null, null, CalendarContract.Instances.BEGIN + " ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    out += CalEvent(c.getString(0) ?: "(untitled)", c.getLong(1), c.getLong(2), c.getInt(3) == 1, c.getString(4))
                }
            }
        }
        return out.filter { it.end >= now || it.allDay }
    }

    fun describe(events: List<CalEvent>): String {
        if (events.isEmpty()) return "No calendar events in the next 24 hours."
        val f = SimpleDateFormat("EEE HH:mm", Locale.getDefault())
        return events.joinToString("\n") { e ->
            val time = if (e.allDay) "all day" else "${f.format(e.start)}–${SimpleDateFormat("HH:mm", Locale.getDefault()).format(e.end)}"
            "- $time: ${e.title}" + (e.location?.takeIf { it.isNotBlank() }?.let { " @ $it" } ?: "")
        }
    }
}
