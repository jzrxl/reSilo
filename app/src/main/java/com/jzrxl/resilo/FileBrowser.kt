package com.jzrxl.resilo

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale

fun hasFileAccess(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= 30) {
        Environment.isExternalStorageManager()
    } else {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    }
}

private val BOOK_EXT = setOf("pdb", "prc", "epub", "txt", "text", "htm", "html", "xhtml")
private val SCAN_EXT = setOf("pdb", "prc", "epub")

private fun extOf(f: File): String {
    val n = f.name
    val dot = n.lastIndexOf('.')
    return if (dot < 0 || dot == n.length - 1) "" else n.substring(dot + 1).lowercase(Locale.US)
}

private fun isBookFile(f: File): Boolean {
    val e = extOf(f)
    return e.isEmpty() || e in BOOK_EXT
}

private fun fmtSize(b: Long): String = when {
    b < 1024 -> "$b B"
    b < 1024 * 1024 -> "${b / 1024} KB"
    b < 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f MB", b / 1048576.0)
    else -> String.format(Locale.US, "%.2f GB", b / 1073741824.0)
}

private class Place(val label: String, val dir: File)

private class Item(val file: File, val isDir: Boolean, val size: Long, val modified: Long)

@Suppress("DEPRECATION")
private fun placesOf(context: Context): List<Place> {
    val out = ArrayList<Place>()
    out.add(Place("Phone", Environment.getExternalStorageDirectory()))
    val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    if (dl != null && dl.exists()) out.add(Place("Downloads", dl))
    val docs = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
    if (docs != null && docs.exists()) out.add(Place("Documents", docs))
    try {
        val dirs = context.getExternalFilesDirs(null)
        for (i in 1 until dirs.size) {
            val f = dirs[i] ?: continue
            val root = File(f.absolutePath.substringBefore("/Android/"))
            if (root.exists()) out.add(Place("SD card", root))
        }
    } catch (e: Exception) {
    }
    return out
}

private fun walkForBooks(root: File, depth: Int, out: MutableList<Item>, active: () -> Boolean) {
    if (depth > 7 || !active()) return
    val list = root.listFiles() ?: return
    for (f in list) {
        if (!active()) return
        val name = f.name
        if (name.startsWith(".")) continue
        if (f.isDirectory) {
            if (depth == 0 && name == "Android") continue
            walkForBooks(f, depth + 1, out, active)
        } else if (extOf(f) in SCAN_EXT && f.length() > 2048) {
            synchronized(out) { out.add(Item(f, false, f.length(), f.lastModified())) }
        }
    }
}

