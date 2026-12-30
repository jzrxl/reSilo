package com.jzrxl.resilo

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.view.Display
import kotlin.math.abs

data class BatteryInfo(val level: Int, val charging: Boolean) {
    val low: Boolean get() = !charging && level <= 20
}

fun readBattery(i: Intent): BatteryInfo {
    val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
    val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
        status == BatteryManager.BATTERY_STATUS_FULL
    val pct = if (level >= 0 && scale > 0) level * 100 / scale else 100
    return BatteryInfo(pct, charging)
}

// Lets the reader hand volume key presses to the page-turn logic.
object ReaderKeys {
    var onVolume: ((Int) -> Boolean)? = null
}

object DeviceTuning {

    // mode: "max" (highest the screen supports), "60", or "low" (lowest usable rate)
    @SuppressLint("NewApi")
    @Suppress("DEPRECATION")
    fun applyRefresh(activity: Activity, mode: String) {
        if (Build.VERSION.SDK_INT < 23) return
        try {
            val display: Display = (if (Build.VERSION.SDK_INT >= 30) activity.display
            else activity.windowManager.defaultDisplay) ?: return
            val cur = display.mode
            val same = display.supportedModes.filter {
                it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight
            }
            if (same.isEmpty()) return
            val target = when (mode) {
                "low" -> same.filter { it.refreshRate >= 48f }.minByOrNull { it.refreshRate }
                "60" -> same.minByOrNull { abs(it.refreshRate - 60f) }
                else -> same.maxByOrNull { it.refreshRate }
            } ?: return
            val lp = activity.window.attributes
            lp.preferredDisplayModeId = target.modeId
            lp.preferredRefreshRate = target.refreshRate
            activity.window.attributes = lp
        } catch (e: Exception) {
        }
    }
}