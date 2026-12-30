package com.jzrxl.resilo

import android.app.Activity
import android.app.SearchManager
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val highlightColors = listOf(
    0xFFFACC15, // yellow
    0xFF4ADE80, // green
    0xFF60A5FA, // blue
    0xFFF472B6  // pink
)

private const val CHARS_PER_MINUTE = 1300f

// Turns off Android's default Copy / Select all popup. reSilo uses its own popup instead.
private object NoToolbar : TextToolbar {
    override val status: TextToolbarStatus = TextToolbarStatus.Hidden
    override fun hide() {}
    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?
    ) {
    }
}

private fun Modifier.blockTouches(): Modifier =
    this.pointerInput(Unit) { detectTapGestures { } }

class HighlightTransformation(
    private val items: List<Highlight>,
    private val hits: List<Pair<Int, Int>>,
    private val current: Pair<Int, Int>?,
    private val bionic: Boolean,
    private val mono: Boolean,
    private val markup: Markup,
    private val accent: Color,
    private val red: Color,
    private val boxBg: Color,
    private val supSize: TextUnit
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val b = AnnotatedString.Builder(text)
        val len = text.length
        if (bionic) {
            val s0 = text.text
            var i = 0
            while (i < len) {
                if (s0[i].isLetterOrDigit()) {
                    var j = i
                    while (j < len && s0[j].isLetterOrDigit()) j++
                    val wl = j - i
                    if (wl >= 2) {
                        val k = maxOf(1, (wl * 0.45f + 0.5f).toInt())
                        b.addStyle(SpanStyle(fontWeight = FontWeight.Bold), i, i + k)
                    }
                    i = j
                } else {
                    i++
                }
            }
        }
        // Styling worked out from the text: headings, verse labels, footnote markers, links
        for (sp in markup.spans) {
            val s = sp.start.coerceIn(0, len)
            val e = sp.end.coerceIn(0, len)
            if (s >= e) continue
            when (sp.kind) {
                MarkKind.BOLD -> b.addStyle(SpanStyle(fontWeight = FontWeight.Bold), s, e)
                MarkKind.ACCENT -> if (!mono) b.addStyle(SpanStyle(color = accent), s, e)
                MarkKind.LINK -> {
                    if (mono) b.addStyle(SpanStyle(textDecoration = TextDecoration.Underline), s, e)
                    else b.addStyle(SpanStyle(color = accent), s, e)
                }
                MarkKind.SUP_RED -> b.addStyle(
                    SpanStyle(
                        baselineShift = BaselineShift.Superscript,
                        fontSize = supSize,
                        color = if (mono) Color.Unspecified else red
                    ),
                    s,
                    e
                )
                MarkKind.BOX -> if (!mono) b.addStyle(SpanStyle(background = boxBg), s, e)
                MarkKind.CENTER -> b.addStyle(ParagraphStyle(textAlign = TextAlign.Center), s, e)
            }
        }
        items.forEach { h ->
            val s = h.start.coerceIn(0, len)
            val e = h.end.coerceIn(0, len)
            if (s < e) {
                b.addStyle(
                    SpanStyle(
                        background = if (mono) Color.Black.copy(alpha = 0.16f)
                        else Color(h.color).copy(alpha = 0.42f),
                        textDecoration = if (h.note.isNotBlank() || mono) TextDecoration.Underline else null
                    ),
                    s,
                    e
                )
            }
        }
        hits.forEach { (s0, e0) ->
            val s = s0.coerceIn(0, len)
            val e = e0.coerceIn(0, len)
            if (s < e) b.addStyle(SpanStyle(background = Color(0x66FF9800)), s, e)
        }
        if (current != null) {
            val s = current.first.coerceIn(0, len)
            val e = current.second.coerceIn(0, len)
            if (s < e) b.addStyle(SpanStyle(background = Color(0xCCFF9800)), s, e)
        }
        return TransformedText(b.toAnnotatedString(), OffsetMapping.Identity)
    }
}

private fun shareText(context: Context, subject: String, body: String) {
    val i = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, body)
    }
    context.startActivity(Intent.createChooser(i, null))
}

private fun lookUp(context: Context, text: String) {
    try {
        val i = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, text.trim())
        context.startActivity(i)
    } catch (e: Exception) {
    }
}

private fun snippetOf(source: TextSource, h: Highlight): String {
    return try {
        source.slice(h.start, minOf(h.end, h.start + 300)).replace("\n", " ").trim()
    } catch (e: Exception) {
        ""
    }
}

private fun exportMarkdown(title: String, source: TextSource, items: List<Highlight>): String {
    val sb = StringBuilder()
    sb.append("# ").append(title).append("\n\n")
    items.sortedBy { it.start }.forEach { h ->
        sb.append("> ").append(snippetOf(source, h)).append("\n")
        if (h.note.isNotBlank()) {
            sb.append("\n").append(h.note).append("\n")
        }
        sb.append("\n")
    }
    return sb.toString()
}

private fun overallOf(scroll: ScrollState, chapters: List<ChapterInfo>, chapter: Int, total: Int): Float {
    val cc = chapters[chapter.coerceIn(0, chapters.size - 1)]
    val pos = if (scroll.maxValue > 0) scroll.value.toFloat() / scroll.maxValue else 0f
    return if (total == 0) 0f else ((cc.start + pos * (cc.end - cc.start)) / total).coerceIn(0f, 1f)
}

