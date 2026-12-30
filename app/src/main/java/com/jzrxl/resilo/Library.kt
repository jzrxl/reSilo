@file:OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)

package com.jzrxl.resilo

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Book(
    val key: String,
    val title: String,
    val progress: Float = 0f,
    val lastOpened: Long = 0L,
    val chapter: Int = 0,
    val pos: Float = 0f,
    val category: String = "",
    val chapterTitle: String = ""
)

fun Book.displayTitle(): String = title.substringBeforeLast('.', title).replace('_', ' ')

fun coverName(key: String): String = key.hashCode().toUInt().toString(16) + ".img"

class LibraryStore(private val context: Context) {

    private val file: File
        get() = File(context.filesDir, "library.json")
    private val catFile: File
        get() = File(context.filesDir, "categories.json")

    fun load(): List<Book> {
        if (!file.exists()) return emptyList()
        return try {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val progress = o.optDouble("progress", 0.0).toFloat()
                Book(
                    key = o.getString("key"),
                    title = o.getString("title"),
                    progress = progress,
                    lastOpened = o.optLong("lastOpened", 0L),
                    chapter = o.optInt("chapter", 0),
                    pos = o.optDouble("pos", progress.toDouble()).toFloat(),
                    category = o.optString("category", ""),
                    chapterTitle = o.optString("chapterTitle", "")
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun save(list: List<Book>) {
        val arr = JSONArray()
        list.forEach { b ->
            arr.put(
                JSONObject()
                    .put("key", b.key)
                    .put("title", b.title)
                    .put("progress", b.progress.toDouble())
                    .put("lastOpened", b.lastOpened)
                    .put("chapter", b.chapter)
                    .put("pos", b.pos.toDouble())
                    .put("category", b.category)
                    .put("chapterTitle", b.chapterTitle)
            )
        }
        file.writeText(arr.toString())
    }

    fun loadCategories(): List<String> {
        if (!catFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(catFile.readText())
            (0 until arr.length()).map { arr.getString(it) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveCategories(list: List<String>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        catFile.writeText(arr.toString())
    }
}

fun decodeCover(file: File, targetWidth: Int = 360): ImageBitmap? {
    if (!file.exists()) return null
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= targetWidth) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeFile(file.path, opts)?.asImageBitmap()
    } catch (e: Exception) {
        null
    }
}

@Composable
fun BookCover(book: Book, coverDir: File, modifier: Modifier = Modifier) {
    val bitmap by produceState<ImageBitmap?>(null, book.key) {
        value = withContext(Dispatchers.IO) { decodeCover(File(coverDir, coverName(book.key))) }
    }
    val hue = ((book.key.hashCode() and 0x7fffffff) % 360).toFloat()
    Box(
        modifier
            .aspectRatio(2f / 3f)
            .clip(RoundedCornerShape(6.dp))
            .background(Color.hsv(hue, 0.30f, 0.36f))
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    Modifier
                        .width(18.dp)
                        .height(2.dp)
                        .background(Color.White.copy(alpha = 0.55f))
                )
                Text(
                    book.displayTitle(),
                    color = Color.White.copy(alpha = 0.92f),
                    fontFamily = UiFonts.display,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        // Spine shading, so covers read as books
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .width(8.dp)
                .fillMaxHeight()
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Black.copy(alpha = 0.30f), Color.Transparent)
                    )
                )
        )
        if (book.progress > 0.005f) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Color.Black.copy(alpha = 0.35f))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(book.progress.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(Color.White.copy(alpha = 0.9f))
                )
            }
        }
    }
}

@Composable
private fun Bar(progress: Float, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    ) {
        Box(
            Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.primary)
        )
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .clip(shape)
            .background(if (selected) scheme.primaryContainer else Color.Transparent)
            .border(1.dp, if (selected) Color.Transparent else scheme.outline, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(
            label,
            fontSize = 13.sp,
            color = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant
        )
    }
}

