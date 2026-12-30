package com.jzrxl.resilo

/** Names of the 66 books as the iSilo Recovery Version spells them, with short labels and aliases. */
object Bible {
    val names = arrayOf(
        "Genesis", "Exodus", "Leviticus", "Numbers", "Deuteronomy", "Joshua", "Judges", "Ruth",
        "First Samuel", "Second Samuel", "First Kings", "Second Kings", "First Chronicles",
        "Second Chronicles", "Ezra", "Nehemiah", "Esther", "Job", "Psalms", "Proverbs",
        "Ecclesiastes", "Song of Songs", "Isaiah", "Jeremiah", "Lamentations", "Ezekiel", "Daniel",
        "Hosea", "Joel", "Amos", "Obadiah", "Jonah", "Micah", "Nahum", "Habakkuk", "Zephaniah",
        "Haggai", "Zechariah", "Malachi", "Matthew", "Mark", "Luke", "John", "Acts", "Romans",
        "First Corinthians", "Second Corinthians", "Galatians", "Ephesians", "Philippians",
        "Colossians", "First Thessalonians", "Second Thessalonians", "First Timothy",
        "Second Timothy", "Titus", "Philemon", "Hebrews", "James", "First Peter", "Second Peter",
        "First John", "Second John", "Third John", "Jude", "Revelation"
    )

    val abbr = arrayOf(
        "Gen", "Exo", "Lev", "Num", "Deu", "Jos", "Jdg", "Rut", "1Sa", "2Sa", "1Ki", "2Ki", "1Ch",
        "2Ch", "Ezr", "Neh", "Est", "Job", "Psa", "Prv", "Ecc", "SoS", "Isa", "Jer", "Lam", "Ezk",
        "Dan", "Hos", "Joe", "Amo", "Oba", "Jon", "Mic", "Nah", "Hab", "Zep", "Hag", "Zec", "Mal",
        "Mat", "Mrk", "Luk", "Joh", "Act", "Rom", "1Co", "2Co", "Gal", "Eph", "Phi", "Col", "1Th",
        "2Th", "1Ti", "2Ti", "Tit", "Phm", "Heb", "Jam", "1Pe", "2Pe", "1Jo", "2Jo", "3Jo", "Jud", "Rev"
    )

    val abbrIndex: Map<String, Int> = abbr.withIndex().associate { it.value to it.index }

    private val extra = listOf(
        "ge", "ex exod", "", "", "deut", "josh", "judg", "ruth", "1sam 1samuel", "2sam 2samuel",
        "1kings 1kgs", "2kings 2kgs", "1chron 1chronicles", "2chron 2chronicles", "ezra", "",
        "esth", "", "psalm ps", "prov pro", "eccl", "ss songofsongs songofsolomon", "", "", "",
        "ezek", "", "", "joel", "amos", "obad", "jonah", "micah", "nahum", "", "zeph", "", "zech",
        "", "matt", "mark", "luke", "john", "acts", "", "1cor 1corinthians", "2cor 2corinthians",
        "", "", "phil php", "", "1thes 1thess 1thessalonians", "2thes 2thess 2thessalonians",
        "1tim 1timothy", "2tim 2timothy", "titus", "philem philemon", "", "james", "1pet 1peter",
        "2pet 2peter", "1john 1joh", "2john 2joh", "3john 3joh", "jude", ""
    )

    /** Lowercase alias (without dots and spaces) to book index. */
    val aliases: Map<String, Int> by lazy {
        val m = HashMap<String, Int>()
        for (i in names.indices) {
            m[abbr[i].lowercase()] = i
            m[names[i].lowercase().replace(" ", "")] = i
            for (a in extra[i].split(' ')) if (a.isNotEmpty()) m[a] = i
        }
        m["john"] = 42
        m["joh"] = 42
        m
    }

    fun lookup(token: String): Int {
        val k = token.lowercase().replace(".", "").replace(" ", "")
        return aliases[k] ?: -1
    }

    /** TOC title of a chapter: "Romans 8", or just the name for chapter 1 and single-chapter books. */
    fun chapterTitle(book: Int, chapter: Int): String =
        if (chapter <= 1) names[book] else names[book] + " " + chapter
}
