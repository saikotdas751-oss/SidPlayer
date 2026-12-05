package com.sid.player.util

import java.util.Locale

/** Formats milliseconds as m:ss or h:mm:ss. Always uses ASCII digits. */
fun formatTime(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%d:%02d", m, s)
}

/** One-shot message shown by the animated feedback pill. */
data class Feedback(val message: String, val isError: Boolean = false)
