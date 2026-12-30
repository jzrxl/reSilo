package com.jzrxl.resilo

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class ReaderSettings(
    val fontSize: Float = 18f,
    val lineSpacing: Float = 1.6f,
    val margin: Float = 22f,
    val theme: String = "default",
    val mode: String = "auto",
    val font: String = "arimo",
    val justify: Boolean = false,
    val bionic: Boolean = false,
    val tapScroll: Boolean = true,
    val volumeKeys: Boolean = false,
    val keepOn: Boolean = false,
    val warmth: Float = 0f,
    val dim: Float = 0f,
    val autoScrollSpeed: Float = 40f,
    val frameRate: String = "max",
    val powerSaving: Boolean = false,
    val einkOnSaving: Boolean = true,
    val suggestPower: Boolean = true,
    val appTheme: String = "system",
    val libraryList: Boolean = false
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("reader_settings", Context.MODE_PRIVATE)

    fun load(): ReaderSettings {
        val d = ReaderSettings()
        return ReaderSettings(
            fontSize = prefs.getFloat("fontSize", d.fontSize),
            lineSpacing = prefs.getFloat("lineSpacing", d.lineSpacing),
            margin = prefs.getFloat("margin", d.margin),
            theme = prefs.getString("theme2", d.theme) ?: d.theme,
            mode = prefs.getString("mode", d.mode) ?: d.mode,
            font = prefs.getString("font2", d.font) ?: d.font,
            justify = prefs.getBoolean("justify", d.justify),
            bionic = prefs.getBoolean("bionic", d.bionic),
            tapScroll = prefs.getBoolean("tapScroll", d.tapScroll),
            volumeKeys = prefs.getBoolean("volumeKeys", d.volumeKeys),
            keepOn = prefs.getBoolean("keepOn", d.keepOn),
            warmth = prefs.getFloat("warmth", d.warmth),
            dim = prefs.getFloat("dim", d.dim),
            autoScrollSpeed = prefs.getFloat("autoScrollSpeed", d.autoScrollSpeed),
            frameRate = prefs.getString("frameRate", d.frameRate) ?: d.frameRate,
            powerSaving = prefs.getBoolean("powerSaving", d.powerSaving),
            einkOnSaving = prefs.getBoolean("einkOnSaving", d.einkOnSaving),
            suggestPower = prefs.getBoolean("suggestPower", d.suggestPower),
            appTheme = prefs.getString("appTheme", d.appTheme) ?: d.appTheme,
            libraryList = prefs.getBoolean("libraryList", d.libraryList)
        )
    }

    fun save(s: ReaderSettings) {
        prefs.edit()
            .putFloat("fontSize", s.fontSize)
            .putFloat("lineSpacing", s.lineSpacing)
            .putFloat("margin", s.margin)
            .putString("theme2", s.theme)
            .putString("mode", s.mode)
            .putString("font2", s.font)
            .putBoolean("justify", s.justify)
            .putBoolean("bionic", s.bionic)
            .putBoolean("tapScroll", s.tapScroll)
            .putBoolean("volumeKeys", s.volumeKeys)
            .putBoolean("keepOn", s.keepOn)
            .putFloat("warmth", s.warmth)
            .putFloat("dim", s.dim)
            .putFloat("autoScrollSpeed", s.autoScrollSpeed)
            .putString("frameRate", s.frameRate)
            .putBoolean("powerSaving", s.powerSaving)
            .putBoolean("einkOnSaving", s.einkOnSaving)
            .putBoolean("suggestPower", s.suggestPower)
            .putString("appTheme", s.appTheme)
            .putBoolean("libraryList", s.libraryList)
            .apply()
    }
}

class ReaderTheme(
    val id: String,
    val label: String,
    val light: LongArray, // background, text, accent
    val dark: LongArray
)

