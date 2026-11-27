package com.omarchy.launcher.ui.screens

import android.content.Intent
import android.provider.AlarmClock
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omarchy.launcher.data.AppEntry
import com.omarchy.launcher.data.LauncherSettings
import com.omarchy.launcher.data.ScrubberSide
import com.omarchy.launcher.notifications.InlineNotification
import com.omarchy.launcher.theme.LocalOmarchyPalette
import com.omarchy.launcher.ui.LauncherController
import com.omarchy.launcher.ui.LauncherSurface
import com.omarchy.launcher.ui.components.OmarchyAlphabetScrubber
import com.omarchy.launcher.ui.components.OmarchyAppIcon
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    controller: LauncherController,
    surface: LauncherSurface
) {
    val palette = LocalOmarchyPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val settings by controller.settings.collectAsState()
    val favoriteApps by controller.favoriteApps.collectAsState()
    val visibleApps by controller.visibleApps.collectAsState()
    val notificationsByPkg by controller.notificationsByPackage.collectAsState()
    val wallpaper by controller.activeWallpaper.collectAsState()
    val batteryPercent by controller.batteryPercent.collectAsState()
    val notifAccessEnabled by controller.notificationAccessEnabled.collectAsState()
    val notifServiceConnected by controller.notificationServiceConnected.collectAsState()

    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(settings.showClockSeconds) {
        while (true) {
            now = LocalDateTime.now()
            delay(if (settings.showClockSeconds) 1000L else 10_000L)
        }
    }

    // Build flat alphabetical index for All Apps + section positions
    val sections = remember(visibleApps) {
        visibleApps.map { it.sortSection }.distinct()
    }
    val allAppsFlatRows = remember(visibleApps) {
        buildList<Any> {
            var currentSec: Char? = null
            visibleApps.forEach { app ->
                if (app.sortSection != currentSec) {
                    currentSec = app.sortSection
                    add(app.sortSection)
                }
                add(app)
            }
        }
    }
    val sectionIndexMap = remember(allAppsFlatRows) {
        buildMap {
            allAppsFlatRows.forEachIndexed { idx, item ->
                if (item is Char) put(item, idx)
            }
        }
    }

    val allAppsListState = rememberLazyListState()
    var activeScrubSection by remember { mutableStateOf<Char?>(null) }
    var contextMenuApp by remember { mutableStateOf<AppEntry?>(null) }

    val statusInsets = WindowInsets.statusBars.asPaddingValues()
    val navInsets = WindowInsets.navigationBars.asPaddingValues()
    val cornerShape = RoundedCornerShape(settings.cornerStyle.radius)

    val favPackages = remember(favoriteApps) { favoriteApps.map { it.packageName }.toSet() }
    val unpinnedNotifApps = remember(visibleApps, notificationsByPkg, favPackages, settings.showInlineNotifications) {
        if (!settings.showInlineNotifications) emptyList()
        else {
            val byPkg = visibleApps.groupBy { it.packageName }
            notificationsByPkg.keys
                .filter { it !in favPackages }
                .mapNotNull { pkg -> byPkg[pkg]?.firstOrNull() }
        }
    }
    val totalUnreadCount = remember(notificationsByPkg) {
        notificationsByPkg.values.sumOf { it.size }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.darkerBackground)
            .pointerInput(surface) {
                var totalDrag = 0f
                detectVerticalDragGestures(
                    onDragStart = { totalDrag = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        totalDrag += dragAmount
                        if (totalDrag < -110f) {
                            totalDrag = 0f
                            controller.openWalker()
                        }
                    }
                )
            }
    ) {
        // Optional Omarchy wallpaper backdrop with calibrated contrast scrim
        if (settings.showWallpaper && wallpaper != null) {
            Image(
                bitmap = wallpaper!!,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.darkerBackground.copy(alpha = settings.wallpaperDim))
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = statusInsets.calculateTopPadding() + 10.dp, bottom = navInsets.calculateBottomPadding() + 8.dp)
        ) {
            // Waybar-inspired top status bar
            WaybarStatusHeader(
                themeId = palette.id,
                batteryPercent = batteryPercent,
                unreadCount = totalUnreadCount,
                cornerShape = cornerShape,
                onThemeClick = { controller.navigateTo(LauncherSurface.THEME_PICKER) },
                onSettingsClick = { controller.navigateTo(LauncherSurface.SETTINGS) }
            )

            // Main Home content area + edge scrubber
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val scrubberPaddingStart = if (settings.scrubberSide == ScrubberSide.LEFT) 44.dp else 18.dp
                val scrubberPaddingEnd = if (settings.scrubberSide == ScrubberSide.RIGHT) 44.dp else 18.dp

                if (surface == LauncherSurface.HOME) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = scrubberPaddingStart,
                            end = scrubberPaddingEnd,
                            top = 14.dp,
                            bottom = 16.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        // Minimal clock & date header
                        item(key = "clock_header") {
                            OmarchyClockHeader(
                                now = now,
                                showSeconds = settings.showClockSeconds,
                                onClockTap = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
                                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                            }
                                        )
                                    }
                                }
                            )
                            Spacer(modifier = Modifier.height(18.dp))
                        }

                        // Subtle inline notification permission / binding prompt if not active
                        if (settings.showInlineNotifications && (!notifAccessEnabled || !notifServiceConnected)) {
                            item(key = "notif_prompt") {
                                val promptText = if (!notifAccessEnabled) {
                                    "Enable notification access for inline alerts"
                                } else {
                                    "Notification service disconnected — tap to rebind"
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 10.dp)
                                        .clip(cornerShape)
                                        .background(palette.background.copy(alpha = 0.85f))
                                        .border(1.dp, palette.yellow.copy(alpha = 0.7f), cornerShape)
                                        .clickable { controller.rebindOrOpenNotificationSettings() }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "[!]",
                                        color = palette.yellow,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = promptText,
                                        color = palette.lightForeground,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }

                        if (favoriteApps.isEmpty()) {
                            item(key = "empty_favs") {
                                Text(
                                    text = "Long-press any app in A–Z to pin favorites here.",
                                    color = palette.darkForeground,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(vertical = 12.dp)
                                )
                            }
                        } else {
                            items(favoriteApps, key = { it.key }) { app ->
                                val notifs = if (settings.showInlineNotifications) {
                                    notificationsByPkg[app.packageName].orEmpty()
                                } else emptyList()
                                OmarchyAppRow(
                                    app = app,
                                    controller = controller,
                                    settings = settings,
                                    notifications = notifs,
                                    isFavorite = true,
                                    onClick = { controller.launchApp(app) },
                                    onLongClick = { contextMenuApp = app }
                                )
                            }
                        }

                        // Unpinned apps that currently have active notifications
                        if (unpinnedNotifApps.isNotEmpty()) {
                            item(key = "inbox_header") {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = "── inbox ──",
                                    color = palette.cyan,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            }
                            items(unpinnedNotifApps, key = { "inbox_${it.key}" }) { app ->
                                val notifs = notificationsByPkg[app.packageName].orEmpty()
                                OmarchyAppRow(
                                    app = app,
                                    controller = controller,
                                    settings = settings,
                                    notifications = notifs,
                                    isFavorite = false,
                                    onClick = { controller.launchApp(app) },
                                    onLongClick = { contextMenuApp = app }
                                )
                            }
                        }

                        // Quick button to view full list
                        item(key = "all_apps_btn") {
                            Spacer(Modifier.height(14.dp))
                            Row(
                                modifier = Modifier
                                    .clip(cornerShape)
                                    .border(1.dp, palette.muted.copy(alpha = 0.55f), cornerShape)
                                    .background(palette.background.copy(alpha = 0.65f))
                                    .clickable {
                                        activeScrubSection = sections.firstOrNull()
                                        controller.navigateTo(LauncherSurface.ALL_APPS)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "ls ~/apps (${visibleApps.size})",
                                    color = palette.darkForeground,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                } else if (surface == LauncherSurface.ALL_APPS) {
                    LazyColumn(
                        state = allAppsListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = scrubberPaddingStart,
                            end = scrubberPaddingEnd,
                            top = 10.dp,
                            bottom = 20.dp
                        )
                    ) {
                        item(key = "back_home_bar") {
                            Row(
                                modifier = Modifier
                                    .padding(bottom = 8.dp)
                                    .clip(cornerShape)
                                    .border(1.dp, palette.muted, cornerShape)
                                    .background(palette.background.copy(alpha = 0.8f))
                                    .clickable {
                                        activeScrubSection = null
                                        controller.navigateTo(LauncherSurface.HOME)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "← ★ favorites",
                                    color = palette.accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        items(
                            items = allAppsFlatRows,
                            key = { item ->
                                when (item) {
                                    is Char -> "sec_$item"
                                    is AppEntry -> item.key
                                    else -> item.hashCode()
                                }
                            }
                        ) { item ->
                            when (item) {
                                is Char -> {
                                    Text(
                                        text = "── $item ────────────",
                                        color = palette.accent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                                    )
                                }
                                is AppEntry -> {
                                    val notifs = if (settings.showInlineNotifications) {
                                        notificationsByPkg[item.packageName].orEmpty()
                                    } else emptyList()
                                    OmarchyAppRow(
                                        app = item,
                                        controller = controller,
                                        settings = settings,
                                        notifications = notifs,
                                        isFavorite = item.key in settings.favoriteKeys,
                                        onClick = { controller.launchApp(item) },
                                        onLongClick = { contextMenuApp = item }
                                    )
                                }
                            }
                        }
                    }
                }

                // Edge alphabet scrubber
                if (sections.isNotEmpty()) {
                    OmarchyAlphabetScrubber(
                        sections = sections,
                        side = settings.scrubberSide,
                        cornerStyle = settings.cornerStyle,
                        activeSection = if (surface == LauncherSurface.HOME) '★' else activeScrubSection,
                        onSelectFavorites = {
                            activeScrubSection = '★'
                            controller.navigateTo(LauncherSurface.HOME)
                        },
                        onSelectSection = { sectionChar ->
                            activeScrubSection = sectionChar
                            if (surface != LauncherSurface.ALL_APPS) {
                                controller.navigateTo(LauncherSurface.ALL_APPS)
                            }
                            val targetRow = sectionIndexMap[sectionChar]
                            if (targetRow != null) {
                                scope.launch {
                                    // +1 accounts for the "← ★ favorites" header item
                                    allAppsListState.scrollToItem(targetRow + 1)
                                }
                            }
                        },
                        modifier = Modifier.align(
                            if (settings.scrubberSide == ScrubberSide.RIGHT) Alignment.CenterEnd else Alignment.CenterStart
                        )
                    )
                }
            }

            // Bottom Walker prompt trigger bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(cornerShape)
                    .background(palette.background.copy(alpha = 0.90f))
                    .border(1.dp, palette.muted.copy(alpha = 0.75f), cornerShape)
                    .clickable { controller.openWalker() }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = ">_ ",
                        color = palette.green,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "walker search or :cmd",
                        color = palette.darkForeground,
                        fontSize = 13.sp
                    )
                }
                Text(
                    text = "[${settings.iconStyle.tag}]",
                    color = palette.cyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Long-press app context sheet
        contextMenuApp?.let { app ->
            val isFav = app.key in settings.favoriteKeys
            val favIdx = settings.favoriteKeys.indexOf(app.key)
            val appNotifs = notificationsByPkg[app.packageName].orEmpty()

            ModalBottomSheet(
                onDismissRequest = { contextMenuApp = null },
                containerColor = palette.darkerBackground,
                contentColor = palette.foreground
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val modalIcon by produceState(
                            initialValue = controller.getCachedAppIcon(app),
                            key1 = app.key
                        ) {
                            if (value == null) value = controller.loadAppIcon(app)
                        }
                        OmarchyAppIcon(
                            label = app.label,
                            bitmap = modalIcon,
                            iconStyle = settings.iconStyle,
                            cornerStyle = settings.cornerStyle,
                            hasUnread = appNotifs.isNotEmpty(),
                            size = 36.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = app.label,
                                color = palette.brightForeground,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = app.packageName,
                                color = palette.darkForeground,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = palette.muted.copy(alpha = 0.5f))

                    ContextActionRow(
                        tag = if (isFav) "[UNPIN]" else "[PIN]",
                        tagColor = palette.accent,
                        label = if (isFav) "Remove from Home favorites" else "Pin to Home favorites",
                        onClick = {
                            controller.toggleFavorite(app)
                            contextMenuApp = null
                        }
                    )

                    if (isFav) {
                        if (favIdx > 0) {
                            ContextActionRow(
                                tag = "[UP]",
                                tagColor = palette.cyan,
                                label = "Move up in favorites",
                                onClick = {
                                    controller.moveFavorite(app, -1)
                                    contextMenuApp = null
                                }
                            )
                        }
                        if (favIdx in 0 until settings.favoriteKeys.lastIndex) {
                            ContextActionRow(
                                tag = "[DOWN]",
                                tagColor = palette.cyan,
                                label = "Move down in favorites",
                                onClick = {
                                    controller.moveFavorite(app, +1)
                                    contextMenuApp = null
                                }
                            )
                        }
                    }

                    if (appNotifs.isNotEmpty()) {
                        ContextActionRow(
                            tag = "[CLEAR]",
                            tagColor = palette.yellow,
                            label = "Dismiss ${appNotifs.size} notification(s)",
                            onClick = {
                                appNotifs.forEach { controller.dismissNotification(it.key) }
                                contextMenuApp = null
                            }
                        )
                    }

                    ContextActionRow(
                        tag = "[INFO]",
                        tagColor = palette.green,
                        label = "App info",
                        onClick = {
                            controller.appRepository.openAppInfo(app.packageName)
                            contextMenuApp = null
                        }
                    )

                    ContextActionRow(
                        tag = "[HIDE]",
                        tagColor = palette.orange,
                        label = "Hide from launcher",
                        onClick = {
                            controller.toggleHidden(app)
                            contextMenuApp = null
                        }
                    )

                    ContextActionRow(
                        tag = "[DEL]",
                        tagColor = palette.red,
                        label = "Uninstall",
                        onClick = {
                            controller.appRepository.uninstallApp(app.packageName)
                            contextMenuApp = null
                        }
                    )

                    Spacer(Modifier.height(20.dp))
                }
            }
        }
    }
}