@Composable
fun FileBrowserScreen(
    onPick: (File) -> Unit,
    onSystemPicker: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val prefs = remember { context.getSharedPreferences("browser", Context.MODE_PRIVATE) }
    var hasAccess by remember { mutableStateOf(hasFileAccess(context)) }

    // Re-check after coming back from the Android settings page
    val lifecycle = (context as? ComponentActivity)?.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) hasAccess = hasFileAccess(context)
        }
        lifecycle?.addObserver(obs)
        onDispose { lifecycle?.removeObserver(obs) }
    }

    val legacyLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasAccess = granted }

    if (!hasAccess) {
        BackHandler { onClose() }
        Column(
            Modifier
                .fillMaxSize()
                .background(scheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
                IconBtn(Ic.Back, scheme.onBackground, onClose)
            }
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                LogoMark(72.dp)
                Spacer(Modifier.height(24.dp))
                Text(
                    "Browse your files",
                    fontFamily = UiFonts.display,
                    fontSize = 22.sp,
                    color = scheme.onBackground
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "reSilo needs access to your files to list the books on your phone.",
                    fontSize = 14.sp,
                    color = scheme.onSurfaceVariant
                )
                Spacer(Modifier.height(24.dp))
                Button(onClick = {
                    if (Build.VERSION.SDK_INT >= 30) {
                        try {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                    Uri.parse("package:" + context.packageName)
                                )
                            )
                        } catch (e: Exception) {
                            context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                        }
                    } else {
                        legacyLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                    }
                }) { Text("Allow access") }
                TextButton(onClick = onSystemPicker) { Text("Use the system picker instead") }
            }
        }
        return
    }

    val places = remember { placesOf(context) }
    val roots = remember(places) { places.filter { it.label == "Phone" || it.label == "SD card" } }
    val phoneRoot = places[0].dir
    var dir by remember {
        val saved = prefs.getString("dir", null)?.let { File(it) }
        mutableStateOf(if (saved != null && saved.isDirectory) saved else phoneRoot)
    }
    var booksOnly by remember { mutableStateOf(true) }
    var sort by remember { mutableStateOf(prefs.getString("sort", "name") ?: "name") }
    var filter by remember { mutableStateOf("") }
    var scanning by remember { mutableStateOf(false) }
    val found = remember { mutableStateListOf<Item>() }
    var scanDone by remember { mutableStateOf(true) }

    LaunchedEffect(dir) { prefs.edit().putString("dir", dir.absolutePath).apply() }
    LaunchedEffect(sort) { prefs.edit().putString("sort", sort).apply() }

    // Scan for every supported book on the phone
    LaunchedEffect(scanning) {
        if (scanning) {
            found.clear()
            scanDone = false
            val acc = ArrayList<Item>()
            val job = launch(Dispatchers.IO) {
                for (r in roots) walkForBooks(r.dir, 0, acc) { isActive }
            }
            var copied = 0
            while (job.isActive) {
                delay(300)
                val part = synchronized(acc) { acc.subList(copied, acc.size).toList() }
                if (part.isNotEmpty()) {
                    found.addAll(part)
                    copied += part.size
                }
            }
            val rest = synchronized(acc) { acc.subList(copied, acc.size).toList() }
            found.addAll(rest)
            scanDone = true
        }
    }

    val atRoot = roots.any { it.dir.absolutePath == dir.absolutePath }
    BackHandler {
        val parent = dir.parentFile
        if (scanning) scanning = false
        else if (!atRoot && parent != null) dir = parent
        else onClose()
    }

    val listing by produceState<List<Item>?>(null, dir, booksOnly) {
        value = null
        value = withContext(Dispatchers.IO) {
            val all = dir.listFiles() ?: emptyArray()
            all.filter { !it.name.startsWith(".") }
                .filter { it.isDirectory || !booksOnly || isBookFile(it) }
                .map { Item(it, it.isDirectory, if (it.isDirectory) 0L else it.length(), it.lastModified()) }
        }
    }

    val base: List<Item> = if (scanning) found.toList() else (listing ?: emptyList())
    val shown = remember(base, sort, filter, scanning) {
        val q = filter.trim()
        val list = if (q.isEmpty()) base else base.filter { it.file.name.contains(q, ignoreCase = true) }
        when (sort) {
            "date" -> list.sortedWith(compareBy<Item>({ !it.isDir }, { -it.modified }))
            "size" -> list.sortedWith(compareBy<Item>({ !it.isDir }, { -it.size }))
            else -> list.sortedWith(compareBy<Item>({ !it.isDir }, { it.file.name.lowercase(Locale.US) }))
        }
    }
    val dateFmt = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }

    Column(
        Modifier
            .fillMaxSize()
            .background(scheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            Modifier.padding(start = 4.dp, end = 8.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBtn(Ic.Back, scheme.onBackground, { if (scanning) scanning = false else onClose() })
            Text(
                if (scanning) "Books on this phone" else "Add a book",
                fontFamily = UiFonts.display,
                fontSize = 21.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onSystemPicker) { Text("System picker") }
        }

        // Search box
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(scheme.surfaceVariant)
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIcon(Ic.Search, scheme.onSurfaceVariant, iconSize = 18.dp)
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = filter,
                onValueChange = { filter = it },
                singleLine = true,
                textStyle = TextStyle(color = scheme.onSurface, fontSize = 15.sp),
                cursorBrush = SolidColor(scheme.primary),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    Box {
                        if (filter.isEmpty()) {
                            Text(
                                if (scanning) "Filter found books" else "Filter this folder",
                                color = scheme.onSurfaceVariant,
                                fontSize = 15.sp
                            )
                        }
                        inner()
                    }
                }
            )
        }

        // Places, scan, filters and sorting
        Row(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BrowserChip("Find all books", scanning) { scanning = !scanning }
            if (!scanning) {
                places.forEach { p ->
                    BrowserChip(p.label, dir.absolutePath == p.dir.absolutePath) { dir = p.dir }
                }
                BrowserChip(if (booksOnly) "Books only" else "All files", false) { booksOnly = !booksOnly }
            }
        }
        Row(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Sort", fontSize = 12.sp, color = scheme.onSurfaceVariant)
            BrowserChip("Name", sort == "name") { sort = "name" }
            BrowserChip("Newest", sort == "date") { sort = "date" }
            BrowserChip("Largest", sort == "size") { sort = "size" }
        }

        // Path as tappable pieces
        if (!scanning) {
            val rootPath = phoneRoot.absolutePath
            val crumbs = ArrayList<Pair<String, File>>()
            var cur: File? = dir
            while (cur != null && cur.absolutePath.length >= rootPath.length) {
                crumbs.add(0, (if (cur.absolutePath == rootPath) "Phone" else cur.name) to cur)
                if (cur.absolutePath == rootPath) break
                cur = cur.parentFile
            }
            Row(
                Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                crumbs.forEachIndexed { i, (label, f) ->
                    if (i > 0) Text("  /  ", fontSize = 12.sp, color = scheme.onSurfaceVariant)
                    Text(
                        label,
                        fontSize = 13.sp,
                        color = if (i == crumbs.size - 1) scheme.onSurface else scheme.primary,
                        fontWeight = if (i == crumbs.size - 1) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.clickable { dir = f }
                    )
                }
            }
        } else {
            Text(
                if (!scanDone) "${found.size} found so far" else "${shown.size} books",
                fontSize = 12.sp,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )
        }

        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (!scanning && !atRoot && dir.parentFile != null) {
                item {
                    BrowserRow("Up one level", "", "", true, scheme.onSurfaceVariant) {
                        dir.parentFile?.let { dir = it }
                    }
                }
            }
            items(shown, key = { it.file.absolutePath }) { e ->
                val ext = extOf(e.file)
                val color = when (ext) {
                    "pdb", "prc" -> scheme.primary
                    "epub" -> Color(0xFFE8795F)
                    else -> scheme.onSurfaceVariant
                }
                val detail = if (e.isDir) {
                    ""
                } else {
                    fmtSize(e.size) + "  ·  " + dateFmt.format(Date(e.modified)) +
                        (if (scanning) "  ·  " + (e.file.parentFile?.name ?: "") else "")
                }
                BrowserRow(
                    e.file.name,
                    detail,
                    if (e.isDir) "" else (if (ext.isEmpty()) "FILE" else ext.uppercase(Locale.US)),
                    e.isDir,
                    if (e.isDir) scheme.primary else color
                ) {
                    if (e.isDir) dir = e.file else onPick(e.file)
                }
            }
            if (shown.isEmpty() && (scanning && scanDone || !scanning && listing != null)) {
                item {
                    Text(
                        if (scanning) "No books found." else "Nothing here.",
                        fontSize = 14.sp,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BrowserChip(label: String, selected: Boolean, onClick: () -> Unit) {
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
private fun BrowserRow(
    name: String,
    detail: String,
    badge: String,
    isDir: Boolean,
    color: Color,
    onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isDir) FolderGlyph(color) else FileGlyph(color)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                name,
                fontSize = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = scheme.onSurface
            )
            if (detail.isNotEmpty()) {
                Text(detail, fontSize = 12.sp, color = scheme.onSurfaceVariant, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
        }
        if (badge.isNotEmpty()) {
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(color.copy(alpha = 0.14f))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(badge, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = color)
            }
        }
    }
}

@Composable
private fun FolderGlyph(color: Color) {
    Canvas(Modifier.size(28.dp)) {
        val w = size.width
        val h = size.height
        val p = Path()
        p.moveTo(0f, h * 0.2f)
        p.lineTo(w * 0.38f, h * 0.2f)
        p.lineTo(w * 0.48f, h * 0.32f)
        p.lineTo(w, h * 0.32f)
        p.lineTo(w, h * 0.82f)
        p.lineTo(0f, h * 0.82f)
        p.close()
        drawPath(p, color)
    }
}

@Composable
private fun FileGlyph(color: Color) {
    Canvas(Modifier.size(28.dp)) {
        val w = size.width
        val h = size.height
        val p = Path()
        p.moveTo(w * 0.2f, h * 0.08f)
        p.lineTo(w * 0.62f, h * 0.08f)
        p.lineTo(w * 0.82f, h * 0.28f)
        p.lineTo(w * 0.82f, h * 0.92f)
        p.lineTo(w * 0.2f, h * 0.92f)
        p.close()
        drawPath(p, color)
        val fold = Path()
        fold.moveTo(w * 0.62f, h * 0.08f)
        fold.lineTo(w * 0.62f, h * 0.28f)
        fold.lineTo(w * 0.82f, h * 0.28f)
        fold.close()
        drawPath(fold, Color.White.copy(alpha = 0.35f))
    }
}
