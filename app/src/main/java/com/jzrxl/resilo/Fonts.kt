package com.jzrxl.resilo

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.text.font.FontFamily
import androidx.core.content.res.ResourcesCompat
import java.io.File

class FontOption(val id: String, val label: String, val family: FontFamily)

object Fonts {

    // Resource name to label. Files live in res/font (see the terminal commands).
    private val bundled = listOf(
        "arimo" to "Arimo",
        "literata" to "Literata",
        "atkinson" to "Atkinson"
    )

    private fun customDir(context: Context): File =
        File(context.filesDir, "fonts").apply { mkdirs() }

    fun options(context: Context): List<FontOption> {
        val out = ArrayList<FontOption>()
        for ((name, label) in bundled) {
            val id = context.resources.getIdentifier(name, "font", context.packageName)
            if (id != 0) {
                val tf = try {
                    ResourcesCompat.getFont(context, id)
                } catch (e: Exception) {
                    null
                }
                if (tf != null) out.add(FontOption(name, label, FontFamily(tf)))
            }
        }
        out.add(FontOption("serif", "Serif", FontFamily.Serif))
        out.add(FontOption("sans", "Sans", FontFamily.SansSerif))
        out.add(FontOption("mono", "Mono", FontFamily.Monospace))
        customDir(context).listFiles()?.sortedBy { it.name }?.forEach { f ->
            try {
                out.add(
                    FontOption(
                        "custom:" + f.name,
                        f.nameWithoutExtension,
                        FontFamily(Typeface.createFromFile(f))
                    )
                )
            } catch (e: Exception) {
            }
        }
        return out
    }

    fun resolve(options: List<FontOption>, id: String): FontFamily {
        val found = options.firstOrNull { it.id == id }
            ?: options.firstOrNull { it.id == "sans" }
            ?: options.first()
        return found.family
    }

    // Copies a .ttf or .otf into app storage. Returns the new font id, or null.
    fun addFromUri(context: Context, uri: Uri): String? {
        return try {
            var name = "font.ttf"
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) name = c.getString(idx)
            }
            val lower = name.lowercase()
            if (!(lower.endsWith(".ttf") || lower.endsWith(".otf"))) return null
            val dest = File(customDir(context), name.replace('/', '_'))
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { input.copyTo(it) }
            } ?: return null
            "custom:" + dest.name
        } catch (e: Exception) {
            null
        }
    }
}