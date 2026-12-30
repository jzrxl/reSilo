package com.jzrxl.resilo

import android.content.Context
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/** Fonts for the app's own interface. They load from res/font when present. */
object UiFonts {
    var body: FontFamily = FontFamily.SansSerif
        private set
    var display: FontFamily = FontFamily.SansSerif
        private set

    fun init(context: Context) {
        fun id(name: String) = context.resources.getIdentifier(name, "font", context.packageName)
        val regular = id("ui_regular")
        val medium = id("ui_medium")
        val semi = id("ui_semibold")
        if (regular != 0) {
            val fonts = ArrayList<Font>()
            fonts.add(Font(regular, FontWeight.Normal))
            fonts.add(Font(if (medium != 0) medium else regular, FontWeight.Medium))
            fonts.add(Font(if (semi != 0) semi else regular, FontWeight.SemiBold))
            fonts.add(Font(if (semi != 0) semi else regular, FontWeight.Bold))
            body = FontFamily(fonts)
            display = body
        }
        val lit = id("literata")
        if (lit != 0) {
            display = FontFamily(
                Font(lit, FontWeight.Normal),
                Font(lit, FontWeight.Medium),
                Font(lit, FontWeight.SemiBold),
                Font(lit, FontWeight.Bold)
            )
        }
    }
}