val readerThemes = listOf(
    ReaderTheme(
        "default", "Default",
        longArrayOf(0xFFFFFFFF, 0xFF171717, 0xFF0066CC),
        longArrayOf(0xFF222222, 0xFFE0E0E0, 0xFF77BBEE)
    ),
    ReaderTheme(
        "gray", "Gray",
        longArrayOf(0xFFE0E0E0, 0xFF222222, 0xFF4488CC),
        longArrayOf(0xFF444444, 0xFFC6C6C6, 0xFF88CCEE)
    ),
    ReaderTheme(
        "sepia", "Sepia",
        longArrayOf(0xFFF1E8D0, 0xFF5B4636, 0xFF008B8B),
        longArrayOf(0xFF342E25, 0xFFFFD595, 0xFF48D1CC)
    ),
    ReaderTheme(
        "grass", "Grass",
        longArrayOf(0xFFD7DBBD, 0xFF232C16, 0xFF177B4D),
        longArrayOf(0xFF333627, 0xFFD8DEBA, 0xFFA6D608)
    ),
    ReaderTheme(
        "sky", "Sky",
        longArrayOf(0xFFCEDEF5, 0xFF262D48, 0xFF2D53E5),
        longArrayOf(0xFF282E47, 0xFFBABEE1, 0xFFFF646E)
    ),
    ReaderTheme(
        "solarized", "Solarized",
        longArrayOf(0xFFFDF6E3, 0xFF586E75, 0xFF268BD2),
        longArrayOf(0xFF002B36, 0xFF93A1A1, 0xFF268BD2)
    ),
    ReaderTheme(
        "gruvbox", "Gruvbox",
        longArrayOf(0xFFFBF1C7, 0xFF3C3836, 0xFF076678),
        longArrayOf(0xFF282828, 0xFFEBDBB2, 0xFF83A598)
    ),
    ReaderTheme(
        "nord", "Nord",
        longArrayOf(0xFFECEFF4, 0xFF2E3440, 0xFF5E81AC),
        longArrayOf(0xFF2E3440, 0xFFD8DEE9, 0xFF88C0D0)
    ),
    ReaderTheme(
        "contrast", "Contrast",
        longArrayOf(0xFFFFFFFF, 0xFF000000, 0xFF4488CC),
        longArrayOf(0xFF000000, 0xFFFFFFFF, 0xFF88CCEE)
    ),
    ReaderTheme(
        "eink", "E-ink",
        longArrayOf(0xFFEAE8E1, 0xFF161616, 0xFF161616),
        longArrayOf(0xFF1B1B1B, 0xFFD2D2D2, 0xFFD2D2D2)
    )
)

data class ReaderPalette(
    val bg: Color,
    val fg: Color,
    val accent: Color,
    val surface: Color,
    val dark: Boolean
)

fun paletteFor(theme: String, mode: String, systemDark: Boolean): ReaderPalette {
    val def = readerThemes.firstOrNull { it.id == theme } ?: readerThemes[0]
    val dark = when (mode) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }
    val c = if (dark) def.dark else def.light
    val bg = Color(c[0])
    val fg = Color(c[1])
    return ReaderPalette(bg, fg, Color(c[2]), lerp(bg, fg, 0.07f), dark)
}

// Power saving with the e-ink look swaps the theme for the e-ink palette.
fun effectivePalette(s: ReaderSettings, systemDark: Boolean): ReaderPalette =
    if (s.powerSaving && s.einkOnSaving) paletteFor("eink", s.mode, systemDark)
    else paletteFor(s.theme, s.mode, systemDark)

@Composable
fun SettingsContent(
    s: ReaderSettings,
    p: ReaderPalette,
    fonts: List<FontOption>,
    onChange: (ReaderSettings) -> Unit,
    onAddFont: () -> Unit,
    onStartAutoScroll: (() -> Unit)?,
    showApp: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp)
    ) {
        if (showApp) {
            Section("APP", p) {
                Segmented(
                    listOf("system" to "System", "light" to "Light", "dark" to "Dark"),
                    s.appTheme,
                    p
                ) { onChange(s.copy(appTheme = it)) }
            }
        }

        Section("THEME", p) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                readerThemes.forEach { def ->
                    val c = if (p.dark) def.dark else def.light
                    val selected = def.id == s.theme
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color(c[0]))
                                .border(
                                    if (selected) 2.5.dp else 1.dp,
                                    if (selected) p.accent else p.fg.copy(alpha = 0.25f),
                                    CircleShape
                                )
                                .clickable { onChange(s.copy(theme = def.id)) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("A", color = Color(c[1]), fontFamily = UiFonts.display, fontSize = 18.sp)
                        }
                        Text(
                            def.label,
                            color = p.fg.copy(alpha = 0.6f),
                            fontSize = 11.sp,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }
            Segmented(
                listOf("auto" to "Auto", "light" to "Light", "dark" to "Dark"),
                s.mode,
                p
            ) { onChange(s.copy(mode = it)) }
        }

        Section("TEXT", p) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                fonts.forEach { f ->
                    PillChoice(f.label, s.font == f.id, p, f.family) { onChange(s.copy(font = f.id)) }
                }
                PillChoice("Add font", false, p, null) { onAddFont() }
            }
            SliderRow("Size", s.fontSize, 12f..34f, p, { "%.0f".format(it) }) {
                onChange(s.copy(fontSize = it))
            }
            SliderRow("Line spacing", s.lineSpacing, 1.2f..2.4f, p, { "%.1f".format(it) }) {
                onChange(s.copy(lineSpacing = it))
            }
            SliderRow("Margins", s.margin, 8f..48f, p, { "%.0f".format(it) }) {
                onChange(s.copy(margin = it))
            }
            ToggleRow("Justify text", null, s.justify, p) { onChange(s.copy(justify = it)) }
            ToggleRow(
                "Bionic reading",
                "Bolds the start of each word to guide your eyes.",
                s.bionic,
                p
            ) { onChange(s.copy(bionic = it)) }
        }

        Section("COMFORT", p) {
            SliderRow("Warmth", s.warmth, 0f..1f, p, { "${(it * 100).toInt()}%" }) {
                onChange(s.copy(warmth = it))
            }
            SliderRow("Dimming", s.dim, 0f..1f, p, { "${(it * 100).toInt()}%" }) {
                onChange(s.copy(dim = it))
            }
            ToggleRow("Keep screen on", null, s.keepOn, p) { onChange(s.copy(keepOn = it)) }
        }

        Section("NAVIGATION", p) {
            ToggleRow(
                "Tap edges to scroll",
                "Tap the left or right side to move a page. Tap the middle to hide the bars.",
                s.tapScroll,
                p
            ) { onChange(s.copy(tapScroll = it)) }
            ToggleRow("Volume keys turn pages", null, s.volumeKeys, p) {
                onChange(s.copy(volumeKeys = it))
            }
            SliderRow("Auto-scroll speed", s.autoScrollSpeed, 10f..160f, p, { "%.0f".format(it) }) {
                onChange(s.copy(autoScrollSpeed = it))
            }
            if (onStartAutoScroll != null) {
                TextButton(
                    onClick = onStartAutoScroll,
                    colors = ButtonDefaults.textButtonColors(contentColor = p.accent)
                ) { Text("Start auto-scroll") }
            }
        }

        Section("DISPLAY AND POWER", p) {
            Text("Frame rate", color = p.fg, fontSize = 15.sp)
            Segmented(
                listOf("max" to "Smooth", "60" to "60 Hz", "low" to "Lowest"),
                s.frameRate,
                p
            ) { onChange(s.copy(frameRate = it)) }
            Text(
                "Smooth asks for the highest rate your screen supports.",
                color = p.fg.copy(alpha = 0.55f),
                fontSize = 12.sp
            )
            ToggleRow(
                "Power saving",
                "Lowest refresh rate, no animations, and a flat e-ink look.",
                s.powerSaving,
                p
            ) { onChange(s.copy(powerSaving = it)) }
            ToggleRow("E-ink look while saving", null, s.einkOnSaving, p) {
                onChange(s.copy(einkOnSaving = it))
            }
            ToggleRow(
                "Suggest on low battery",
                "Shows a small prompt at 20% or lower.",
                s.suggestPower,
                p
            ) { onChange(s.copy(suggestPower = it)) }
        }

        Spacer(Modifier.size(24.dp))
    }
}

