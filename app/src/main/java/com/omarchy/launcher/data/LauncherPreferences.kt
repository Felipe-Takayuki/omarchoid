package com.omarchy.launcher.data

import android.content.Context
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

enum class IconStyle(val label: String, val tag: String) {
    TINTED("Omarchy Tinted", "TINT"),
    ORIGINAL("Original Icons", "ORIG"),
    TERMINAL("Terminal Text-Only", "TERM")
}

enum class ScrubberSide(val label: String) {
    RIGHT("Right"),
    LEFT("Left")
}

enum class CornerStyle(val label: String, val radius: Dp) {
    SHARP("Sharp (0dp)", 0.dp),
    CRISP("Crisp (4dp)", 4.dp),
    SOFT("Soft (10dp)", 10.dp)
}

data class LauncherSettings(
    val activeThemeId: String = "tokyo-night",
    val favoriteKeys: List<String> = emptyList(),
    val hiddenKeys: Set<String> = emptySet(),
    val favoritesSeeded: Boolean = false,
    val iconStyle: IconStyle = IconStyle.TINTED,
    val showWallpaper: Boolean = true,
    val syncSystemWallpaper: Boolean = true,
    val lastSyncedWallpaperKey: String = "",
    val wallpaperDim: Float = 0.72f,
    val scrubberSide: ScrubberSide = ScrubberSide.RIGHT,
    val cornerStyle: CornerStyle = CornerStyle.CRISP,
    val showInlineNotifications: Boolean = true,
    val showClockSeconds: Boolean = false,
    val customThemesJson: String = "",
    val cachedActiveThemeJson: String = ""
)

class LauncherPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("oma_launcher_prefs", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<LauncherSettings> = _settings.asStateFlow()

    private fun readSettings(): LauncherSettings {
        val favs = decodeList(prefs.getString(KEY_FAVORITES, "[]") ?: "[]")
        val hidden = decodeList(prefs.getString(KEY_HIDDEN, "[]") ?: "[]").toSet()
        val iconStyle = runCatching {
            IconStyle.valueOf(prefs.getString(KEY_ICON_STYLE, IconStyle.TINTED.name)!!)
        }.getOrDefault(IconStyle.TINTED)
        val scrubberSide = runCatching {
            ScrubberSide.valueOf(prefs.getString(KEY_SCRUBBER_SIDE, ScrubberSide.RIGHT.name)!!)
        }.getOrDefault(ScrubberSide.RIGHT)
        val cornerStyle = runCatching {
            CornerStyle.valueOf(prefs.getString(KEY_CORNER_STYLE, CornerStyle.CRISP.name)!!)
        }.getOrDefault(CornerStyle.CRISP)

        return LauncherSettings(
            activeThemeId = prefs.getString(KEY_THEME_ID, "tokyo-night") ?: "tokyo-night",
            favoriteKeys = favs,
            hiddenKeys = hidden,
            favoritesSeeded = prefs.getBoolean(KEY_FAVS_SEEDED, false),
            iconStyle = iconStyle,
            showWallpaper = prefs.getBoolean(KEY_SHOW_WALLPAPER, true),
            syncSystemWallpaper = prefs.getBoolean(KEY_SYNC_SYS_WALLPAPER, true),
            lastSyncedWallpaperKey = prefs.getString(KEY_LAST_SYNCED_WP, "") ?: "",
            wallpaperDim = prefs.getFloat(KEY_WALLPAPER_DIM, 0.72f).coerceIn(0.2f, 0.95f),
            scrubberSide = scrubberSide,
            cornerStyle = cornerStyle,
            showInlineNotifications = prefs.getBoolean(KEY_INLINE_NOTIFS, true),
            showClockSeconds = prefs.getBoolean(KEY_CLOCK_SECONDS, false),
            customThemesJson = prefs.getString(KEY_CUSTOM_THEMES, "") ?: "",
            cachedActiveThemeJson = prefs.getString(KEY_CACHED_ACTIVE_THEME, "") ?: ""
        )
    }

    fun update(transform: (LauncherSettings) -> LauncherSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.edit()
            .putString(KEY_THEME_ID, next.activeThemeId)
            .putString(KEY_FAVORITES, encodeList(next.favoriteKeys))
            .putString(KEY_HIDDEN, encodeList(next.hiddenKeys.toList()))
            .putBoolean(KEY_FAVS_SEEDED, next.favoritesSeeded)
            .putString(KEY_ICON_STYLE, next.iconStyle.name)
            .putBoolean(KEY_SHOW_WALLPAPER, next.showWallpaper)
            .putBoolean(KEY_SYNC_SYS_WALLPAPER, next.syncSystemWallpaper)
            .putString(KEY_LAST_SYNCED_WP, next.lastSyncedWallpaperKey)
            .putFloat(KEY_WALLPAPER_DIM, next.wallpaperDim)
            .putString(KEY_SCRUBBER_SIDE, next.scrubberSide.name)
            .putString(KEY_CORNER_STYLE, next.cornerStyle.name)
            .putBoolean(KEY_INLINE_NOTIFS, next.showInlineNotifications)
            .putBoolean(KEY_CLOCK_SECONDS, next.showClockSeconds)
            .putString(KEY_CUSTOM_THEMES, next.customThemesJson)
            .putString(KEY_CACHED_ACTIVE_THEME, next.cachedActiveThemeJson)
            .apply()
    }

    private fun encodeList(items: List<String>): String {
        val array = JSONArray()
        items.forEach { array.put(it) }
        return array.toString()
    }

    private fun decodeList(raw: String): List<String> {
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    add(array.getString(i))
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private companion object {
        const val KEY_THEME_ID = "theme_id"
        const val KEY_FAVORITES = "favorites"
        const val KEY_HIDDEN = "hidden"
        const val KEY_FAVS_SEEDED = "favs_seeded"
        const val KEY_ICON_STYLE = "icon_style"
        const val KEY_SHOW_WALLPAPER = "show_wallpaper"
        const val KEY_SYNC_SYS_WALLPAPER = "sync_sys_wallpaper"
        const val KEY_LAST_SYNCED_WP = "last_synced_wp"
        const val KEY_WALLPAPER_DIM = "wallpaper_dim"
        const val KEY_SCRUBBER_SIDE = "scrubber_side"
        const val KEY_CORNER_STYLE = "corner_style"
        const val KEY_INLINE_NOTIFS = "inline_notifs"
        const val KEY_CLOCK_SECONDS = "clock_seconds"
        const val KEY_CUSTOM_THEMES = "custom_themes"
        const val KEY_CACHED_ACTIVE_THEME = "cached_active_theme"
    }
}
