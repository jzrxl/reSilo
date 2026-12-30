package com.jzrxl.resilo

object MarkKind {
    const val BOLD = 1
    const val ACCENT = 2
    const val SUP_RED = 3
    const val BOX = 4
    const val CENTER = 5
    const val LINK = 6
}

object LinkKind {
    const val REF = 1    // a Bible reference: book, chapter, verse
    const val BOOK = 2   // start of a book
    const val MENU = 3   // a menu item that points at a heading with the same text
    const val VERSE = 4  // a verse number inside the current chapter
}

class MarkSpan(val start: Int, val end: Int, val kind: Int)

class MarkLink(
    val start: Int,
    val end: Int,
    val kind: Int,
    val book: Int = 0,
    val chapter: Int = 0,
    val verse: Int = 0,
    val text: String = ""
)

class Markup(val spans: List<MarkSpan>, val links: List<MarkLink>) {
    companion object {
        val EMPTY = Markup(emptyList(), emptyList())
    }
}

/**
 * Works out styling and links from the text itself. iSilo keeps its own style and link data in
 * chunks that are not decoded, so this follows the conventions of the Recovery Version texts.
 */
object Marker {

    private val OUTLINE = Regex("(?m)^((?:[A-Z]|[a-z]|\\d{1,2}|[IVXLC]{1,5})\\.) \\u00a0[^\\n]{2,240}$")
    private val CHAPTER_HEAD = Regex("(?m)^([^\\n]{2,40})\\nChapter (\\d{1,3}) of (\\d{1,3})\\nVerses\\n")
    private val PSALM_HEAD = Regex("(?m)^Psalm (\\d{1,3})\\nVerses\\n")
    private val SINGLE_HEAD = Regex("(?m)^(Obadiah|Philemon|Second John|Third John|Jude)\\nVerses\\n")
    private val VERSE_LABEL = Regex("(?m)^(\\S{3}) (?:\\d{1,3}:)?\\d{1,3}(?:-\\d{1,3})? - ")
    private val CAPS_LINE = Regex("(?m)^[A-Z0-9][A-Z0-9 ,.:;'\\u2019\\-\\u2013\\u2014&()\\u00a0]{4,78}$")
    private val REF_NUM = Regex("(?<![\\d:])(\\d{1,3}):(\\d{1,3})(?![\\d:])")
    private val BOOK_BEFORE = Regex("((?:[1-3] ?)?(?:S\\.S\\.|[A-Za-z]{2,12}\\.?))\\s*$")
    private val INT = Regex("\\d{1,3}")

    private fun lineEnd(t: String, from: Int): Int {
        val e = t.indexOf('\n', from)
        return if (e < 0) t.length else e
    }

