package com.omarchy.launcher.data

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap

data class AppEntry(
    val packageName: String,
    val activityName: String,
    val label: String,
    val sortSection: Char
) {
    val key: String get() = "$packageName/$activityName"
}

class AppRepository(private val context: Context) {
    private val pm: PackageManager = context.packageManager
    private val iconCache = ConcurrentHashMap<String, ImageBitmap>()
    private val cacheFile = File(context.filesDir, "oma_apps_cache.json")

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = _apps.asStateFlow()

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            if (action == Intent.ACTION_PACKAGE_ADDED ||
                action == Intent.ACTION_PACKAGE_REMOVED ||
                action == Intent.ACTION_PACKAGE_CHANGED ||
                action == Intent.ACTION_PACKAGE_REPLACED
            ) {
                val pkg = intent.data?.schemeSpecificPart
                if (pkg != null) {
                    iconCache.keys.filter { it.startsWith("$pkg/") }.forEach { iconCache.remove(it) }
                }
                refreshSync()
            }
        }
    }

    fun registerPackageReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(packageReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(packageReceiver, filter)
        }
    }

    fun unregisterPackageReceiver() {
        runCatching { context.unregisterReceiver(packageReceiver) }
    }

    suspend fun loadApps(): List<AppEntry> = withContext(Dispatchers.IO) {
        val cached = readCachedApps()
        if (cached.isNotEmpty() && _apps.value.isEmpty()) {
            _apps.value = cached
        }
        refreshSync()
    }

    suspend fun preloadIcons(apps: List<AppEntry>) = withContext(Dispatchers.IO) {
        apps.forEach { app ->
            if (!iconCache.containsKey(app.key)) {
                getIcon(app)
            }
        }
    }

    fun refreshSync(): List<AppEntry> {
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }

        val selfPkg = context.packageName
        val entries = resolved
            .asSequence()
            .filter { it.activityInfo != null && it.activityInfo.packageName != selfPkg }
            .map { info ->
                val label = info.loadLabel(pm).toString().trim().ifEmpty { info.activityInfo.packageName }
                AppEntry(
                    packageName = info.activityInfo.packageName,
                    activityName = info.activityInfo.name,
                    label = label,
                    sortSection = computeSortSection(label)
                )
            }
            .distinctBy { it.key }
            .sortedWith(compareBy<AppEntry> { if (it.sortSection == '#') 1 else 0 }
                .thenBy { normalizeForSort(it.label) })
            .toList()

        _apps.value = entries
        writeCachedApps(entries)
        return entries
    }

    fun getCachedIcon(app: AppEntry): ImageBitmap? = iconCache[app.key]

    suspend fun loadIconAsync(app: AppEntry): ImageBitmap? {
        iconCache[app.key]?.let { return it }
        return withContext(Dispatchers.IO) { getIcon(app) }
    }

    fun getIcon(app: AppEntry): ImageBitmap? {
        iconCache[app.key]?.let { return it }
        return try {
            val cn = ComponentName(app.packageName, app.activityName)
            val drawable = pm.getActivityIcon(cn)
            val bmp = drawableToBitmap(drawable, 112)
            val img = bmp.asImageBitmap()
            iconCache[app.key] = img
            img
        } catch (_: Exception) {
            null
        }
    }

    private fun readCachedApps(): List<AppEntry> {
        if (!cacheFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(cacheFile.readText())
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val label = o.getString("l")
                    add(
                        AppEntry(
                            packageName = o.getString("p"),
                            activityName = o.getString("a"),
                            label = label,
                            sortSection = computeSortSection(label)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeCachedApps(entries: List<AppEntry>) {
        runCatching {
            val arr = JSONArray()
            entries.forEach { e ->
                arr.put(JSONObject().apply {
                    put("p", e.packageName)
                    put("a", e.activityName)
                    put("l", e.label)
                })
            }
            cacheFile.writeText(arr.toString())
        }
    }

    fun launchApp(app: AppEntry): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                component = ComponentName(app.packageName, app.activityName)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openAppInfo(packageName: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(intent) }
    }

    fun uninstallApp(packageName: String) {
        val intent = Intent(Intent.ACTION_DELETE).apply {
            data = Uri.fromParts("package", packageName, null)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(intent) }
    }

    fun suggestDefaultFavorites(allApps: List<AppEntry>): List<String> {
        val preferredLabels = listOf(
            listOf("phone", "telefone", "dialer"),
            listOf("messages", "mensagens", "whatsapp", "telegram"),
            listOf("chrome", "firefox", "brave", "browser", "navegador"),
            listOf("camera", "câmera"),
            listOf("spotify", "youtube music", "music", "música"),
            listOf("settings", "configurações", "termux")
        )
        val picked = mutableListOf<String>()
        for (keywords in preferredLabels) {
            val found = allApps.firstOrNull { app ->
                app.key !in picked && keywords.any { kw -> app.label.lowercase().contains(kw) }
            }
            if (found != null) picked.add(found.key)
        }
        if (picked.size < 5) {
            allApps.filter { it.key !in picked }.take(5 - picked.size).forEach { picked.add(it.key) }
        }
        return picked
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return Bitmap.createScaledBitmap(drawable.bitmap, sizePx, sizePx, true)
        }
        val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: sizePx
        val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: sizePx
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return if (width != sizePx || height != sizePx) {
            Bitmap.createScaledBitmap(bitmap, sizePx, sizePx, true)
        } else {
            bitmap
        }
    }

    companion object {
        fun normalizeForSort(label: String): String {
            val nfd = Normalizer.normalize(label, Normalizer.Form.NFD)
            return nfd.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "").lowercase()
        }

        fun computeSortSection(label: String): Char {
            val clean = normalizeForSort(label).trimStart()
            val first = clean.firstOrNull() ?: return '#'
            return if (first in 'a'..'z') first.uppercaseChar() else '#'
        }
    }
}
