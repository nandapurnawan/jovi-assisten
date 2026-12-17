package com.novaai.app.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.novaai.app.core.CalendarAgenda
import com.novaai.app.core.DeviceEvent
import java.util.Calendar
import java.util.TimeZone

/**
 * Agenda kalender perangkat (opt-in READ_CALENDAR).
 * Hanya membaca acara hari ini & besok dari kalender yang sudah ada di HP,
 * hanya saat kartu agenda tampil dan izin sudah diberikan user.
 * Data tidak disimpan dan tidak dikirim ke mana pun.
 */
object DeviceCalendar {
    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    /** Panggil dari thread IO. Mengembalikan daftar kosong bila izin tidak ada. */
    fun eventsTodayTomorrow(context: Context, now: Long = System.currentTimeMillis()): List<DeviceEvent> {
        if (!hasPermission(context)) return emptyList()
        val (start, end) = CalendarAgenda.window(now)
        val uri: Uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(start.toString())
            .appendPath(end.toString())
            .build()
        val projection = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.EVENT_LOCATION,
        )
        val out = mutableListOf<DeviceEvent>()
        try {
            context.contentResolver.query(
                uri, projection, null, null,
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val allDay = c.getInt(3) != 0
                    var begin = c.getLong(1)
                    var finish = c.getLong(2)
                    if (allDay) {
                        // Acara sepanjang hari disimpan sebagai tengah malam UTC;
                        // normalkan ke tengah malam lokal agar tidak geser hari.
                        begin = utcMidnightToLocal(begin)
                        finish = utcMidnightToLocal(finish)
                    }
                    out.add(
                        DeviceEvent(
                            title = c.getString(0) ?: "",
                            beginMillis = begin,
                            endMillis = finish,
                            allDay = allDay,
                            location = c.getString(4) ?: "",
                        )
                    )
                }
            }
        } catch (e: SecurityException) {
            return emptyList() // izin dicabut di tengah jalan
        }
        return out
    }

    private fun utcMidnightToLocal(utcMillis: Long): Long {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        utc.timeInMillis = utcMillis
        val local = Calendar.getInstance()
        local.set(
            utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH),
            0, 0, 0,
        )
        local.set(Calendar.MILLISECOND, 0)
        return local.timeInMillis
    }
}