@Composable
fun LibraryScreen(
    books: List<Book>,
    categories: List<String>,
    coverDir: File,
    listView: Boolean,
    statsLine: String,
    onToggleView: () -> Unit,
    onSettings: () -> Unit,
    onOpen: (Book) -> Unit,
    onAdd: () -> Unit,
    onRemove: (Book) -> Unit,
    onMove: (Book, String) -> Unit,
    onAddCategory: (String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var selectedCat by remember { mutableStateOf("") }
    var optionsFor by remember { mutableStateOf<Book?>(null) }
    var showNewCat by remember { mutableStateOf(false) }
    var newCatName by remember { mutableStateOf("") }

    val shown = books
        .filter {
            (selectedCat.isEmpty() || it.category == selectedCat) &&
                (query.isBlank() || it.displayTitle().contains(query, ignoreCase = true))
        }
        .sortedByDescending { it.lastOpened }
    val hero = if (!searching && selectedCat.isEmpty()) {
        books.filter { it.lastOpened > 0L && it.progress < 0.995f }.maxByOrNull { it.lastOpened }
    } else null

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 4.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LogoMark(34.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    "reSilo",
                    fontFamily = UiFonts.display,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                IconBtn(Ic.Search, scheme.onBackground, {
                    searching = !searching
                    if (!searching) query = ""
                })
                IconBtn(if (listView) Ic.Grid else Ic.List, scheme.onBackground, onToggleView)
                IconBtn(Ic.Settings, scheme.onBackground, onSettings)
            }
            if (statsLine.isNotBlank()) {
                Text(
                    statsLine,
                    fontSize = 12.sp,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, top = 2.dp)
                )
            }

            if (searching) {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(scheme.surfaceVariant)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppIcon(Ic.Search, scheme.onSurfaceVariant, iconSize = 18.dp)
                    Spacer(Modifier.width(10.dp))
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = scheme.onSurface, fontSize = 16.sp),
                        cursorBrush = SolidColor(scheme.primary),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focus),
                        decorationBox = { inner ->
                            Box {
                                if (query.isEmpty()) {
                                    Text(
                                        "Search your library",
                                        color = scheme.onSurfaceVariant,
                                        fontSize = 16.sp
                                    )
                                }
                                inner()
                            }
                        }
                    )
                }
            }

            Row(
                Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Chip("All", selectedCat.isEmpty()) { selectedCat = "" }
                categories.forEach { c -> Chip(c, selectedCat == c) { selectedCat = c } }
                Chip("New category", false) { showNewCat = true }
            }

            if (books.isEmpty()) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    LogoMark(84.dp)
                    Spacer(Modifier.height(20.dp))
                    Text(
                        "Your library is empty",
                        fontFamily = UiFonts.display,
                        fontSize = 20.sp,
                        color = scheme.onBackground
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Add a text, HTML or EPUB file to begin.",
                        fontSize = 14.sp,
                        color = scheme.onSurfaceVariant
                    )
                }
            } else if (listView) {
                LazyColumn(
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 110.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (hero != null) {
                        item { ContinueCard(hero, coverDir) { onOpen(hero) } }
                    }
                    items(shown, key = { it.key }) { b ->
                        ListBook(b, coverDir, { onOpen(b) }, { optionsFor = b })
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(104.dp),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 110.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    if (hero != null) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            ContinueCard(hero, coverDir) { onOpen(hero) }
                        }
                    }
                    gridItems(shown, key = { it.key }) { b ->
                        GridBook(b, coverDir, { onOpen(b) }, { optionsFor = b })
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = onAdd,
            icon = { AppIcon(Ic.Plus, LocalContentColor.current) },
            text = { Text("Add book") },
            containerColor = scheme.primary,
            contentColor = scheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(20.dp)
        )
    }

    val opt = optionsFor
    if (opt != null) {
        AlertDialog(
            onDismissRequest = { optionsFor = null },
            title = {
                Text(
                    opt.displayTitle(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    fontFamily = UiFonts.display
                )
            },
            text = {
                Column {
                    OptionRow("Open") { optionsFor = null; onOpen(opt) }
                    categories.forEach { c ->
                        OptionRow(if (opt.category == c) "In $c" else "Move to $c") {
                            optionsFor = null
                            onMove(opt, c)
                        }
                    }
                    if (opt.category.isNotEmpty()) {
                        OptionRow("Remove from category") { optionsFor = null; onMove(opt, "") }
                    }
                    OptionRow("Remove from library") { optionsFor = null; onRemove(opt) }
                }
            },
            confirmButton = {
                TextButton(onClick = { optionsFor = null }) { Text("Close") }
            }
        )
    }

    if (showNewCat) {
        AlertDialog(
            onDismissRequest = { showNewCat = false },
            title = { Text("New category") },
            text = {
                OutlinedTextField(
                    value = newCatName,
                    onValueChange = { newCatName = it },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onAddCategory(newCatName.trim())
                    newCatName = ""
                    showNewCat = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewCat = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun OptionRow(label: String, onClick: () -> Unit) {
    Text(
        label,
        fontSize = 16.sp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp)
    )
}

@Composable
private fun ContinueCard(book: Book, coverDir: File, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(scheme.surfaceVariant)
            .clickable(onClick = onOpen)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BookCover(book, coverDir, Modifier.width(64.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text("Continue reading", fontSize = 12.sp, color = scheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(
                book.displayTitle(),
                fontFamily = UiFonts.display,
                fontSize = 18.sp,
                lineHeight = 22.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = scheme.onSurface
            )
            if (book.chapterTitle.isNotBlank()) {
                Text(
                    book.chapterTitle,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = scheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(12.dp))
            Bar(book.progress)
            Spacer(Modifier.height(4.dp))
            Text(
                "${(book.progress * 100).toInt()}%",
                fontSize = 12.sp,
                color = scheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun GridBook(book: Book, coverDir: File, onOpen: () -> Unit, onMenu: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.combinedClickable(onClick = onOpen, onLongClick = onMenu)) {
        BookCover(book, coverDir, Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Text(
            book.displayTitle(),
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = scheme.onSurface
        )
        Text(
            if (book.progress > 0.005f) "${(book.progress * 100).toInt()}%" else "New",
            fontSize = 12.sp,
            color = scheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ListBook(book: Book, coverDir: File, onOpen: () -> Unit, onMenu: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onOpen, onLongClick = onMenu),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BookCover(book, coverDir, Modifier.width(48.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                book.displayTitle(),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = scheme.onSurface
            )
            val sub = listOf(book.category, book.chapterTitle).filter { it.isNotBlank() }.joinToString("  ·  ")
            if (sub.isNotEmpty()) {
                Text(
                    sub,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = scheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(8.dp))
            Bar(book.progress)
        }
        Spacer(Modifier.width(12.dp))
        Text(
            "${(book.progress * 100).toInt()}%",
            fontSize = 12.sp,
            color = scheme.onSurfaceVariant
        )
    }
}