// Full-screen settings, opened from the library.
@Composable
fun SettingsScreen(
    s: ReaderSettings,
    fonts: List<FontOption>,
    onChange: (ReaderSettings) -> Unit,
    onAddFont: () -> Unit,
    onBack: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val p = ReaderPalette(
        scheme.background,
        scheme.onBackground,
        scheme.primary,
        scheme.surfaceVariant,
        scheme.background.luminance() < 0.5f
    )
    Column(
        Modifier
            .fillMaxSize()
            .background(scheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBtn(Ic.Back, scheme.onBackground, onBack)
            Text(
                "Settings",
                color = scheme.onBackground,
                fontFamily = UiFonts.display,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        SettingsContent(
            s = s,
            p = p,
            fonts = fonts,
            onChange = onChange,
            onAddFont = onAddFont,
            onStartAutoScroll = null,
            showApp = true,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun Section(title: String, p: ReaderPalette, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            title,
            color = p.fg.copy(alpha = 0.5f),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp
        )
        content()
    }
}

@Composable
private fun PillChoice(
    label: String,
    selected: Boolean,
    p: ReaderPalette,
    family: FontFamily?,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .clip(shape)
            .background(if (selected) p.accent.copy(alpha = 0.16f) else Color.Transparent)
            .border(1.dp, if (selected) p.accent else p.fg.copy(alpha = 0.2f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp)
    ) {
        Text(
            label,
            color = if (selected) p.accent else p.fg,
            fontSize = 14.sp,
            fontFamily = family
        )
    }
}

@Composable
private fun Segmented(
    options: List<Pair<String, String>>,
    selected: String,
    p: ReaderPalette,
    onSelect: (String) -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, p.fg.copy(alpha = 0.18f), shape)
    ) {
        options.forEach { (id, label) ->
            val on = id == selected
            Box(
                Modifier
                    .weight(1f)
                    .background(if (on) p.accent.copy(alpha = 0.16f) else Color.Transparent)
                    .clickable { onSelect(id) }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    color = if (on) p.accent else p.fg,
                    fontSize = 14.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    hint: String?,
    value: Boolean,
    p: ReaderPalette,
    onChange: (Boolean) -> Unit
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = p.fg, fontSize = 15.sp)
            if (hint != null) {
                Text(
                    hint,
                    color = p.fg.copy(alpha = 0.55f),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = value,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = p.accent,
                checkedTrackColor = p.accent.copy(alpha = 0.35f)
            )
        )
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    p: ReaderPalette,
    format: (Float) -> String,
    onChange: (Float) -> Unit
) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = p.fg, fontSize = 15.sp)
            Text(format(value), color = p.fg.copy(alpha = 0.55f), fontSize = 14.sp)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = p.accent,
                activeTrackColor = p.accent,
                inactiveTrackColor = p.fg.copy(alpha = 0.2f)
            )
        )
    }
}