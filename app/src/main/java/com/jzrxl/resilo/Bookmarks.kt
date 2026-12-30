package com.jzrxl.resilo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Bookmark(
    val id: Long,
    val offset: Int,
    val label: String
)

class BookmarkStore(private val context: Context) {

    private fun fileFor(docKey: String): File {
        val name = docKey.hashCode().toUInt().toString(16)
        return File(context.filesDir, "bm_$name.json")
    }

    fun load(docKey: String): List<Bookmark> {
        val f = fileFor(docKey)
        if (!f.exists()) return emptyList()
        return try {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Bookmark(o.getLong("id"), o.getInt("offset"), o.optString("label", ""))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun save(docKey: String, list: List<Bookmark>) {
        val arr = JSONArray()
        list.forEach { b ->
            arr.put(
                JSONObject()
                    .put("id", b.id)
                    .put("offset", b.offset)
                    .put("label", b.label)
            )
        }
        fileFor(docKey).writeText(arr.toString())
    }
}