private fun fmtLeft(chars: Float): String {
    val m = Math.ceil((chars / CHARS_PER_MINUTE).toDouble()).toInt()
    return when {
        m <= 1 -> "Under a minute"
        m < 60 -> "$m min"
        m > 6000 -> "100+ h"
        else -> "${m / 60} h ${m % 60} min"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    book: Book,
    source: TextSource,
    store: AnnotationStore,
    bookmarkStore: BookmarkStore,
    stats: ReadingStats,
    settings: ReaderSettings,
    fonts: List<FontOption>,
    onSettingsChange: (ReaderSettings) -> Unit,
    onAddFont: () -> Unit,
    onProgress: (Int, Float, Float) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val systemDark = isSystemInDarkTheme()
    val saving = settings.powerSaving
    val eink = saving && settings.einkOnSaving
    val palette = effectivePalette(settings, systemDark)
    val family = remember(fonts, settings.font) { Fonts.resolve(fonts, settings.font) }
    val enterT = if (saving) EnterTransition.None else fadeIn()
    val exitT = if (saving) ExitTransition.None else fadeOut()
    val barAlpha = if (saving) 1f else 0.97f

    val docKey = book.key
    val chapters = source.chapters
    val lastChapter = chapters.size - 1
    val totalLen = maxOf(1, source.length)
    val progressCb by rememberUpdatedState(onProgress)

    var highlights by remember(docKey) { mutableStateOf(store.load(docKey)) }
    var bookmarks by remember(docKey) { mutableStateOf(bookmarkStore.load(docKey)) }
    var chapter by remember(docKey) { mutableStateOf(book.chapter.coerceIn(0, lastChapter)) }
    val ch = chapters[chapter]
    val cs = ch.start
    val chapterText = remember(chapter) { source.slice(ch.start, ch.end) }
    var field by remember(chapter) { mutableStateOf(TextFieldValue(chapterText)) }

    var noteTarget by remember { mutableStateOf<Highlight?>(null) }
    var noteText by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    var showSidebar by remember { mutableStateOf(false) }
    var sidebarTab by remember { mutableStateOf(0) }
    var showFind by remember { mutableStateOf(false) }
    var immersive by remember { mutableStateOf(false) }
    var autoScroll by remember { mutableStateOf(false) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var pendingJump by remember { mutableStateOf<Int?>(null) }
    var jumpToEnd by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<Int>>(emptyList()) }
    var searchProgress by remember { mutableStateOf(1f) }
    var currentHit by remember { mutableStateOf(0) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var popupSize by remember { mutableStateOf(IntSize.Zero) }
    var battery by remember { mutableStateOf(BatteryInfo(100, false)) }
    var pillDismissed by remember { mutableStateOf(false) }

    val toc = remember(source) { mutableStateListOf<TocEntry>() }
    var tocProgress by remember(source) { mutableStateOf(0f) }
    val backStack = remember(source) { mutableStateListOf<Int>() }

    val scroll = rememberScrollState()
    var restored by remember(docKey) { mutableStateOf(book.pos <= 0.001f) }
    var firstChapterEffect by remember(docKey) { mutableStateOf(true) }
    val lastActive = remember { longArrayOf(System.currentTimeMillis()) }

    val statusTopPx = WindowInsets.statusBars.getTop(density)
    val navBottomPx = WindowInsets.navigationBars.getBottom(density)
    val statusTopDp = with(density) { statusTopPx.toDp() }
    val navBottomDp = with(density) { navBottomPx.toDp() }
    val topPad = statusTopDp + 64.dp
    val bottomPad = navBottomDp + 130.dp
    val topPadPx = with(density) { topPad.toPx() }
    val marginPx = with(density) { settings.margin.dp.toPx() }

    val chapterMarks = remember(toc.size, totalLen) {
        if (toc.size in 2..150) toc.map { it.offset.toFloat() / totalLen } else emptyList()
    }
    val hlMarks = remember(highlights, totalLen) {
        highlights.map { (it.start.toFloat() / totalLen) to it.color }
    }
    val bmMarks = remember(bookmarks, totalLen) {
        bookmarks.map { it.offset.toFloat() / totalLen }
    }
    val headerTitle = remember(chapter, toc.size) {
        when {
            lastChapter <= 0 -> ""
            ch.title.isNotBlank() -> ch.title
            else -> toc.lastOrNull { it.offset <= ch.start && it.level > 0 }?.title
                ?: toc.lastOrNull { it.offset <= ch.start }?.title
                ?: ""
        }
    }

    // Links and styling worked out from the text
    val hasBible = remember(toc.size) { LinkResolver.hasBible(toc) }
    val markup = remember(chapterText, hasBible) {
        try {
            Marker.scan(chapterText, hasBible)
        } catch (e: Exception) {
            Markup.EMPTY
        }
    }
    val redColor = if (palette.dark) Color(0xFFFF7B72) else Color(0xFFC62828)

    fun commit(list: List<Highlight>) {
        highlights = list
        store.save(docKey, list)
    }

    fun openChapter(idx: Int) {
        val target = idx.coerceIn(0, lastChapter)
        if (target != chapter) {
            layout = null
            chapter = target
        }
        pendingJump = null
        showSidebar = false
    }

    // Jump to a position in the whole book (switches chapter if needed)
    fun goTo(offset: Int) {
        val off = offset.coerceIn(0, source.length)
        val idx = chapters.indexOfLast { it.start <= off }.coerceAtLeast(0)
        val c = chapters[idx]
        val local = (off - c.start).coerceIn(0, c.end - c.start)
        if (idx != chapter) {
            layout = null
            chapter = idx
        }
        pendingJump = local
        showSidebar = false
    }

    fun step(d: Int) {
        if (hits.isEmpty()) return
        currentHit = (currentHit + d + hits.size) % hits.size
        goTo(hits[currentHit])
    }

    fun pageScroll(dir: Int) {
        scope.launch {
            if (dir > 0 && scroll.value >= scroll.maxValue - 4) {
                if (chapter < lastChapter) openChapter(chapter + 1)
            } else if (dir < 0 && scroll.value <= 4) {
                if (chapter > 0) {
                    jumpToEnd = true
                    openChapter(chapter - 1)
                }
            } else if (saving) {
                scroll.scrollBy(dir * viewport.height * 0.8f)
            } else {
                scroll.animateScrollBy(dir * viewport.height * 0.8f)
            }
        }
    }

    fun visibleRange(): Pair<Int, Int>? {
        val lr = layout ?: return null
        val top = lr.getOffsetForPosition(Offset(0f, (scroll.value - topPadPx).coerceAtLeast(0f)))
        val bottom = lr.getOffsetForPosition(
            Offset(0f, (scroll.value + viewport.height - topPadPx).coerceAtLeast(0f))
        )
        return (top + cs) to (bottom + cs)
    }

    fun followLink(l: MarkLink) {
        val from = visibleRange()?.first ?: cs
        scope.launch {
            val snapshot = toc.toList()
            val target = withContext(Dispatchers.Default) {
                try {
                    when (l.kind) {
                        LinkKind.REF -> LinkResolver.resolveRef(source, snapshot, l.book, l.chapter, l.verse)
                        LinkKind.BOOK -> LinkResolver.resolveRef(source, snapshot, l.book, 1, 0)
                        LinkKind.VERSE -> LinkResolver.verseInChapter(chapterText, cs, l.verse)
                        else -> LinkResolver.headingOffset(source, l.text) { !isActive }
                    }
                } catch (e: Exception) {
                    -1
                }
            }
            if (target >= 0) {
                backStack.add(from)
                goTo(target)
            } else {
                Toast.makeText(context, "Can't find that place in this document", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun popBack() {
        if (backStack.isNotEmpty()) {
            val t = backStack.removeAt(backStack.size - 1)
            goTo(t)
        }
    }

    BackHandler(enabled = showSettings || showSidebar || showFind) {
        when {
            showSidebar -> showSidebar = false
            showSettings -> showSettings = false
            showFind -> showFind = false
        }
    }
    BackHandler(enabled = backStack.isNotEmpty() && !showSettings && !showSidebar && !showFind) {
        popBack()
    }

    SideEffect {
        val window = (context as? Activity)?.window
        if (window != null) {
            val c = WindowCompat.getInsetsController(window, view)
            c.isAppearanceLightStatusBars = !palette.dark
            c.isAppearanceLightNavigationBars = !palette.dark
        }
    }

    DisposableEffect(settings.keepOn && !saving) {
        view.keepScreenOn = settings.keepOn && !saving
        onDispose { view.keepScreenOn = false }
    }

    // Battery level, for the power saving prompt
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                if (i != null) battery = readBattery(i)
            }
        }
        val sticky = context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (sticky != null) battery = readBattery(sticky)
        onDispose {
            try {
                context.unregisterReceiver(receiver)
            } catch (e: Exception) {
            }
        }
    }

    // Volume keys turn pages
    DisposableEffect(settings.volumeKeys) {
        ReaderKeys.onVolume = if (settings.volumeKeys) {
            { dir -> pageScroll(dir); true }
        } else null
        onDispose { ReaderKeys.onVolume = null }
    }

    // Table of contents: built in the background for large documents
    LaunchedEffect(source) {
        withContext(Dispatchers.Default) {
            try {
                source.loadToc({ !isActive }, { batch -> toc.addAll(batch) }, { p -> tocProgress = p })
            } catch (e: Exception) {
            }
        }
        tocProgress = 1f
    }

    // Search runs in the background and results appear as they are found
    LaunchedEffect(query, showFind) {
        hits = emptyList()
        currentHit = 0
        if (!showFind || query.length < 2) {
            searchProgress = 1f
            return@LaunchedEffect
        }
        delay(300)
        val acc = java.util.Collections.synchronizedList(ArrayList<Int>())
        val prog = FloatArray(1)
        searchProgress = 0f
        val job = launch(Dispatchers.Default) {
            try {
                source.find(query, 2000, { !isActive }, { h -> acc.add(h) }, { p -> prog[0] = p })
            } catch (e: Exception) {
            }
        }
        var jumped = false
        while (job.isActive) {
            delay(150)
            val snap = synchronized(acc) { ArrayList(acc) }
            if (snap.size != hits.size) hits = snap
            searchProgress = prog[0]
            if (!jumped && snap.isNotEmpty()) {
                jumped = true
                goTo(snap[0])
            }
        }
        val snap = synchronized(acc) { ArrayList(acc) }
        hits = snap
        searchProgress = 1f
        if (!jumped && snap.isNotEmpty()) goTo(snap[0])
    }

    // Decode the next part ahead of time
    LaunchedEffect(chapter) {
        withContext(Dispatchers.Default) {
            try {
                source.prefetch(chapter + 1)
            } catch (e: Exception) {
            }
        }
    }

    // Reading time, counted only while you are actually scrolling or tapping
    LaunchedEffect(Unit) {
        snapshotFlow { scroll.value }.collect { lastActive[0] = System.currentTimeMillis() }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            val resumed = (context as? ComponentActivity)?.lifecycle?.currentState
                ?.isAtLeast(Lifecycle.State.RESUMED) ?: true
            if (resumed && System.currentTimeMillis() - lastActive[0] < 120_000) stats.add(15)
        }
    }

    // Auto-scroll, frame by frame
    LaunchedEffect(autoScroll) {
        if (autoScroll) {
            var last = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val dt = (now - last) / 1_000_000_000f
                last = now
                scroll.scrollBy(settings.autoScrollSpeed * density.density * dt)
                if (scroll.maxValue > 0 && scroll.value >= scroll.maxValue - 1) {
                    if (chapter < lastChapter) {
                        openChapter(chapter + 1)
                        delay(400)
                        last = withFrameNanos { it }
                    } else {
                        autoScroll = false
                        break
                    }
                }
            }
        }
    }

    // New chapter: back to the top (or the end, when coming back from the next one)
    LaunchedEffect(chapter) {
        if (firstChapterEffect) {
            firstChapterEffect = false
        } else {
            restored = true
            if (!jumpToEnd) scroll.scrollTo(0)
        }
    }

    LaunchedEffect(jumpToEnd, layout, scroll.maxValue) {
        if (jumpToEnd && layout != null && scroll.maxValue > 0) {
            scroll.scrollTo(scroll.maxValue)
            jumpToEnd = false
        }
    }

    // Restore where the reader left off
    LaunchedEffect(scroll.maxValue) {
        if (!restored && scroll.maxValue > 0) {
            scroll.scrollTo((book.pos * scroll.maxValue).toInt())
            restored = true
        }
    }

    // Scroll to a pending jump once the new text has been laid out
    LaunchedEffect(pendingJump, layout) {
        val j = pendingJump
        val lr = layout
        if (j != null && lr != null) {
            val off = j.coerceAtMost(lr.layoutInput.text.length)
            val y = lr.getLineTop(lr.getLineForOffset(off))
            val target = (y - 40f).coerceAtLeast(0f).toInt()
            if (saving) scroll.scrollTo(target) else scroll.animateScrollTo(target)
            pendingJump = null
        }
    }

    // Save reading position as you scroll
    LaunchedEffect(docKey) {
        snapshotFlow {
            chapter to (if (scroll.maxValue > 0) scroll.value.toFloat() / scroll.maxValue else 0f)
        }.collectLatest { (c, pos) ->
            delay(500)
            if (restored) {
                val cc = chapters[c.coerceIn(0, lastChapter)]
                val overall = ((cc.start + pos * (cc.end - cc.start)) / totalLen).coerceIn(0f, 1f)
                progressCb(c, pos, overall)
            }
        }
    }

    DisposableEffect(docKey) {
        onDispose {
            if (restored) {
                val pos = if (scroll.maxValue > 0) scroll.value.toFloat() / scroll.maxValue else 0f
                progressCb(chapter, pos, overallOf(scroll, chapters, chapter, totalLen))
            }
        }
    }

    // Highlights that fall inside this chapter, in chapter coordinates
    val localHighlights = remember(highlights, chapter) {
        highlights
            .filter { it.end > ch.start && it.start < ch.end }
            .map {
                it.copy(
                    start = maxOf(it.start, ch.start) - ch.start,
                    end = minOf(it.end, ch.end) - ch.start
                )
            }
    }
    val localHits = remember(hits, chapter) {
        hits.filter { it >= ch.start && it + query.length <= ch.end }
            .map { (it - cs) to (it - cs + query.length) }
    }
    val curRange: Pair<Int, Int>? = hits.getOrNull(currentHit)?.let {
        if (it >= ch.start && it + query.length <= ch.end) (it - cs) to (it - cs + query.length) else null
    }

    val sel = field.selection
    val hasSelection = !sel.collapsed
    val selStart = minOf(sel.start, sel.end)
    val selEnd = maxOf(sel.start, sel.end)
    val tapped: Highlight? = if (!hasSelection) {
        localHighlights.firstOrNull { sel.start >= it.start && sel.start < it.end }
    } else null
    val anchor: Pair<Int, Int>? = if (hasSelection) selStart to selEnd else tapped?.let { it.start to it.end }

    fun applyColor(color: Long) {
        if (hasSelection) {
            val gs = selStart + cs
            val ge = selEnd + cs
            val kept = highlights.filter { it.end <= gs || it.start >= ge }
            commit(kept + Highlight(System.currentTimeMillis(), gs, ge, color))
            field = field.copy(selection = TextRange(selEnd))
        } else if (tapped != null) {
            commit(highlights.map { if (it.id == tapped.id) it.copy(color = color) else it })
            field = field.copy(selection = TextRange(sel.start))
        }
    }

    fun openNote() {
        val existing = if (tapped != null) highlights.firstOrNull { it.id == tapped.id } else null
        val target = existing ?: run {
            val gs = selStart + cs
            val ge = selEnd + cs
            val kept = highlights.filter { it.end <= gs || it.start >= ge }
            val h = Highlight(System.currentTimeMillis(), gs, ge, highlightColors[0])
            commit(kept + h)
            field = field.copy(selection = TextRange(selEnd))
            h
        }
        noteTarget = target
        noteText = target.note
    }

    fun deleteTapped() {
        if (tapped != null) commit(highlights.filter { it.id != tapped.id })
    }

    fun anchorText(): String {
        val a = anchor ?: return ""
        return chapterText.substring(
            a.first.coerceIn(0, chapterText.length),
            a.second.coerceIn(0, chapterText.length)
        )
    }

    fun copyAnchor() {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("reSilo", anchorText()))
        field = field.copy(selection = TextRange(selEnd))
    }

    fun toggleBookmark() {
        val r = visibleRange() ?: return
        val here = bookmarks.firstOrNull { it.offset in r.first..r.second }
        val list = if (here != null) {
            bookmarks.filter { it.id != here.id }
        } else {
            val a = r.first.coerceIn(0, source.length)
            val label = source.slice(a, minOf(source.length, a + 90)).replace("\n", " ").trim()
            bookmarks + Bookmark(System.currentTimeMillis(), a, label)
        }
        bookmarks = list
        bookmarkStore.save(docKey, list)
    }

    val bookmarkedHere by remember(bookmarks, chapter, layout) {
        derivedStateOf {
            val r = visibleRange()
            r != null && bookmarks.any { it.offset in r.first..r.second }
        }
    }

    fun handleTap(pos: Offset, width: Int) {
        lastActive[0] = System.currentTimeMillis()
        if (autoScroll) {
            autoScroll = false
            return
        }
        if (showSidebar) return
        if (showSettings) {
            showSettings = false
            return
        }
        if (hasSelection || tapped != null) return
        val lr = layout
        if (lr != null) {
            val tx = pos.x - marginPx
            val ty = pos.y + scroll.value - topPadPx
            val off = lr.getOffsetForPosition(Offset(tx, ty))
            // A tap on a link follows it
            val link = markup.links.firstOrNull { off >= it.start && off < it.end }
            if (link != null) {
                val len = lr.layoutInput.text.length
                val box = lr.getBoundingBox(off.coerceIn(0, maxOf(0, len - 1)))
                if (tx >= box.left - 10f && tx <= box.right + 10f && ty >= box.top - 8f && ty <= box.bottom + 8f) {
                    followLink(link)
                    return
                }
            }
            if (localHighlights.any { off >= it.start && off < it.end }) return
        }
        val frac = pos.x / width
        if (settings.tapScroll && frac < 0.25f) pageScroll(-1)
        else if (settings.tapScroll && frac > 0.75f) pageScroll(1)
        else immersive = !immersive
    }

    val tapHandler by rememberUpdatedState<(Offset, Int) -> Unit> { pos, w -> handleTap(pos, w) }
    val nextCb by rememberUpdatedState<() -> Unit> {
        if (chapter < lastChapter) openChapter(chapter + 1)
    }
    val prevCb by rememberUpdatedState<() -> Unit> {
        if (chapter > 0) {
            jumpToEnd = true
            openChapter(chapter - 1)
        }
    }

    // Pull past the end (or the start) of a chapter to continue
    val thresholdPx = with(density) { 72.dp.toPx() }
    val nestedConn = remember {
        object : NestedScrollConnection {
            var pull = 0f
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (consumed.y != 0f) pull = 0f
                pull += available.y
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                val p = pull
                pull = 0f
                if (p < -thresholdPx) nextCb() else if (p > thresholdPx) prevCb()
                return Velocity.Zero
            }
        }
    }

    val supSize = (settings.fontSize * 0.7f).sp
    val boxBg = palette.accent.copy(alpha = 0.10f)
    val transformation = remember(
        localHighlights, localHits, curRange, settings.bionic, eink, markup, palette, supSize
    ) {
        HighlightTransformation(
            localHighlights, localHits, curRange, settings.bionic, eink, markup,
            palette.accent, redColor, boxBg, supSize
        )
    }
    val textStyle = TextStyle(
        fontSize = settings.fontSize.sp,
        lineHeight = (settings.fontSize * settings.lineSpacing).sp,
        color = palette.fg,
        fontFamily = family,
        textAlign = if (settings.justify) TextAlign.Justify else TextAlign.Start
    )

    val showPill = settings.suggestPower && !settings.powerSaving && battery.low &&
        !pillDismissed && !showSidebar

    Box(
        Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        // Reading area
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { viewport = it }
                .nestedScroll(nestedConn)
                .pointerInput(Unit) {
                    // Watches touches without consuming them, to detect plain taps
                    awaitPointerEventScope {
                        while (true) {
                            val first = awaitPointerEvent(PointerEventPass.Initial)
                            val down = first.changes.firstOrNull { it.pressed && !it.previousPressed } ?: continue
                            var valid = first.changes.size == 1
                            var upPos: Offset? = null
                            var upTime = 0L
                            while (true) {
                                val ev = awaitPointerEvent(PointerEventPass.Initial)
                                if (ev.changes.size > 1) valid = false
                                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                    valid = false
                                }
                                if (!c.pressed) {
                                    upPos = c.position
                                    upTime = c.uptimeMillis
                                    break
                                }
                            }
                            if (valid && upPos != null &&
                                upTime - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis
                            ) {
                                tapHandler(upPos, size.width)
                            }
                        }
                    }
                }
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(
                        start = settings.margin.dp,
                        end = settings.margin.dp,
                        top = topPad,
                        bottom = bottomPad
                    )
            ) {
                CompositionLocalProvider(LocalTextToolbar provides NoToolbar) {
                    BasicTextField(
                        value = field,
                        onValueChange = { field = it },
                        readOnly = true,
                        visualTransformation = transformation,
                        onTextLayout = { layout = it },
                        textStyle = textStyle,
                        cursorBrush = SolidColor(Color.Transparent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (lastChapter > 0) {
                    val named = ch.title.isNotBlank()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 28.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        if (chapter > 0) {
                            TextButton(
                                onClick = {
                                    jumpToEnd = false
                                    openChapter(chapter - 1)
                                },
                                colors = ButtonDefaults.textButtonColors(contentColor = palette.accent)
                            ) { Text(if (named) "Previous chapter" else "Previous") }
                        } else {
                            Spacer(Modifier.size(1.dp))
                        }
                        if (chapter < lastChapter) {
                            TextButton(
                                onClick = { openChapter(chapter + 1) },
                                colors = ButtonDefaults.textButtonColors(contentColor = palette.accent)
                            ) { Text(if (named) "Next chapter" else "Next") }
                        }
                    }
                    if (chapter < lastChapter) {
                        Text(
                            "Or keep pulling past the end",
                            color = palette.fg.copy(alpha = 0.4f),
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Keeps text from running under the system bars
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(statusTopDp)
                .background(palette.bg.copy(alpha = 0.94f))
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(navBottomDp)
                .background(palette.bg.copy(alpha = 0.94f))
        )

        // Popup next to the selection or the tapped highlight
        if (anchor != null && !showSidebar && !showSettings && layout != null) {
            SelectionPopup(
                palette = palette,
                activeColor = tapped?.color,
                canDelete = tapped != null,
                canLookUp = hasSelection,
                onColor = { applyColor(it) },
                onNote = { openNote() },
                onCopy = { copyAnchor() },
                onShare = {
                    shareText(context, book.displayTitle(), anchorText() + "\n\n" + book.displayTitle())
                },
                onLookUp = { lookUp(context, anchorText()) },
                onDelete = { deleteTapped() },
                modifier = Modifier
                    .onSizeChanged { popupSize = it }
                    .offset {
                        val lr = layout
                        if (lr == null) {
                            IntOffset.Zero
                        } else {
                            val len = lr.layoutInput.text.length
                            val a = lr.getCursorRect(anchor.first.coerceIn(0, len))
                            val b = lr.getCursorRect(anchor.second.coerceIn(0, len))
                            val gap = 14.dp.roundToPx()
                            val sameLine = abs(a.top - b.top) < 2f
                            val midX = if (sameLine) marginPx + (a.left + b.left) / 2f else viewport.width / 2f
                            val maxX = (viewport.width - popupSize.width - gap).coerceAtLeast(gap)
                            val x = (midX - popupSize.width / 2f).toInt().coerceIn(gap, maxX)
                            val yTop = a.top + topPadPx - scroll.value
                            val yBottom = b.bottom + topPadPx - scroll.value
                            var y = yTop - popupSize.height - gap
                            if (y < gap) y = yBottom + gap * 2.5f
                            val maxY = (viewport.height - popupSize.height - gap).toFloat()
                                .coerceAtLeast(gap.toFloat())
                            IntOffset(x, y.coerceIn(gap.toFloat(), maxY).toInt())
                        }
                    }
            )
        }

        // Header
        AnimatedVisibility(
            visible = !immersive && !showSidebar,
            enter = enterT,
            exit = exitT,
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            if (showFind) {
                FindBar(
                    query = query,
                    onQuery = { query = it },
                    count = hits.size,
                    index = currentHit,
                    progress = searchProgress,
                    palette = palette,
                    barAlpha = barAlpha,
                    onClose = { showFind = false },
                    onPrev = { step(-1) },
                    onNext = { step(1) }
                )
            } else {
                ReaderHeader(
                    title = book.displayTitle(),
                    chapterTitle = headerTitle,
                    palette = palette,
                    barAlpha = barAlpha,
                    bookmarked = bookmarkedHere,
                    onBack = onBack,
                    onSearch = { showFind = true },
                    onBookmark = { toggleBookmark() },
                    onContents = { showSidebar = true; showSettings = false },
                    onSettings = { showSettings = !showSettings }
                )
            }
        }

        // Footer: the book rail, or the settings sheet
        if (showSettings) {
            val sheetMax = with(density) { (viewport.height * 0.72f).toDp() }
            Surface(
                shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
                color = palette.surface,
                shadowElevation = if (saving) 0.dp else 18.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .blockTouches()
            ) {
                Column(Modifier.navigationBarsPadding()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 22.dp, end = 4.dp, top = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Settings",
                            color = palette.fg,
                            fontFamily = UiFonts.display,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        IconBtn(Ic.Close, palette.fg, { showSettings = false })
                    }
                    SettingsContent(
                        s = settings,
                        p = palette,
                        fonts = fonts,
                        onChange = onSettingsChange,
                        onAddFont = onAddFont,
                        onStartAutoScroll = {
                            showSettings = false
                            immersive = true
                            autoScroll = true
                        },
                        showApp = false,
                        modifier = Modifier.heightIn(max = sheetMax)
                    )
                }
            }
        } else {
            AnimatedVisibility(
                visible = !immersive && !showSidebar,
                enter = enterT,
                exit = exitT,
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                ReaderFooter(
                    scroll = scroll,
                    chapters = chapters,
                    chapter = chapter,
                    total = totalLen,
                    palette = palette,
                    barAlpha = barAlpha,
                    chapterMarks = chapterMarks,
                    hlMarks = hlMarks,
                    bmMarks = bmMarks,
                    onSeek = { goTo((it * totalLen).toInt()) },
                    onPrev = { pageScroll(-1) },
                    onNext = { pageScroll(1) }
                )
            }
            AnimatedVisibility(
                visible = immersive && !showSidebar,
                enter = enterT,
                exit = exitT,
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                ReaderInfo(scroll, chapters, chapter, totalLen, palette, headerTitle)
            }
        }

        // Back after following a link
        if (backStack.isNotEmpty() && !showSidebar && !showSettings) {
            Surface(
                shape = RoundedCornerShape(50),
                color = palette.surface,
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, palette.fg.copy(alpha = 0.12f)),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp, bottom = navBottomDp + (if (immersive) 36.dp else 128.dp))
                    .blockTouches()
                    .clip(RoundedCornerShape(50))
                    .clickable { popBack() }
            ) {
                Row(
                    Modifier.padding(start = 6.dp, end = 16.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppIcon(Ic.Back, palette.accent, Modifier.padding(10.dp), iconSize = 20.dp)
                    Text("Back", color = palette.accent, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        // Auto-scroll controls
        if (autoScroll) {
            AutoScrollPill(
                palette = palette,
                onSlower = {
                    onSettingsChange(settings.copy(autoScrollSpeed = (settings.autoScrollSpeed * 0.8f).coerceAtLeast(10f)))
                },
                onFaster = {
                    onSettingsChange(settings.copy(autoScrollSpeed = (settings.autoScrollSpeed * 1.25f).coerceAtMost(160f)))
                },
                onStop = { autoScroll = false },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = navBottomDp + 28.dp)
            )
        }

        // Low battery suggestion
        if (showPill) {
            PowerPill(
                level = battery.level,
                palette = palette,
                onEnable = { onSettingsChange(settings.copy(powerSaving = true)) },
                onDismiss = { pillDismissed = true },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = statusTopDp + (if (immersive) 12.dp else 66.dp))
            )
        }

        // Side panel: contents, highlights, bookmarks
        if (showSidebar) {
            Sidebar(
                palette = palette,
                tab = sidebarTab,
                onTab = { sidebarTab = it },
                toc = toc,
                tocProgress = tocProgress,
                curOffset = ch.start,
                onTocJump = { goTo(it) },
                highlights = highlights.sortedBy { it.start },
                bookmarks = bookmarks.sortedBy { it.offset },
                source = source,
                onJump = { goTo(it) },
                onDeleteHighlight = { h -> commit(highlights.filter { it.id != h.id }) },
                onDeleteBookmark = { b ->
                    val list = bookmarks.filter { it.id != b.id }
                    bookmarks = list
                    bookmarkStore.save(docKey, list)
                },
                onExport = {
                    shareText(context, book.displayTitle(), exportMarkdown(book.displayTitle(), source, highlights))
                },
                onClose = { showSidebar = false }
            )
        }

        // Comfort filters. They sit on top but never take touches.
        if (settings.warmth > 0f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0xFFFF9A3D).copy(alpha = settings.warmth * 0.28f))
            )
        }
        if (settings.dim > 0f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = settings.dim * 0.7f))
            )
        }
    }

    val target = noteTarget
    if (target != null) {
        AlertDialog(
            onDismissRequest = { noteTarget = null },
            title = { Text("Note") },
            text = {
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    commit(highlights.map { if (it.id == target.id) it.copy(note = noteText) else it })
                    noteTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { noteTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ReaderHeader(
    title: String,
    chapterTitle: String,
    palette: ReaderPalette,
    barAlpha: Float,
    bookmarked: Boolean,
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onBookmark: () -> Unit,
    onContents: () -> Unit,
    onSettings: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(palette.bg.copy(alpha = barAlpha))
            .blockTouches()
    ) {
        Row(
            Modifier
                .statusBarsPadding()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBtn(Ic.Back, palette.fg, onBack)
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    color = palette.fg,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (chapterTitle.isNotBlank()) {
                    Text(
                        chapterTitle,
                        color = palette.fg.copy(alpha = 0.6f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconBtn(Ic.Search, palette.fg, onSearch)
            IconBtn(
                if (bookmarked) Ic.BookmarkFilled else Ic.Bookmark,
                if (bookmarked) palette.accent else palette.fg,
                onBookmark
            )
            IconBtn(Ic.List, palette.fg, onContents)
            IconBtn(Ic.Settings, palette.fg, onSettings)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(palette.fg.copy(alpha = 0.08f))
        )
    }
}

@Composable
private fun FindBar(
    query: String,
    onQuery: (String) -> Unit,
    count: Int,
    index: Int,
    progress: Float,
    palette: ReaderPalette,
    barAlpha: Float,
    onClose: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(
        Modifier
            .fillMaxWidth()
            .background(palette.bg.copy(alpha = barAlpha))
            .blockTouches()
    ) {
        Row(
            Modifier
                .statusBarsPadding()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBtn(Ic.Back, palette.fg, onClose)
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = TextStyle(color = palette.fg, fontSize = 16.sp),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focus),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text("Search in book", color = palette.fg.copy(alpha = 0.45f), fontSize = 16.sp)
                        }
                        inner()
                    }
                }
            )
            Text(
                if (count == 0) "0" else "${index + 1} / $count",
                color = palette.fg.copy(alpha = 0.6f),
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            IconBtn(Ic.ChevronLeft, palette.fg, onPrev)
            IconBtn(Ic.ChevronRight, palette.fg, onNext)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(palette.fg.copy(alpha = 0.08f))
        ) {
            if (progress < 1f) {
                Box(
                    Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(palette.accent)
                )
            }
        }
    }
}

// The reSilo rail: reading position, chapter ticks, highlights as dots, bookmarks as diamonds.
@Composable
private fun BookRail(
    value: Float,
    chapterMarks: List<Float>,
    hlMarks: List<Pair<Float, Long>>,
    bmMarks: List<Float>,
    palette: ReaderPalette,
    onScrub: (Float) -> Unit,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrubCb by rememberUpdatedState(onScrub)
    val seekCb by rememberUpdatedState(onSeek)
    var last by remember { mutableStateOf(value) }
    Canvas(
        modifier
            .fillMaxWidth()
            .height(46.dp)
            .pointerInput(Unit) {
                detectTapGestures { off -> seekCb((off.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { off ->
                        last = (off.x / size.width).coerceIn(0f, 1f)
                        scrubCb(last)
                    },
                    onDragEnd = { seekCb(last) },
                    onDragCancel = { seekCb(last) },
                    onDrag = { change, _ ->
                        last = (change.position.x / size.width).coerceIn(0f, 1f)
                        scrubCb(last)
                    }
                )
            }
    ) {
        val w = size.width
        val cy = size.height / 2f
        val track = 3.dp.toPx()
        drawLine(
            palette.fg.copy(alpha = 0.18f),
            Offset(0f, cy),
            Offset(w, cy),
            strokeWidth = track,
            cap = StrokeCap.Round
        )
        drawLine(
            palette.accent,
            Offset(0f, cy),
            Offset(w * value, cy),
            strokeWidth = track,
            cap = StrokeCap.Round
        )
        chapterMarks.forEach { m ->
            val x = w * m
            drawLine(
                palette.fg.copy(alpha = 0.35f),
                Offset(x, cy - 5.dp.toPx()),
                Offset(x, cy + 5.dp.toPx()),
                strokeWidth = 1.dp.toPx()
            )
        }
        hlMarks.forEach { (m, c) ->
            drawCircle(Color(c), radius = 3.dp.toPx(), center = Offset(w * m, cy - 14.dp.toPx()))
        }
        bmMarks.forEach { m ->
            val x = w * m
            val path = Path()
            path.moveTo(x, cy + 8.dp.toPx())
            path.lineTo(x + 3.5.dp.toPx(), cy + 12.dp.toPx())
            path.lineTo(x, cy + 16.dp.toPx())
            path.lineTo(x - 3.5.dp.toPx(), cy + 12.dp.toPx())
            path.close()
            drawPath(path, palette.accent)
        }
        drawCircle(palette.bg, radius = 10.dp.toPx(), center = Offset(w * value, cy))
        drawCircle(palette.accent, radius = 6.5.dp.toPx(), center = Offset(w * value, cy))
    }
}

@Composable
private fun ReaderFooter(
    scroll: ScrollState,
    chapters: List<ChapterInfo>,
    chapter: Int,
    total: Int,
    palette: ReaderPalette,
    barAlpha: Float,
    chapterMarks: List<Float>,
    hlMarks: List<Pair<Float, Long>>,
    bmMarks: List<Float>,
    onSeek: (Float) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit
) {
    val cc = chapters[chapter.coerceIn(0, chapters.size - 1)]
    val pos = if (scroll.maxValue > 0) scroll.value.toFloat() / scroll.maxValue else 0f
    val overall = overallOf(scroll, chapters, chapter, total)
    var scrub by remember { mutableStateOf<Float?>(null) }
    var showBook by remember { mutableStateOf(false) }
    val shown = scrub ?: overall
    val remChapter = (1f - pos) * (cc.end - cc.start)
    val remBook = (1f - shown) * total
    val label = when {
        chapters.size == 1 || cc.title.isBlank() -> "${fmtLeft(remBook)} left"
        showBook -> "${fmtLeft(remBook)} left in book"
        else -> "${fmtLeft(remChapter)} left in chapter"
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(palette.bg.copy(alpha = barAlpha))
            .blockTouches()
            .navigationBarsPadding()
            .padding(top = 8.dp, bottom = 4.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                label,
                color = palette.fg.copy(alpha = 0.6f),
                fontSize = 12.sp,
                modifier = Modifier.clickable { showBook = !showBook }
            )
            Text(
                "${(shown * 100).toInt()}%",
                color = palette.fg.copy(alpha = 0.6f),
                fontSize = 12.sp
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Ic.ChevronLeft, palette.fg, onPrev)
            Box(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
            ) {
                BookRail(
                    value = shown,
                    chapterMarks = chapterMarks,
                    hlMarks = hlMarks,
                    bmMarks = bmMarks,
                    palette = palette,
                    onScrub = { scrub = it },
                    onSeek = {
                        scrub = null
                        onSeek(it)
                    }
                )
            }
            IconBtn(Ic.ChevronRight, palette.fg, onNext)
        }
    }
}

@Composable
private fun ReaderInfo(
    scroll: ScrollState,
    chapters: List<ChapterInfo>,
    chapter: Int,
    total: Int,
    palette: ReaderPalette,
    title: String
) {
    val overall = overallOf(scroll, chapters, chapter, total)
    Row(
        Modifier
            .fillMaxWidth()
            .background(palette.bg.copy(alpha = 0.94f))
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            title,
            color = palette.fg.copy(alpha = 0.45f),
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(12.dp))
        Text("${(overall * 100).toInt()}%", color = palette.fg.copy(alpha = 0.45f), fontSize = 11.sp)
    }
}

@Composable
private fun PowerPill(
    level: Int,
    palette: ReaderPalette,
    onEnable: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = palette.surface,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, palette.fg.copy(alpha = 0.12f)),
        modifier = modifier.blockTouches()
    ) {
        Row(
            Modifier.padding(start = 14.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIcon(Ic.Battery, palette.fg, iconSize = 18.dp)
            Spacer(Modifier.width(8.dp))
            Text("Battery $level%", color = palette.fg, fontSize = 13.sp)
            TextButton(
                onClick = onEnable,
                colors = ButtonDefaults.textButtonColors(contentColor = palette.accent),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) { Text("Save power") }
            IconBtn(Ic.Close, palette.fg.copy(alpha = 0.6f), onDismiss, Modifier.size(34.dp))
        }
    }
}

@Composable
private fun AutoScrollPill(
    palette: ReaderPalette,
    onSlower: () -> Unit,
    onFaster: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ButtonDefaults.textButtonColors(contentColor = palette.accent)
    Surface(
        shape = RoundedCornerShape(50),
        color = palette.surface,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, palette.fg.copy(alpha = 0.12f)),
        modifier = modifier.blockTouches()
    ) {
        Row(
            Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBtn(Ic.Pause, palette.fg, onStop)
            Text("Auto-scroll", color = palette.fg, fontSize = 13.sp)
            TextButton(onClick = onSlower, colors = colors) { Text("Slower") }
            TextButton(onClick = onFaster, colors = colors) { Text("Faster") }
        }
    }
}

