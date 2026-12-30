package com.jzrxl.resilo

import android.content.Context
import java.util.TimeZone

class ReadingStats(context: Context) {
    private val prefs = context.getSharedPreferences("reading_stats", Context.MODE_PRIVATE)

    private fun today(): Long {
        val now = System.currentTimeMillis()
        return (now + TimeZone.getDefault().getOffset(now)) / 86_400_000L
    }

    fun add(seconds: Int) {
        val k = "d${today()}"
        prefs.edit().putInt(k, prefs.getInt(k, 0) + seconds).apply()
    }

    private fun streak(): Int {
        var d = today()
        if (prefs.getInt("d$d", 0) < 60) d -= 1
        var n = 0
        while (prefs.getInt("d$d", 0) >= 60) {
            n++
            d--
        }
        return n
    }

    fun line(): String {
        val minutes = prefs.getInt("d${today()}", 0) / 60
        val parts = ArrayList<String>()
        if (minutes > 0) {
            val t = if (minutes < 60) "$minutes min" else "${minutes / 60} h ${minutes % 60} min"
            parts.add("Read $t today")
        }
        val s = streak()
        if (s >= 2) parts.add("$s day streak")
        return parts.joinToString("  ·  ")
    }
}