    fun scan(text: String, refs: Boolean): Markup {
        if (text.length < 8) return Markup.EMPTY
        val spans = ArrayList<MarkSpan>()
        val links = ArrayList<MarkLink>()
        val centered = HashSet<Int>()
        val taken = HashSet<Int>()   // line starts that already got a heading style

        fun center(lineStart: Int) {
            if (centered.add(lineStart)) spans.add(MarkSpan(lineStart, lineEnd(text, lineStart), MarkKind.CENTER))
        }

        // Verse labels: "Rom 8:1 - "
        for (m in VERSE_LABEL.findAll(text)) {
            if (!Bible.abbrIndex.containsKey(m.groupValues[1])) continue
            val label = m.range.first until (m.range.last + 1 - 3)
            spans.add(MarkSpan(label.first, label.last + 1, MarkKind.BOLD))
            spans.add(MarkSpan(label.first, label.last + 1, MarkKind.ACCENT))
            taken.add(m.range.first)
        }

        // Chapter title blocks and the verse number line below them
        fun titleBlock(headStart: Int, titleLines: Int, headEnd: Int) {
            var p = headStart
            for (i in 0 until titleLines) {
                center(p)
                if (i == 0) {
                    spans.add(MarkSpan(p, lineEnd(text, p), MarkKind.ACCENT))
                    spans.add(MarkSpan(p, lineEnd(text, p), MarkKind.BOLD))
                } else {
                    spans.add(MarkSpan(p, lineEnd(text, p), MarkKind.ACCENT))
                }
                taken.add(p)
                p = lineEnd(text, p) + 1
            }
            // "Verses" then up to two lines of verse numbers
            if (p < text.length) {
                center(p)
                spans.add(MarkSpan(p, lineEnd(text, p), MarkKind.BOLD))
                p = lineEnd(text, p) + 1
            }
            var lines = 0
            while (p < text.length && lines < 3) {
                val e = lineEnd(text, p)
                val line = text.substring(p, e)
                if (!(line.startsWith("vv.") || INT.matchEntire(line.trim().split(' ', '\u00a0')[0]) != null)) break
                center(p)
                for (n in INT.findAll(line)) {
                    val v = n.value.toInt()
                    links.add(MarkLink(p + n.range.first, p + n.range.last + 1, LinkKind.VERSE, verse = v))
                }
                p = e + 1
                lines++
            }
        }
        for (m in CHAPTER_HEAD.findAll(text)) titleBlock(m.range.first, 2, m.range.last)
        for (m in PSALM_HEAD.findAll(text)) titleBlock(m.range.first, 1, m.range.last)
        for (m in SINGLE_HEAD.findAll(text)) titleBlock(m.range.first, 1, m.range.last)

        // Outline headings: "D.  Freedom in the Spirit ..."
        for (m in OUTLINE.findAll(text)) {
            val marker = m.groupValues[1].dropLast(1)
            val top = marker.length >= 1 && marker.all { it.isUpperCase() } && marker.length <= 5
            spans.add(MarkSpan(m.range.first, m.range.last + 1, MarkKind.ACCENT))
            if (top) {
                spans.add(MarkSpan(m.range.first, m.range.last + 1, MarkKind.BOLD))
                spans.add(MarkSpan(m.range.first, m.range.last + 1, MarkKind.BOX))
            }
            taken.add(m.range.first)
        }

        // Plain ALL CAPS lines are headings
        for (m in CAPS_LINE.findAll(text)) {
            if (m.range.first in taken) continue
            val s = m.value
            val letters = s.count { it.isLetter() }
            if (letters < 4 || s.count { it.isDigit() } > letters) continue
            spans.add(MarkSpan(m.range.first, m.range.last + 1, MarkKind.BOLD))
            center(m.range.first)
            taken.add(m.range.first)
        }

        // Menus ("[ About | Books Info ]") and book navigation lines
        var ls = 0
        while (ls < text.length) {
            val le = lineEnd(text, ls)
            val len = le - ls
            if (len in 4..400) {
                val line = text.substring(ls, le)
                if (line.indexOf('|') >= 0) {
                    var pos = 0
                    val parts = line.split('|')
                    var ok = parts.all { it.length <= 70 }
                    if (ok) {
                        for (part in parts) {
                            val trimmed = part.trim().trim('[', ']').trim()
                            val rel = line.indexOf(trimmed, pos)
                            if (trimmed.isNotEmpty() && rel >= 0 && !trimmed.startsWith("par.")) {
                                links.add(MarkLink(ls + rel, ls + rel + trimmed.length, LinkKind.MENU, text = trimmed))
                            }
                            pos = part.length + 1 + pos
                        }
                    }
                } else if (len >= 11 && line.length < 200) {
                    // a line made of 3 letter book labels
                    var count = 0
                    var bad = 0
                    val toks = ArrayList<IntArray>()
                    var i = 0
                    while (i < line.length) {
                        while (i < line.length && (line[i] == ' ' || line[i] == ';' || line[i] == ',' || line[i] == '\u00a0')) i++
                        val st = i
                        while (i < line.length && !(line[i] == ' ' || line[i] == ';' || line[i] == ',' || line[i] == '\u00a0')) i++
                        if (i > st) {
                            val tok = line.substring(st, i)
                            if (Bible.abbrIndex.containsKey(tok)) {
                                count++
                                toks.add(intArrayOf(st, i))
                            } else bad++
                        }
                    }
                    if (count >= 4 && bad == 0) {
                        for (t in toks) {
                            val a = line.substring(t[0], t[1])
                            links.add(MarkLink(ls + t[0], ls + t[1], LinkKind.BOOK, book = Bible.abbrIndex[a]!!))
                        }
                    }
                }
            }
            ls = le + 1
        }

        // Footnote markers: 1now, 2condemnation, aYou
        var i = 0
        val n = text.length
        while (i < n) {
            val c = text[i]
            val prevOk = i == 0 || !(text[i - 1].isLetterOrDigit())
            if (prevOk && c.isDigit()) {
                var j = i
                while (j < n && text[j].isDigit() && j - i < 2) j++
                if (j < n && !text[j].isDigit() && text[j] != ':') {
                    val nx = text[j]
                    var end = -1
                    if (nx.isLetter() || nx == '\u201c' || nx == '\u2018' || nx == '"' || nx == '\'' || nx == '(') {
                        end = j
                        if (nx in 'a'..'z' && j + 1 < n) {
                            val n2 = text[j + 1]
                            if (n2.isUpperCase() || n2 == '\u201c' || n2 == '\u2018') end = j + 1
                        }
                        val word = text.substring(j, minOf(n, j + 3))
                        val isOrdinal = (word.startsWith("st") || word.startsWith("nd") || word.startsWith("rd") ||
                            word.startsWith("th")) && (j + 2 >= n || !text[j + 2].isLetter())
                        val tok3 = text.substring(i, minOf(n, i + 3))
                        val isAbbr = Bible.abbrIndex.containsKey(tok3) && (i + 3 >= n || !text[i + 3].isLetter())
                        if (!isOrdinal && !isAbbr && end > i) {
                            spans.add(MarkSpan(i, end, MarkKind.SUP_RED))
                        }
                    }
                }
                i = maxOf(j, i + 1)
                continue
            }
            if (prevOk && c in 'a'..'z' && i + 1 < n) {
                val nx = text[i + 1]
                if (nx.isUpperCase() || nx == '\u201c' || nx == '\u2018') {
                    spans.add(MarkSpan(i, i + 1, MarkKind.SUP_RED))
                }
            }
            i++
        }

        // Bible references
        if (refs) {
            var lastBook = -1
            var lastEnd = -10
            for (m in REF_NUM.findAll(text)) {
                val ch = m.groupValues[1].toInt()
                val v = m.groupValues[2].toInt()
                val ms = m.range.first
                val lineStart = text.lastIndexOf('\n', ms) + 1
                if (taken.contains(lineStart) && VERSE_LABEL.find(text, lineStart)?.range?.first == lineStart &&
                    ms < lineStart + 10
                ) continue
                var book = -1
                var start = ms
                val from = maxOf(lineStart, ms - 20)
                val before = text.substring(from, ms)
                val bm = BOOK_BEFORE.find(before)
                if (bm != null) {
                    val b = Bible.lookup(bm.groupValues[1])
                    if (b >= 0) {
                        book = b
                        start = from + bm.groups[1]!!.range.first
                    }
                }
                if (book < 0 && ms - lastEnd in 1..4 && lastBook >= 0) book = lastBook
                if (book < 0) continue
                lastBook = book
                lastEnd = m.range.last + 1
                links.add(MarkLink(start, m.range.last + 1, LinkKind.REF, book, ch, v))
            }
            // continuation numbers like ", 16" after a reference
        }

        links.sortBy { it.start }
        // drop overlapping links
        val clean = ArrayList<MarkLink>()
        var end = -1
        for (l in links) {
            if (l.start >= end) {
                clean.add(l)
                end = l.end
                spans.add(MarkSpan(l.start, l.end, MarkKind.LINK))
            }
        }
        return Markup(spans, clean)
    }
}