@Composable
private fun SelectionPopup(
    palette: ReaderPalette,
    activeColor: Long?,
    canDelete: Boolean,
    canLookUp: Boolean,
    onColor: (Long) -> Unit,
    onNote: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onLookUp: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = palette.surface,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, palette.fg.copy(alpha = 0.12f)),
        modifier = modifier.blockTouches()
    ) {
        Row(
            Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            highlightColors.forEach { c ->
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable { onColor(c) },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color(c)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (activeColor != null && activeColor == c) {
                            AppIcon(Ic.Check, Color.Black.copy(alpha = 0.7f), iconSize = 14.dp)
                        }
                    }
                }
            }
            Box(
                Modifier
                    .padding(horizontal = 4.dp)
                    .width(1.dp)
                    .height(22.dp)
                    .background(palette.fg.copy(alpha = 0.15f))
            )
            IconBtn(Ic.Pen, palette.fg, onNote, Modifier.size(38.dp))
            IconBtn(Ic.Copy, palette.fg, onCopy, Modifier.size(38.dp))
            IconBtn(Ic.Share, palette.fg, onShare, Modifier.size(38.dp))
            if (canLookUp) IconBtn(Ic.Search, palette.fg, onLookUp, Modifier.size(38.dp))
            if (canDelete) IconBtn(Ic.Trash, palette.fg, onDelete, Modifier.size(38.dp))
        }
    }
}

