package com.jzrxl.resilo

import android.content.Context
import android.net.Uri
import android.text.Html
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

data class ChapterInfo(
    val title: String,
    val start: Int,
    val end: Int,
    val inToc: Boolean = true
)

class BookContent(
    val text: String,
    val chapters: List<ChapterInfo>,
    val coverPath: String? = null,
    var cover: ByteArray? = null
)

private class Opf(
    val manifest: Map<String, String>,
    val spine: List<String>,
    val ncxHref: String?,
    val navHref: String?,
    val coverHref: String?
)

object BookLoader {

    private const val MAX_CHUNK = 30_000
    private const val MAX_COVER = 5_000_000

    fun load(context: Context, uri: Uri, title: String): BookContent? {
        val cr = context.contentResolver
        val type = cr.getType(uri) ?: ""
        val name = Uri.decode(uri.toString()).lowercase()
        return try {
            if (type.contains("epub") || name.endsWith(".epub")) {
                val content = cr.openInputStream(uri)?.use { parseEpub(it) } ?: return null
                val cp = content.coverPath
                if (cp != null) {
                    content.cover = try {
                        cr.openInputStream(uri)?.use { extractEntry(it, cp) }
                    } catch (e: Exception) {
                        null
                    }
                }
                content
            } else {
                val raw = cr.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: return null
                val isHtml = type.contains("html") || name.endsWith(".html") ||
                    name.endsWith(".htm") || name.endsWith(".xhtml")
                val text = if (isHtml) htmlToText(raw) else raw
                val chapters = ArrayList<ChapterInfo>()
                addChapter(chapters, title, 0, text.length, text)
                BookContent(text, chapters)
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun extractEntry(input: InputStream, path: String): ByteArray? {
        ZipInputStream(input).use { zip ->
            var e = zip.nextEntry
            while (e != null) {
                if (e.name == path) {
                    val bytes = zip.readBytes()
                    return if (bytes.size <= MAX_COVER) bytes else null
                }
                e = zip.nextEntry
            }
        }
        return null
    }

    private fun htmlToText(raw: String): String {
        var s = raw
        s = s.replace(Regex("(?is)<head.*?</head>"), "")
        s = s.replace(Regex("(?is)<(script|style).*?</\\1>"), "")
        return Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString()
            .replace("\uFFFC", "")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    // Splits long chapters into parts of roughly MAX_CHUNK characters
    private fun addChapter(
        list: MutableList<ChapterInfo>,
        title: String,
        start: Int,
        end: Int,
        full: CharSequence
    ) {
        var s = start
        var first = true
        while (end - s > MAX_CHUNK) {
            var cut = full.lastIndexOf('\n', s + MAX_CHUNK)
            if (cut <= s + MAX_CHUNK / 2) cut = s + MAX_CHUNK
            list.add(ChapterInfo(if (first) title else "$title (cont.)", s, cut, first))
            first = false
            s = if (full[cut] == '\n') cut + 1 else cut
        }
        list.add(ChapterInfo(if (first) title else "$title (cont.)", s, end, first))
    }

    private fun parseEpub(input: InputStream): BookContent? {
        val files = HashMap<String, ByteArray>()
        ZipInputStream(input).use { zip ->
            var e = zip.nextEntry
            while (e != null) {
                val lower = e.name.lowercase()
                if (!e.isDirectory && (
                        lower.endsWith(".xhtml") || lower.endsWith(".html") ||
                            lower.endsWith(".htm") || lower.endsWith(".xml") ||
                            lower.endsWith(".opf") || lower.endsWith(".ncx")
                        )
                ) {
                    files[e.name] = zip.readBytes()
                }
                e = zip.nextEntry
            }
        }

        val containerBytes = files["META-INF/container.xml"] ?: return null
        val opfPath = attrOf(containerBytes, "rootfile", "full-path") ?: return null
        val opfBytes = files[opfPath] ?: return null
        val opf = parseOpf(opfBytes)
        val baseDir = opfPath.substringBeforeLast('/', "")

        fun resolve(base: String, href: String): String {
            val clean = Uri.decode(href.substringBefore('#'))
            return normalizePath(if (base.isEmpty()) clean else "$base/$clean")
        }

        // Chapter titles from the table of contents
        val titles = HashMap<String, String>()
        val tocHref = opf.ncxHref ?: opf.navHref
        if (tocHref != null) {
            val tocPath = resolve(baseDir, tocHref)
            val tocBytes = files[tocPath]
            if (tocBytes != null) {
                val tocBase = tocPath.substringBeforeLast('/', "")
                parseToc(tocBytes).forEach { (label, src) ->
                    val full = resolve(tocBase, src)
                    if (label.isNotBlank() && !titles.containsKey(full)) {
                        titles[full] = label.trim()
                    }
                }
            }
        }

        val sb = StringBuilder()
        val chapters = ArrayList<ChapterInfo>()
        var n = 0
        for (id in opf.spine) {
            val href = opf.manifest[id] ?: continue
            val path = resolve(baseDir, href)
            val bytes = files[path] ?: continue
            val text = htmlToText(String(bytes, Charsets.UTF_8).removePrefix("\uFEFF"))
            if (text.isBlank()) continue
            n++
            val title = titles[path] ?: "Section $n"
            if (sb.isNotEmpty()) sb.append("\n\n")
            val start = sb.length
            sb.append(text)
            addChapter(chapters, title, start, sb.length, sb)
        }
        if (chapters.isEmpty()) return null
        val coverPath = opf.coverHref?.let { resolve(baseDir, it) }
        return BookContent(sb.toString(), chapters, coverPath)
    }

    private fun normalizePath(path: String): String {
        val out = ArrayList<String>()
        for (part in path.split('/')) {
            when (part) {
                "", "." -> {
                }
                ".." -> if (out.isNotEmpty()) out.removeAt(out.size - 1)
                else -> out.add(part)
            }
        }
        return out.joinToString("/")
    }

    private fun attrOf(bytes: ByteArray, tag: String, attr: String): String? {
        return try {
            val p = Xml.newPullParser()
            p.setInput(ByteArrayInputStream(bytes), null)
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG && p.name.substringAfter(':') == tag) {
                    val v = p.getAttributeValue(null, attr)
                    if (v != null) return v
                }
                ev = p.next()
            }
            null
        } catch (e: Exception) {
            null
        }
    }

    private fun parseOpf(bytes: ByteArray): Opf {
        val manifest = LinkedHashMap<String, String>()
        val spine = ArrayList<String>()
        var navHref: String? = null
        var ncxHref: String? = null
        var coverHref: String? = null
        var coverId: String? = null
        try {
            val p = Xml.newPullParser()
            p.setInput(ByteArrayInputStream(bytes), null)
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG) {
                    when (p.name.substringAfter(':')) {
                        "item" -> {
                            val id = p.getAttributeValue(null, "id")
                            val href = p.getAttributeValue(null, "href")
                            if (id != null && href != null) {
                                manifest[id] = href
                                val props = p.getAttributeValue(null, "properties")
                                if (props != null && props.contains("nav")) navHref = href
                                if (props != null && props.contains("cover-image")) coverHref = href
                                val mt = p.getAttributeValue(null, "media-type")
                                if (mt == "application/x-dtbncx+xml") ncxHref = href
                            }
                        }
                        "itemref" -> {
                            val idref = p.getAttributeValue(null, "idref")
                            if (idref != null) spine.add(idref)
                        }
                        "meta" -> {
                            if (p.getAttributeValue(null, "name") == "cover") {
                                coverId = p.getAttributeValue(null, "content")
                            }
                        }
                    }
                }
                ev = p.next()
            }
        } catch (e: Exception) {
        }
        if (coverHref == null && coverId != null) coverHref = manifest[coverId]
        return Opf(manifest, spine, ncxHref, navHref, coverHref)
    }

    // Works for both toc.ncx and EPUB3 nav documents. Returns (label, href) pairs.
    private fun parseToc(bytes: ByteArray): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        try {
            val p = Xml.newPullParser()
            p.setInput(ByteArrayInputStream(bytes), null)
            var label = ""
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG) {
                    when (p.name.substringAfter(':')) {
                        "text" -> label = readText(p)
                        "content" -> {
                            val src = p.getAttributeValue(null, "src")
                            if (src != null) out.add(label to src)
                        }
                        "a" -> {
                            val href = p.getAttributeValue(null, "href")
                            val t = readText(p)
                            if (href != null) out.add(t to href)
                        }
                    }
                }
                ev = p.next()
            }
        } catch (e: Exception) {
        }
        return out
    }

    // Reads text until the end of the current element (including nested tags)
    private fun readText(p: XmlPullParser): String {
        val sb = StringBuilder()
        var depth = 1
        while (depth > 0) {
            when (p.next()) {
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.TEXT -> sb.append(p.text)
                XmlPullParser.END_DOCUMENT -> return sb.toString().trim()
            }
        }
        return sb.toString().trim()
    }
}