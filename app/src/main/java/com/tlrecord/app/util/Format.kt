package com.tlrecord.app.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object Format {
    fun bytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val units = listOf("KB", "MB", "GB", "TB")
        var value = bytes / 1024.0
        var unit = 0
        while (value >= 1024 && unit < units.lastIndex) {
            value /= 1024
            unit++
        }
        return if (value >= 100 || unit == 0) "${value.toInt()} ${units[unit]}" else String.format(Locale.US, "%.1f %s", value, units[unit])
    }

    fun duration(ms: Long): String {
        val total = (ms / 1000).coerceAtLeast(0)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%d:%02d", m, s)
    }

    fun compact(n: Int): String = when {
        n >= 1_000_000 -> String.format(Locale.US, "%.1fM", n / 1_000_000.0).replace(".0M", "M")
        n >= 10_000 -> "${n / 1000}K"
        n >= 1_000 -> String.format(Locale.US, "%.1fK", n / 1000.0).replace(".0K", "K")
        else -> n.toString()
    }

    fun ago(time: Long, now: Long = System.currentTimeMillis()): String {
        val diff = (now - time).coerceAtLeast(0) / 1000
        return when {
            diff < 45 -> "just now"
            diff < 3600 -> "${(diff / 60).coerceAtLeast(1)} min ago"
            diff < 86_400 -> "${diff / 3600} h ago"
            diff < 7 * 86_400 -> "${diff / 86_400} d ago"
            else -> SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(time))
        }
    }

    fun stamp(time: Long): String {
        val then = Calendar.getInstance().apply { timeInMillis = time }
        val now = Calendar.getInstance()
        val sameDay = then.get(Calendar.YEAR) == now.get(Calendar.YEAR) && then.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
        val pattern = when {
            sameDay -> "'Today' HH:mm"
            then.get(Calendar.YEAR) == now.get(Calendar.YEAR) -> "d MMM, HH:mm"
            else -> "d MMM yyyy"
        }
        return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(time))
    }
}

/** Current time, refreshed every [periodMs] while on screen. */
@Composable
fun rememberNow(periodMs: Long = 1_000): State<Long> = produceState(System.currentTimeMillis(), periodMs) {
    while (true) {
        value = System.currentTimeMillis()
        delay(periodMs)
    }
}
