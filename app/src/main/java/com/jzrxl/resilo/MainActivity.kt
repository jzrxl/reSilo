package com.jzrxl.resilo

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {

    private fun displayName(uri: Uri): String {
        return try {
            contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
            } ?: uri.lastPathSegment ?: "Untitled"
        } catch (e: Exception) {
            uri.lastPathSegment ?: "Untitled"
        }
    }

    // Volume keys can turn pages while reading (if enabled in settings)
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val h = ReaderKeys.onVolume
        if (h != null &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP)
        ) {
            return h(if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) 1 else -1)
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (ReaderKeys.onVolume != null &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP)
        ) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        UiFonts.init(applicationContext)

        // Draw behind the system bars
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false

        val coverDir = File(filesDir, "covers").apply { mkdirs() }
        val libraryStore = LibraryStore(applicationContext)
        val settingsStore = SettingsStore(applicationContext)
        val annotationStore = AnnotationStore(applicationContext)
        val bookmarkStore = BookmarkStore(applicationContext)
        val stats = ReadingStats(applicationContext)

        setContent {
            val systemDark = isSystemInDarkTheme()
            var settings by remember { mutableStateOf(settingsStore.load()) }
            val dark = when (settings.appTheme) {
                "dark" -> true
                "light" -> false
                else -> systemDark
            }

            // Ask for the best refresh rate for the current mode
            LaunchedEffect(settings.frameRate, settings.powerSaving) {
                DeviceTuning.applyRefresh(
                    this@MainActivity,
                    if (settings.powerSaving) "low" else settings.frameRate
                )
            }

            ReSiloTheme(dark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    var books by remember { mutableStateOf(libraryStore.load()) }
                    var categories by remember { mutableStateOf(libraryStore.loadCategories()) }
                    var reading by remember { mutableStateOf<Pair<Book, BookContent>?>(null) }
                    var showSettings by remember { mutableStateOf(false) }
                    var fontVersion by remember { mutableStateOf(0) }
                    val fonts = remember(fontVersion) { Fonts.options(applicationContext) }
                    val scope = rememberCoroutineScope()

                    if (reading == null) {
                        SideEffect {
                            val c = WindowCompat.getInsetsController(window, window.decorView)
                            c.isAppearanceLightStatusBars = !dark
                            c.isAppearanceLightNavigationBars = !dark
                        }
                    }

                    fun changeSettings(s: ReaderSettings) {
                        settings = s
                        settingsStore.save(s)
                    }

                    fun updateBooks(list: List<Book>) {
                        books = list
                        libraryStore.save(list)
                    }

                    fun openBook(book: Book) {
                        scope.launch {
                            val content = withContext(Dispatchers.IO) {
                                val c = BookLoader.load(applicationContext, Uri.parse(book.key), book.displayTitle())
                                val bytes = c?.cover
                                if (bytes != null) {
                                    try {
                                        File(coverDir, coverName(book.key)).writeBytes(bytes)
                                    } catch (e: Exception) {
                                    }
                                }
                                c
                            }
                            if (content == null) {
                                Toast.makeText(
                                    this@MainActivity,
                                    "Can't open this file",
                                    Toast.LENGTH_SHORT
                                ).show()
                                return@launch
                            }
                            val opened = book.copy(lastOpened = System.currentTimeMillis(), title = src.title?.takeIf { it.isNotBlank() } ?: book.title)
                            updateBooks(books.map { if (it.key == book.key) opened else it })
                            reading = opened to content
                        }
                    }

                    val picker = rememberLauncherForActivityResult(
                        ActivityResultContracts.OpenDocument()
                    ) { uri ->
                        if (uri != null) {
                            try {
                                contentResolver.takePersistableUriPermission(
                                    uri,
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                                )
                            } catch (e: Exception) {
                            }
                            val key = uri.toString()
                            val existing = books.firstOrNull { it.key == key }
                            val book = existing ?: Book(key, displayName(uri)).also {
                                updateBooks(books + it)
                            }
                            openBook(book)
                        }
                    }

                    val fontPicker = rememberLauncherForActivityResult(
                        ActivityResultContracts.OpenDocument()
                    ) { uri ->
                        if (uri != null) {
                            val id = Fonts.addFromUri(applicationContext, uri)
                            if (id != null) {
                                fontVersion++
                                changeSettings(settings.copy(font = id))
                            } else {
                                Toast.makeText(
                                    this@MainActivity,
                                    "Pick a .ttf or .otf font file",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }

                    val current = reading
                    if (showSettings && current == null) {
                        BackHandler { showSettings = false }
                        SettingsScreen(
                            s = settings,
                            fonts = fonts,
                            onChange = { changeSettings(it) },
                            onAddFont = { fontPicker.launch(arrayOf("*/*")) },
                            onBack = { showSettings = false }
                        )
                    } else if (current == null) {
                        LibraryScreen(
                            books = books,
                            categories = categories,
                            coverDir = coverDir,
                            listView = settings.libraryList,
                            statsLine = stats.line(),
                            onToggleView = {
                                changeSettings(settings.copy(libraryList = !settings.libraryList))
                            },
                            onSettings = { showSettings = true },
                            onOpen = { openBook(it) },
                            onAdd = {
                                picker.launch(
                                    arrayOf(
                                        "text/*",
                                        "application/xhtml+xml",
                                        "application/epub+zip",
                                        "application/octet-stream"
                                    )
                                )
                            },
                            onRemove = { b -> updateBooks(books.filter { it.key != b.key }) },
                            onMove = { b, cat ->
                                updateBooks(books.map { if (it.key == b.key) it.copy(category = cat) else it })
                            },
                            onAddCategory = { name ->
                                if (name.isNotBlank() && !categories.contains(name)) {
                                    categories = categories + name
                                    libraryStore.saveCategories(categories)
                                }
                            }
                        )
                    } else {
                        BackHandler { reading = null }
                        ReaderScreen(
                            book = current.first,
                            content = current.second,
                            store = annotationStore,
                            bookmarkStore = bookmarkStore,
                            stats = stats,
                            settings = settings,
                            fonts = fonts,
                            onSettingsChange = { changeSettings(it) },
                            onAddFont = { fontPicker.launch(arrayOf("*/*")) },
                            onProgress = { c, pos, overall ->
                                val chapters = current.second.chapters
                                val title = if (chapters.size > 1) {
                                    chapters[c.coerceIn(0, chapters.size - 1)].title
                                } else ""
                                updateBooks(books.map {
                                    if (it.key == current.first.key) {
                                        it.copy(chapter = c, pos = pos, progress = overall, chapterTitle = title)
                                    } else it
                                })
                            },
                            onBack = { reading = null }
                        )
                    }
                }
            }
        }
    }
}