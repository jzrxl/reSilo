package com.jzrxl.resilo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Highlight(
    val id: Long,
    val start: Int,
    val end: Int,
    val color: Long,
    val note: String = ""
)

class AnnotationStore(private val context: Context) {

    private fun fileFor(docKey: String): File {
        val name = docKey.hashCode().toUInt().toString(16)
        return File(context.filesDir, "ann_$name.json")
    }

    fun load(docKey: String): List<Highlight> {
        val f = fileFor(docKey)
        if (!f.exists()) return emptyList()
        return try {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Highlight(
                    o.getLong("id"),
                    o.getInt("start"),
                    o.getInt("end"),
                    o.getLong("color"),
                    o.optString("note", "")
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun save(docKey: String, list: List<Highlight>) {
        val arr = JSONArray()
        list.forEach { h ->
            arr.put(
                JSONObject()
                    .put("id", h.id)
                    .put("start", h.start)
                    .put("end", h.end)
                    .put("color", h.color)
                    .put("note", h.note)
            )
        }
        fileFor(docKey).writeText(arr.toString())
    }
}