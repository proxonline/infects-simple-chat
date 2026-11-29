package com.example.util

import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object Formatters {
    private val timeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())
    private val fullDateFormat = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
    private val shortDateFormat = SimpleDateFormat("MMM d", Locale.getDefault())
    private val urlRegex = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

    fun formatTimeShort(timestamp: Timestamp?): String {
        val date = timestamp?.toDate() ?: return ""
        return timeFormat.format(date)
    }

    fun formatTimeShort(epochMillis: Long): String {
        if (epochMillis <= 0L) return ""
        return timeFormat.format(Date(epochMillis))
    }

    fun formatDateSeparator(timestamp: Timestamp?): String {
        val date = timestamp?.toDate() ?: return "Today"
        val target = Calendar.getInstance().apply { time = date }
        val today = Calendar.getInstance()
        val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        return when {
            target.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
                target.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR) -> "Today"
            target.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) &&
                target.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR) -> "Yesterday"
            else -> fullDateFormat.format(date)
        }
    }

    fun formatConversationTime(timestamp: Timestamp?): String {
        val date = timestamp?.toDate() ?: return ""
        val target = Calendar.getInstance().apply { time = date }
        val today = Calendar.getInstance()
        return if (target.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
            target.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)
        ) {
            timeFormat.format(date)
        } else {
            shortDateFormat.format(date)
        }
    }

    fun formatLastSeen(status: String, lastSeen: Timestamp?): String {
        if (status == "online") return "Online"
        val millis = lastSeen?.toDate()?.time ?: return "Offline"
        val diffSec = abs(System.currentTimeMillis() - millis) / 1000L
        return when {
            diffSec < 60 -> "Last seen just now"
            diffSec < 3600 -> "Last seen ${diffSec / 60}m ago"
            diffSec < 86400 -> "Last seen ${diffSec / 3600}h ago"
            else -> "Last seen ${shortDateFormat.format(Date(millis))}"
        }
    }

    fun formatDuration(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        val mins = safe / 60L
        val secs = safe % 60L
        return String.format(Locale.US, "%d:%02d", mins, secs)
    }

    fun formatFileSize(bytes: Long): String {
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }

    fun extractFirstUrl(text: String): String? = urlRegex.find(text)?.value
}