@Composable
private fun Sidebar(
    palette: ReaderPalette,
    tab: Int,
    onTab: (Int) -> Unit,
    toc: List<TocEntry>,
    tocProgress: Float,
    curOffset: Int,
    onTocJump: (Int) -> Unit,
    highlights: List<Highlight>,
    bookmarks: List<Bookmark>,
    source: TextSource,
    onJump: (Int) -> Unit,
    onDeleteHighlight: (Highlight) -> Unit,
    onDeleteBookmark: (Bookmark) -> Unit,
    onExport: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(palette.bg)
            .blockTouches()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            listOf("Contents", "Highlights", "Bookmarks").forEachIndexed { i, label ->
                val on = i == tab
                Column(
                    Modifier
                        .weight(1f)
                        .clickable { onTab(i) }
                        .padding(top = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        label,
                        fontSize = 14.sp,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (on) palette.fg else palette.fg.copy(alpha = 0.55f)
                    )
                    Spacer(Modifier.height(10.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(if (on) palette.accent else Color.Transparent)
                    )
                }
            }
            IconBtn(Ic.Close, palette.fg, onClose)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(palette.fg.copy(alpha = 0.1f))
        )

        when (tab) {
            0 -> {
                var filter by remember { mutableStateOf("") }
                val shown = remember(toc.size, filter) {
                    if (filter.isBlank()) toc.toList()
                    else toc.filter { it.title.contains(filter, ignoreCase = true) }
                }
                val cur = remember(toc.size, curOffset) { toc.lastOrNull { it.offset <= curOffset } }
                if (tocProgress < 1f) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(palette.fg.copy(alpha = 0.08f))
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(tocProgress.coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .background(palette.accent)
                        )
                    }
                }
                if (toc.isEmpty()) {
                    if (tocProgress >= 1f) EmptyNote("This file has no chapters.", palette)
                } else {
                    if (toc.size > 25) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 10.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.fg.copy(alpha = 0.07f))
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppIcon(Ic.Search, palette.fg.copy(alpha = 0.55f), iconSize = 18.dp)
                            Spacer(Modifier.width(10.dp))
                            BasicTextField(
                                value = filter,
                                onValueChange = { filter = it },
                                singleLine = true,
                                textStyle = TextStyle(color = palette.fg, fontSize = 15.sp),
                                cursorBrush = SolidColor(palette.accent),
                                modifier = Modifier.weight(1f),
                                decorationBox = { inner ->
                                    Box {
                                        if (filter.isEmpty()) {
                                            Text(
                                                "Filter contents",
                                                color = palette.fg.copy(alpha = 0.45f),
                                                fontSize = 15.sp
                                            )
                                        }
                                        inner()
                                    }
                                }
                            )
                        }
                    }
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                        items(count = shown.size) { i ->
                            val e = shown[i]
                            val isCur = e === cur
                            Text(
                                e.title,
                                color = if (isCur) palette.accent else palette.fg,
                                fontWeight = if (isCur) FontWeight.SemiBold else FontWeight.Normal,
                                fontSize = if (e.level == 0) 15.sp else 14.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onTocJump(e.offset) }
                                    .padding(
                                        start = 20.dp + 16.dp * e.level,
                                        end = 20.dp,
                                        top = 12.dp,
                                        bottom = 12.dp
                                    )
                            )
                        }
                    }
                }
            }
            1 -> {
                if (highlights.isEmpty()) {
                    EmptyNote("No highlights yet. Select text to add one.", palette)
                } else {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("${highlights.size} highlights", color = palette.fg.copy(alpha = 0.6f), fontSize = 13.sp)
                        TextButton(
                            onClick = onExport,
                            colors = ButtonDefaults.textButtonColors(contentColor = palette.accent)
                        ) { Text("Export") }
                    }
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                        items(highlights, key = { it.id }) { h ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { onJump(h.start) }
                                    .padding(start = 20.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(
                                    Modifier
                                        .padding(top = 5.dp)
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(Color(h.color))
                                )
                                Column(
                                    Modifier
                                        .weight(1f)
                                        .padding(horizontal = 14.dp)
                                ) {
                                    Text(
                                        snippetOf(source, h),
                                        color = palette.fg,
                                        fontFamily = UiFonts.display,
                                        fontSize = 15.sp,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (h.note.isNotBlank()) {
                                        Text(
                                            h.note,
                                            color = palette.fg.copy(alpha = 0.65f),
                                            fontSize = 13.sp,
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                    }
                                }
                                IconBtn(Ic.Trash, palette.fg.copy(alpha = 0.6f), { onDeleteHighlight(h) })
                            }
                        }
                    }
                }
            }
            else -> {
                if (bookmarks.isEmpty()) {
                    EmptyNote("No bookmarks yet. Use the bookmark button in the header.", palette)
                } else {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                        items(bookmarks, key = { it.id }) { b ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { onJump(b.offset) }
                                    .padding(start = 20.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        b.label,
                                        color = palette.fg,
                                        fontFamily = UiFonts.display,
                                        fontSize = 15.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val pct = if (source.length == 0) 0 else (b.offset * 100L / source.length).toInt()
                                    Text(
                                        "$pct%",
                                        color = palette.fg.copy(alpha = 0.55f),
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                }
                                IconBtn(Ic.Trash, palette.fg.copy(alpha = 0.6f), { onDeleteBookmark(b) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyNote(message: String, palette: ReaderPalette) {
    Text(
        message,
        color = palette.fg.copy(alpha = 0.55f),
        fontSize = 14.sp,
        modifier = Modifier.padding(24.dp)
    )
}
