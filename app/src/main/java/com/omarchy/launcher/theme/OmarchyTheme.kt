package com.omarchy.launcher.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.omarchy.launcher.R
import org.json.JSONArray
import org.json.JSONObject

val JetBrainsMonoFamily = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold)
)

@Immutable
data class OmarchyPalette(
    val id: String,
    val name: String,
    val source: String,
    val mode: String,
    val accent: Color,
    val selection: Color,
    val muted: Color,
    val background: Color,
    val darkBackground: Color,
    val darkerBackground: Color,
    val lighterBackground: Color,
    val foreground: Color,
    val darkForeground: Color,
    val lightForeground: Color,
    val brightForeground: Color,
    val red: Color,
    val yellow: Color,
    val orange: Color,
    val green: Color,
    val cyan: Color,
    val blue: Color,
    val magenta: Color,
    val wallpaperAsset: String? = null
) {
    val isDark: Boolean get() = mode.lowercase() != "light"

    companion object {
        val FallbackTokyoNight = OmarchyPalette(
            id = "tokyo-night",
            name = "Tokyo Night",
            source = "system",
            mode = "dark",
            accent = Color(0xFF7AA2F7),
            selection = Color(0xFF292E42),
            muted = Color(0xFF414868),
            background = Color(0xFF1A1B26),
            darkBackground = Color(0xFF13141C),
            darkerBackground = Color(0xFF0E0E14),
            lighterBackground = Color(0xFF24283B),
            foreground = Color(0xFFA9B1D6),
            darkForeground = Color(0xFF565F89),
            lightForeground = Color(0xFFB4BEE6),
            brightForeground = Color(0xFFC0CAF5),
            red = Color(0xFFF7768E),
            yellow = Color(0xFFE0AF68),
            orange = Color(0xFFEB927B),
            green = Color(0xFF9ECE6A),
            cyan = Color(0xFF449DAB),
            blue = Color(0xFF7AA2F7),
            magenta = Color(0xFFAD8EE6),
            wallpaperAsset = null
        )
    }
}

val LocalOmarchyPalette = staticCompositionLocalOf { OmarchyPalette.FallbackTokyoNight }

