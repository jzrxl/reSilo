package com.jzrxl.resilo

/** Turns a link found in the text into an offset in the document. */
object LinkResolver {

    fun hasBible(toc: List<TocEntry>): Boolean {
        if (toc.size < 600) return false
        var gen = false
        var rev = false
        for (e in toc) {
            if (e.title == "Genesis") gen = true
            if (e.title == "Revelation") rev = true
        }
        return gen && rev
    }

    fun chapterOffset(toc: List<TocEntry>, book: Int, chapter: Int): Int {
        val title = Bible.chapterTitle(book, chapter)
        for (e in toc) if (e.title == title) return e.offset
        return -1
    }

    /** Offset of a verse. A verse of 0 means the start of the chapter. */
    fun resolveRef(source: TextSource, toc: List<TocEntry>, book: Int, chapter: Int, verse: Int): Int {
        var off = chapterOffset(toc, book, chapter)
        if (off < 0 && chapter > 1) return -1
        if (off < 0) off = chapterOffset(toc, book, 1)
        if (off < 0) return -1
        if (verse <= 0) return off
        val slice = source.slice(off, minOf(source.length, off + 60000))
        val ab = Regex.escape(Bible.abbr[book])
        val re = Regex("(?m)^" + ab + " (?:" + chapter + ":)?" + verse + "(?:-\\d+)? - ")
        val m = re.find(slice) ?: return off
        return off + m.range.first
    }

    fun verseInChapter(chapterText: String, chapterStart: Int, verse: Int): Int {
        val re = Regex("(?m)^\\S{3} (?:\\d{1,3}:)?" + verse + "(?:-\\d+)? - ")
        val m = re.find(chapterText) ?: return -1
        return chapterStart + m.range.first
    }

    /** First line elsewhere in the document that is exactly this text (case insensitive). */
    fun headingOffset(source: TextSource, text: String, cancelled: () -> Boolean): Int {
        var found = -1
        source.find("\n" + text + "\n", 1, cancelled, { found = it + 1 }, {})
        return found
    }
}
