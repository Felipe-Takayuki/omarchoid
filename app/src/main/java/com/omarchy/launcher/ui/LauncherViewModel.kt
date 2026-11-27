package com.omarchy.launcher.ui

import android.app.WallpaperManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.omarchy.launcher.data.AppEntry
import com.omarchy.launcher.data.AppRepository
import com.omarchy.launcher.data.CornerStyle
import com.omarchy.launcher.data.IconStyle
import com.omarchy.launcher.data.LauncherPreferences
import com.omarchy.launcher.data.LauncherSettings
import com.omarchy.launcher.data.ScrubberSide
import com.omarchy.launcher.notifications.InlineNotification
import com.omarchy.launcher.notifications.NotificationStore
import com.omarchy.launcher.theme.OmarchyPalette
import com.omarchy.launcher.theme.OmarchyThemeLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

enum class LauncherSurface {
    HOME,
    ALL_APPS,
    THEME_PICKER,
    SETTINGS
}

@Stable
class LauncherController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val launchActivityIntent: (Intent) -> Unit = { intent ->
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    },
    private val requestRoleForResult: (Intent) -> Unit = { intent ->
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
) {
    val preferences = LauncherPreferences(context)
    val appRepository = AppRepository(context)

    private val _bundledThemes = MutableStateFlow<List<OmarchyPalette>>(
        listOfNotNull(
            OmarchyThemeLoader.fromJsonString(preferences.settings.value.cachedActiveThemeJson)
        ).ifEmpty { listOf(OmarchyPalette.FallbackTokyoNight) }
    )
    private val wallpaperCache = ConcurrentHashMap<String, ImageBitmap>()
    private val thumbCache = ConcurrentHashMap<String, ImageBitmap>()

    private val _surface = MutableStateFlow(LauncherSurface.HOME)
    val surface: StateFlow<LauncherSurface> = _surface

    private val _walkerOpen = MutableStateFlow(false)
    val walkerOpen: StateFlow<Boolean> = _walkerOpen

    private val _activeWallpaper = MutableStateFlow<ImageBitmap?>(null)
    val activeWallpaper: StateFlow<ImageBitmap?> = _activeWallpaper

    private val _batteryPercent = MutableStateFlow(readBatteryPercent())
    val batteryPercent: StateFlow<Int> = _batteryPercent

    private val _notificationAccessEnabled = MutableStateFlow(NotificationStore.isAccessEnabled(context))
    val notificationAccessEnabled: StateFlow<Boolean> = _notificationAccessEnabled

    private val _isDefaultHome = MutableStateFlow(checkIsDefaultHome())
    val isDefaultHome: StateFlow<Boolean> = _isDefaultHome

    val settings: StateFlow<LauncherSettings> = preferences.settings
    val allApps: StateFlow<List<AppEntry>> = appRepository.apps
    val notificationsByPackage: StateFlow<Map<String, List<InlineNotification>>> = NotificationStore.byPackage
    val notificationServiceConnected: StateFlow<Boolean> = NotificationStore.isConnected

    val allThemes: StateFlow<List<OmarchyPalette>> = combine(_bundledThemes, settings) { bundled, s ->
        val custom = OmarchyThemeLoader.loadCustomThemes(s.customThemesJson)
        bundled + custom
    }.stateIn(scope, SharingStarted.Eagerly, _bundledThemes.value)

    val activePalette: StateFlow<OmarchyPalette> = combine(settings, allThemes) { s, themes ->
        themes.firstOrNull { it.id == s.activeThemeId }
            ?: themes.firstOrNull()
            ?: OmarchyPalette.FallbackTokyoNight
    }.stateIn(
        scope,
        SharingStarted.Eagerly,
        OmarchyThemeLoader.fromJsonString(preferences.settings.value.cachedActiveThemeJson)
            ?: OmarchyPalette.FallbackTokyoNight
    )

    val visibleApps: StateFlow<List<AppEntry>> = combine(allApps, settings) { apps, s ->
        apps.filter { it.key !in s.hiddenKeys }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val favoriteApps: StateFlow<List<AppEntry>> = combine(visibleApps, settings) { apps, s ->
        val byKey = apps.associateBy { it.key }
        s.favoriteKeys.mapNotNull { byKey[it] }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val hiddenApps: StateFlow<List<AppEntry>> = combine(allApps, settings) { apps, s ->
        apps.filter { it.key in s.hiddenKeys }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    init {
        appRepository.registerPackageReceiver()
        NotificationStore.ensureBound(context)
        scope.launch(Dispatchers.IO) {
            _bundledThemes.value = OmarchyThemeLoader.loadBundledThemes(context)
        }
        scope.launch {
            val loaded = appRepository.loadApps()
            if (!preferences.settings.value.favoritesSeeded && loaded.isNotEmpty()) {
                val defaults = appRepository.suggestDefaultFavorites(loaded)
                preferences.update {
                    it.copy(favoriteKeys = defaults, favoritesSeeded = true)
                }
            }
            val currentFavs = favoriteApps.value
            if (currentFavs.isNotEmpty()) {
                appRepository.preloadIcons(currentFavs)
            }
        }
        scope.launch {
            activePalette.collect { palette ->
                val serialized = OmarchyThemeLoader.toJsonString(palette)
                if (preferences.settings.value.cachedActiveThemeJson != serialized) {
                    preferences.update { it.copy(cachedActiveThemeJson = serialized) }
                }
                loadWallpaperFor(palette)
                val s = preferences.settings.value
                val syncKey = "${palette.id}:${s.showWallpaper}"
                if (s.syncSystemWallpaper && s.lastSyncedWallpaperKey != syncKey) {
                    syncSystemWallpaper(palette, s.showWallpaper, syncKey)
                }
            }
        }
    }

    fun refreshSystemStatus() {
        _batteryPercent.value = readBatteryPercent()
        val accessEnabled = NotificationStore.isAccessEnabled(context)
        _notificationAccessEnabled.value = accessEnabled
        _isDefaultHome.value = checkIsDefaultHome()
        if (accessEnabled) {
            NotificationStore.ensureBound(context)
            NotificationStore.refreshFromService()
        }
    }

    fun rebindOrOpenNotificationSettings() {
        if (NotificationStore.isAccessEnabled(context)) {
            NotificationStore.ensureBound(context)
            NotificationStore.refreshFromService()
            if (!NotificationStore.isConnected.value) {
                NotificationStore.openAccessSettings(context)
            }
        } else {
            NotificationStore.openAccessSettings(context)
        }
    }

    fun onHomePressed() {
        _walkerOpen.value = false
        _surface.value = LauncherSurface.HOME
    }

    fun navigateTo(surface: LauncherSurface) {
        _surface.value = surface
    }

    fun openWalker() {
        _walkerOpen.value = true
    }

    fun closeWalker() {
        _walkerOpen.value = false
    }

    fun selectTheme(themeId: String) {
        preferences.update { it.copy(activeThemeId = themeId) }
    }

    fun importCustomToml(name: String, tomlText: String): Result<OmarchyPalette> {
        val parsed = OmarchyThemeLoader.parseColorsToml(name, tomlText)
            ?: return Result.failure(IllegalArgumentException("Could not find 'background = \"#...\"' in TOML"))
        val existingCustom = OmarchyThemeLoader.loadCustomThemes(preferences.settings.value.customThemesJson)
            .filterNot { it.id == parsed.id }
        val updated = existingCustom + parsed
        preferences.update {
            it.copy(
                customThemesJson = OmarchyThemeLoader.toJsonArrayString(updated),
                activeThemeId = parsed.id
            )
        }
        return Result.success(parsed)
    }

    fun toggleFavorite(app: AppEntry) {
        preferences.update { s ->
            val current = s.favoriteKeys.toMutableList()
            if (app.key in current) {
                current.remove(app.key)
            } else {
                current.add(app.key)
            }
            s.copy(favoriteKeys = current, favoritesSeeded = true)
        }
    }

    fun moveFavorite(app: AppEntry, delta: Int) {
        preferences.update { s ->
            val list = s.favoriteKeys.toMutableList()
            val idx = list.indexOf(app.key)
            val target = idx + delta
            if (idx >= 0 && target in list.indices) {
                val item = list.removeAt(idx)
                list.add(target, item)
            }
            s.copy(favoriteKeys = list)
        }
    }

    fun toggleHidden(app: AppEntry) {
        preferences.update { s ->
            val nextHidden = s.hiddenKeys.toMutableSet()
            val nextFavs = s.favoriteKeys.toMutableList()
            if (app.key in nextHidden) {
                nextHidden.remove(app.key)
            } else {
                nextHidden.add(app.key)
                nextFavs.remove(app.key)
            }
            s.copy(hiddenKeys = nextHidden, favoriteKeys = nextFavs)
        }
    }

    fun setIconStyle(style: IconStyle) {
        preferences.update { it.copy(iconStyle = style) }
    }

    fun setScrubberSide(side: ScrubberSide) {
        preferences.update { it.copy(scrubberSide = side) }
    }

    fun setCornerStyle(style: CornerStyle) {
        preferences.update { it.copy(cornerStyle = style) }
    }

    fun setShowWallpaper(enabled: Boolean) {
        preferences.update { it.copy(showWallpaper = enabled) }
    }

    fun setSyncSystemWallpaper(enabled: Boolean) {
        preferences.update { it.copy(syncSystemWallpaper = enabled) }
        if (enabled) {
            syncSystemWallpaperNow()
        }
    }

    fun syncSystemWallpaperNow() {
        val p = activePalette.value
        val s = preferences.settings.value
        val syncKey = "${p.id}:${s.showWallpaper}"
        scope.launch {
            syncSystemWallpaper(p, s.showWallpaper, syncKey)
        }
    }

    fun setWallpaperDim(dim: Float) {
        preferences.update { it.copy(wallpaperDim = dim.coerceIn(0.2f, 0.95f)) }
    }

    fun setShowInlineNotifications(enabled: Boolean) {
        preferences.update { it.copy(showInlineNotifications = enabled) }
    }

    fun setShowClockSeconds(enabled: Boolean) {
        preferences.update { it.copy(showClockSeconds = enabled) }
    }

    fun launchApp(app: AppEntry) {
        _walkerOpen.value = false
        appRepository.launchApp(app)
    }

    fun getCachedAppIcon(app: AppEntry): ImageBitmap? = appRepository.getCachedIcon(app)

    suspend fun loadAppIcon(app: AppEntry): ImageBitmap? = appRepository.loadIconAsync(app)

    suspend fun loadWallpaperThumbnailAsync(assetPath: String?): ImageBitmap? {
        if (assetPath.isNullOrBlank()) return null
        thumbCache[assetPath]?.let { return it }
        val bmp = withContext(Dispatchers.IO) {
            OmarchyThemeLoader.loadWallpaperBitmap(context, assetPath, sampleSize = 4)
        } ?: return null
        val img = bmp.asImageBitmap()
        thumbCache[assetPath] = img
        return img
    }

    fun launchNotification(notification: InlineNotification) {
        NotificationStore.launch(notification)
    }

    fun dismissNotification(key: String) {
        NotificationStore.dismiss(key)
    }

    fun openNotificationAccessSettings() {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        val launched = runCatching { launchActivityIntent(intent) }.isSuccess
        if (!launched) {
            NotificationStore.openAccessSettings(context)
        }
    }

    fun openSelfAppInfo() {
        appRepository.openAppInfo(context.packageName)
    }

    fun hasAutostartSettings(): Boolean {
        val intent = Intent("miui.intent.action.OP_AUTO_START")
        return intent.resolveActivity(context.packageManager) != null
    }

    fun openAutostartSettings() {
        val autostart = Intent("miui.intent.action.OP_AUTO_START")
        if (runCatching { launchActivityIntent(autostart) }.isSuccess) return
        val editor = Intent("miui.intent.action.APP_PERM_EDITOR").apply {
            putExtra("extra_pkgname", context.packageName)
        }
        if (runCatching { launchActivityIntent(editor) }.isSuccess) return
        openSelfAppInfo()
    }

    fun openSystemHomeSettings() {
        val intent = Intent(Settings.ACTION_HOME_SETTINGS)
        val launched = runCatching { launchActivityIntent(intent) }.isSuccess
        if (!launched) {
            runCatching {
                launchActivityIntent(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
            }
        }
    }

    fun openDefaultHomePicker() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_HOME) && !roleManager.isRoleHeld(RoleManager.ROLE_HOME)) {
                val roleIntent = roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME)
                val ok = runCatching { requestRoleForResult(roleIntent) }.isSuccess
                if (ok) return
            }
        }
        openSystemHomeSettings()
    }

    fun checkIsDefaultHome(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_HOME)) {
                return roleManager.isRoleHeld(RoleManager.ROLE_HOME)
            }
        }
        return false
    }

    fun destroy() {
        appRepository.unregisterPackageReceiver()
    }

    private suspend fun loadWallpaperFor(palette: OmarchyPalette) {
        val asset = palette.wallpaperAsset
        if (asset.isNullOrBlank()) {
            _activeWallpaper.value = null
            return
        }
        wallpaperCache[asset]?.let {
            _activeWallpaper.value = it
            return
        }
        val loaded: Bitmap? = withContext(Dispatchers.IO) {
            OmarchyThemeLoader.loadWallpaperBitmap(context, asset)
        }
        val img = loaded?.asImageBitmap()
        if (img != null) {
            wallpaperCache[asset] = img
        }
        _activeWallpaper.value = img
    }

    private suspend fun syncSystemWallpaper(
        palette: OmarchyPalette,
        useThemeWallpaper: Boolean,
        syncKey: String
    ) = withContext(Dispatchers.IO) {
        runCatching {
            val wm = WallpaperManager.getInstance(context)
            val rawBmp = if (useThemeWallpaper && !palette.wallpaperAsset.isNullOrBlank()) {
                OmarchyThemeLoader.loadWallpaperBitmap(context, palette.wallpaperAsset)
            } else {
                null
            }
            val finalBmp = if (rawBmp != null) {
                // Apply subtle dark scrim so Lock Screen clock & Recents remain legible in Omarchy tone
                val mutable = rawBmp.copy(Bitmap.Config.ARGB_8888, true)
                val canvas = Canvas(mutable)
                val bg = palette.darkerBackground
                val scrimPaint = Paint().apply {
                    color = android.graphics.Color.argb(
                        90,
                        (bg.red * 255).toInt().coerceIn(0, 255),
                        (bg.green * 255).toInt().coerceIn(0, 255),
                        (bg.blue * 255).toInt().coerceIn(0, 255)
                    )
                }
                canvas.drawRect(0f, 0f, mutable.width.toFloat(), mutable.height.toFloat(), scrimPaint)
                mutable
            } else {
                OmarchyThemeLoader.createSolidWallpaperBitmap(palette.darkerBackground)
            }
            wm.setBitmap(finalBmp, null, true, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
            preferences.update { it.copy(lastSyncedWallpaperKey = syncKey) }
        }
    }

    private fun readBatteryPercent(): Int {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        return bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: 100
    }
}