object OmarchyThemeLoader {
    fun loadBundledThemes(context: Context): List<OmarchyPalette> {
        return try {
            val raw = context.assets.open("omarchy_themes.json").bufferedReader().use { it.readText() }
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    add(fromJson(array.getJSONObject(i)))
                }
            }
        } catch (_: Exception) {
            listOf(OmarchyPalette.FallbackTokyoNight)
        }
    }

    fun loadCustomThemes(jsonString: String): List<OmarchyPalette> {
        if (jsonString.isBlank()) return emptyList()
        return try {
            val array = JSONArray(jsonString)
            buildList {
                for (i in 0 until array.length()) {
                    add(fromJson(array.getJSONObject(i)))
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun toJsonString(theme: OmarchyPalette): String = toJsonObject(theme).toString()

    fun fromJsonString(jsonString: String): OmarchyPalette? {
        if (jsonString.isBlank()) return null
        return runCatching { fromJson(JSONObject(jsonString)) }.getOrNull()
    }

    fun toJsonArrayString(themes: List<OmarchyPalette>): String {
        val array = JSONArray()
        themes.forEach { t -> array.put(toJsonObject(t)) }
        return array.toString()
    }

    private fun toJsonObject(t: OmarchyPalette): JSONObject = JSONObject().apply {
        put("id", t.id)
        put("name", t.name)
        put("source", t.source)
        put("mode", t.mode)
        put("accent", t.accent.toHex())
        put("selection", t.selection.toHex())
        put("muted", t.muted.toHex())
        put("background", t.background.toHex())
        put("darkBackground", t.darkBackground.toHex())
        put("darkerBackground", t.darkerBackground.toHex())
        put("lighterBackground", t.lighterBackground.toHex())
        put("foreground", t.foreground.toHex())
        put("darkForeground", t.darkForeground.toHex())
        put("lightForeground", t.lightForeground.toHex())
        put("brightForeground", t.brightForeground.toHex())
        put("red", t.red.toHex())
        put("yellow", t.yellow.toHex())
        put("orange", t.orange.toHex())
        put("green", t.green.toHex())
        put("cyan", t.cyan.toHex())
        put("blue", t.blue.toHex())
        put("magenta", t.magenta.toHex())
        if (t.wallpaperAsset != null) put("wallpaperAsset", t.wallpaperAsset)
    }

    /**
     * Parses an Omarchy colors.toml snippet into an [OmarchyPalette].
     */
    fun parseColorsToml(name: String, tomlText: String): OmarchyPalette? {
        val map = mutableMapOf<String, String>()
        tomlText.lineSequence().forEach { rawLine ->
            val line = rawLine.substringBefore('#').trim()
            val eqIdx = line.indexOf('=')
            if (eqIdx > 0) {
                val key = line.substring(0, eqIdx).trim()
                val value = line.substring(eqIdx + 1).trim().trim('"', '\'')
                map[key] = value
            }
        }
        val bgHex = map["background"] ?: return null
        val bg = parseHex(bgHex, Color(0xFF1A1B26))
        val fg = parseHex(map["foreground"], Color(0xFFC0CAF5))
        val mode = map["mode"] ?: if (isDarkColor(bg)) "dark" else "light"
        val cleanName = name.trim().ifEmpty { "Imported Theme" }
        val id = "imported-" + cleanName.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
        return OmarchyPalette(
            id = id,
            name = cleanName,
            source = "imported",
            mode = mode,
            accent = parseHex(map["accent"], parseHex(map["blue"], Color(0xFF7AA2F7))),
            selection = parseHex(map["selection"], parseHex(map["lighter_background"], bg)),
            muted = parseHex(map["muted"], parseHex(map["dark_foreground"], fg.copy(alpha = 0.4f))),
            background = bg,
            darkBackground = parseHex(map["dark_background"], bg),
            darkerBackground = parseHex(map["darker_background"], bg),
            lighterBackground = parseHex(map["lighter_background"], bg),
            foreground = fg,
            darkForeground = parseHex(map["dark_foreground"], fg),
            lightForeground = parseHex(map["light_foreground"], fg),
            brightForeground = parseHex(map["bright_foreground"], fg),
            red = parseHex(map["red"], Color(0xFFF7768E)),
            yellow = parseHex(map["yellow"], Color(0xFFE0AF68)),
            orange = parseHex(map["orange"], parseHex(map["yellow"], Color(0xFFFF9E64))),
            green = parseHex(map["green"], Color(0xFF9ECE6A)),
            cyan = parseHex(map["cyan"], Color(0xFF449DAB)),
            blue = parseHex(map["blue"], Color(0xFF7AA2F7)),
            magenta = parseHex(map["magenta"], Color(0xFFAD8EE6)),
            wallpaperAsset = null
        )
    }

    fun loadWallpaperBitmap(context: Context, assetPath: String?, sampleSize: Int = 1): Bitmap? {
        if (assetPath.isNullOrBlank()) return null
        return try {
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize.coerceAtLeast(1)
            }
            context.assets.open(assetPath).use { BitmapFactory.decodeStream(it, null, opts) }
        } catch (_: Exception) {
            null
        }
    }

    fun createSolidWallpaperBitmap(color: Color): Bitmap {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val argb = android.graphics.Color.argb(
            255,
            (color.red * 255).toInt().coerceIn(0, 255),
            (color.green * 255).toInt().coerceIn(0, 255),
            (color.blue * 255).toInt().coerceIn(0, 255)
        )
        canvas.drawColor(argb)
        return bmp
    }

    private fun fromJson(obj: JSONObject): OmarchyPalette {
        val bg = parseHex(obj.optString("background"), Color(0xFF1A1B26))
        val fg = parseHex(obj.optString("foreground"), Color(0xFFA9B1D6))
        return OmarchyPalette(
            id = obj.optString("id", "custom"),
            name = obj.optString("name", "Custom"),
            source = obj.optString("source", "system"),
            mode = obj.optString("mode", "dark"),
            accent = parseHex(obj.optString("accent"), Color(0xFF7AA2F7)),
            selection = parseHex(obj.optString("selection"), bg),
            muted = parseHex(obj.optString("muted"), fg),
            background = bg,
            darkBackground = parseHex(obj.optString("darkBackground"), bg),
            darkerBackground = parseHex(obj.optString("darkerBackground"), bg),
            lighterBackground = parseHex(obj.optString("lighterBackground"), bg),
            foreground = fg,
            darkForeground = parseHex(obj.optString("darkForeground"), fg),
            lightForeground = parseHex(obj.optString("lightForeground"), fg),
            brightForeground = parseHex(obj.optString("brightForeground"), fg),
            red = parseHex(obj.optString("red"), Color(0xFFF7768E)),
            yellow = parseHex(obj.optString("yellow"), Color(0xFFE0AF68)),
            orange = parseHex(obj.optString("orange"), Color(0xFFEB927B)),
            green = parseHex(obj.optString("green"), Color(0xFF9ECE6A)),
            cyan = parseHex(obj.optString("cyan"), Color(0xFF449DAB)),
            blue = parseHex(obj.optString("blue"), Color(0xFF7AA2F7)),
            magenta = parseHex(obj.optString("magenta"), Color(0xFFAD8EE6)),
            wallpaperAsset = obj.optString("wallpaperAsset", "").ifBlank { null }
        )
    }

    fun parseHex(raw: String?, fallback: Color): Color {
        if (raw.isNullOrBlank()) return fallback
        val cleaned = raw.trim().removePrefix("#").removePrefix("0x")
        return try {
            when (cleaned.length) {
                6 -> Color(("FF$cleaned").toLong(16))
                8 -> Color(cleaned.toLong(16))
                else -> fallback
            }
        } catch (_: Exception) {
            fallback
        }
    }

    private fun isDarkColor(color: Color): Boolean {
        val lum = 0.299f * color.red + 0.587f * color.green + 0.114f * color.blue
        return lum < 0.5f
    }

    private fun Color.toHex(): String {
        val r = (red * 255).toInt().coerceIn(0, 255)
        val g = (green * 255).toInt().coerceIn(0, 255)
        val b = (blue * 255).toInt().coerceIn(0, 255)
        return String.format("#%02x%02x%02x", r, g, b)
    }
}

private val OmarchyTypography = Typography(
    displayLarge = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 48.sp),
    headlineMedium = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp),
    titleMedium = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp),
    bodyLarge = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Normal, fontSize = 15.sp),
    bodyMedium = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Normal, fontSize = 13.sp),
    labelSmall = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Normal, fontSize = 11.sp)
)

@Composable
fun OmaLauncherTheme(
    palette: OmarchyPalette,
    content: @Composable () -> Unit
) {
    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.darkerBackground,
            secondary = palette.cyan,
            onSecondary = palette.darkerBackground,
            background = palette.background,
            onBackground = palette.foreground,
            surface = palette.darkBackground,
            onSurface = palette.foreground,
            surfaceVariant = palette.lighterBackground,
            onSurfaceVariant = palette.lightForeground,
            outline = palette.muted,
            error = palette.red
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.background,
            secondary = palette.cyan,
            onSecondary = palette.background,
            background = palette.background,
            onBackground = palette.foreground,
            surface = palette.darkBackground,
            onSurface = palette.foreground,
            surfaceVariant = palette.lighterBackground,
            onSurfaceVariant = palette.lightForeground,
            outline = palette.muted,
            error = palette.red
        )
    }

    CompositionLocalProvider(LocalOmarchyPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = OmarchyTypography,
            content = content
        )
    }
}