@Composable
private fun WaybarStatusHeader(
    themeId: String,
    batteryPercent: Int,
    unreadCount: Int,
    cornerShape: RoundedCornerShape,
    onThemeClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    val palette = LocalOmarchyPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Active Omarchy theme pill
        Row(
            modifier = Modifier
                .clip(cornerShape)
                .background(palette.background.copy(alpha = 0.85f))
                .border(1.dp, palette.muted.copy(alpha = 0.7f), cornerShape)
                .clickable(onClick = onThemeClick)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(palette.accent)
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = "omarchy://$themeId",
                color = palette.lightForeground,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Right status modules (notifications + battery + config)
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (unreadCount > 0) {
                Box(
                    modifier = Modifier
                        .clip(cornerShape)
                        .background(palette.background.copy(alpha = 0.85f))
                        .border(1.dp, palette.yellow.copy(alpha = 0.7f), cornerShape)
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "● $unreadCount",
                        color = palette.yellow,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(cornerShape)
                    .background(palette.background.copy(alpha = 0.85f))
                    .border(1.dp, palette.muted.copy(alpha = 0.7f), cornerShape)
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                val batColor = when {
                    batteryPercent <= 20 -> palette.red
                    batteryPercent <= 45 -> palette.yellow
                    else -> palette.green
                }
                Text(
                    text = "$batteryPercent%",
                    color = batColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Box(
                modifier = Modifier
                    .clip(cornerShape)
                    .background(palette.background.copy(alpha = 0.85f))
                    .border(1.dp, palette.muted.copy(alpha = 0.7f), cornerShape)
                    .clickable(onClick = onSettingsClick)
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "⚙ sys",
                    color = palette.cyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun OmarchyClockHeader(
    now: LocalDateTime,
    showSeconds: Boolean,
    onClockTap: () -> Unit
) {
    val palette = LocalOmarchyPalette.current
    val timePattern = if (showSeconds) "HH:mm:ss" else "HH:mm"
    val timeText = remember(now, showSeconds) {
        now.format(DateTimeFormatter.ofPattern(timePattern))
    }
    val dateText = remember(now) {
        now.format(DateTimeFormatter.ofPattern("EEE, dd MMM", Locale.getDefault()))
    }

    Column(
        modifier = Modifier
            .clickable(onClick = onClockTap)
            .padding(vertical = 4.dp)
    ) {
        Text(
            text = timeText,
            color = palette.brightForeground,
            fontSize = 44.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-1).sp
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = dateText,
                color = palette.accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OmarchyAppRow(
    app: AppEntry,
    controller: LauncherController,
    settings: LauncherSettings,
    notifications: List<InlineNotification>,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val palette = LocalOmarchyPalette.current
    val icon by produceState(
        initialValue = controller.getCachedAppIcon(app),
        key1 = app.key
    ) {
        if (value == null) value = controller.loadAppIcon(app)
    }
    val cornerShape = RoundedCornerShape(settings.cornerStyle.radius)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cornerShape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(vertical = 7.dp, horizontal = 4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            OmarchyAppIcon(
                label = app.label,
                bitmap = icon,
                iconStyle = settings.iconStyle,
                cornerStyle = settings.cornerStyle,
                hasUnread = notifications.isNotEmpty(),
                size = 34.dp
            )
            Spacer(modifier = Modifier.width(13.dp))
            Text(
                text = app.label,
                color = if (notifications.isNotEmpty()) palette.brightForeground else palette.foreground,
                fontSize = 16.sp,
                fontWeight = if (isFavorite || notifications.isNotEmpty()) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (notifications.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .clip(cornerShape)
                        .background(palette.selection)
                        .border(1.dp, palette.accent.copy(alpha = 0.7f), cornerShape)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "${notifications.size}",
                        color = palette.accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Inline notification preview
        if (notifications.isNotEmpty()) {
            Spacer(modifier = Modifier.height(5.dp))
            notifications.take(2).forEach { notif ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 47.dp, top = 2.dp)
                        .clip(cornerShape)
                        .background(palette.background.copy(alpha = 0.72f))
                        .border(1.dp, palette.muted.copy(alpha = 0.45f), cornerShape)
                        .clickable { controller.launchNotification(notif) }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .height(22.dp)
                            .background(palette.accent)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        if (notif.title.isNotEmpty()) {
                            Text(
                                text = notif.title,
                                color = palette.lightForeground,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (notif.text.isNotEmpty()) {
                            Text(
                                text = notif.text,
                                color = palette.darkForeground,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (!notif.isOngoing) {
                        Text(
                            text = " ×",
                            color = palette.darkForeground,
                            fontSize = 13.sp,
                            modifier = Modifier
                                .clickable { controller.dismissNotification(notif.key) }
                                .padding(horizontal = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContextActionRow(
    tag: String,
    tagColor: androidx.compose.ui.graphics.Color,
    label: String,
    onClick: () -> Unit
) {
    val palette = LocalOmarchyPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = tag,
            color = tagColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(72.dp)
        )
        Text(
            text = label,
            color = palette.foreground,
            fontSize = 14.sp
        )
    }
}
