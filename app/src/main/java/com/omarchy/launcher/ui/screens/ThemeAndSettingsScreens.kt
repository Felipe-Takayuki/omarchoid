package com.omarchy.launcher.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omarchy.launcher.data.CornerStyle
import com.omarchy.launcher.data.IconStyle
import com.omarchy.launcher.data.ScrubberSide
import com.omarchy.launcher.theme.LocalOmarchyPalette
import com.omarchy.launcher.theme.OmarchyPalette
import com.omarchy.launcher.ui.LauncherController

private enum class ThemeFilter(val label: String) {
    ALL("All"),
    DARK("Dark"),
    LIGHT("Light"),
    CUSTOM("Custom")
}

@Composable
fun ThemePickerScreen(
    controller: LauncherController,
    onBack: () -> Unit
) {
    val palette = LocalOmarchyPalette.current
    val themes by controller.allThemes.collectAsState()
    val settings by controller.settings.collectAsState()
    var filter by remember { mutableStateOf(ThemeFilter.ALL) }
    var showImportDialog by remember { mutableStateOf(false) }

    val filteredThemes = remember(themes, filter) {
        when (filter) {
            ThemeFilter.ALL -> themes
            ThemeFilter.DARK -> themes.filter { it.isDark }
            ThemeFilter.LIGHT -> themes.filter { !it.isDark }
            ThemeFilter.CUSTOM -> themes.filter { it.source != "system" }
        }
    }

    val statusInsets = WindowInsets.statusBars.asPaddingValues()
    val navInsets = WindowInsets.navigationBars.asPaddingValues()
    val shape = RoundedCornerShape(settings.cornerStyle.radius)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.darkerBackground)
            .padding(
                top = statusInsets.calculateTopPadding() + 8.dp,
                bottom = navInsets.calculateBottomPadding() + 8.dp
            )
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "←",
                    color = palette.accent,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable(onClick = onBack)
                        .padding(end = 12.dp)
                )
                Column {
                    Text(
                        text = "omarchy themes",
                        color = palette.brightForeground,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "active: ${palette.name} (${themes.size} loaded)",
                        color = palette.darkForeground,
                        fontSize = 11.sp
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(shape)
                    .background(palette.selection)
                    .border(1.dp, palette.accent, shape)
                    .clickable { showImportDialog = true }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "+ colors.toml",
                    color = palette.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Filter row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ThemeFilter.entries.forEach { item ->
                val selected = filter == item
                Box(
                    modifier = Modifier
                        .clip(shape)
                        .background(if (selected) palette.selection else palette.background)
                        .border(
                            1.dp,
                            if (selected) palette.accent else palette.muted.copy(alpha = 0.6f),
                            shape
                        )
                        .clickable { filter = item }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = item.label,
                        color = if (selected) palette.accent else palette.foreground,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(filteredThemes, key = { it.id }) { theme ->
                ThemeCard(
                    theme = theme,
                    isActive = theme.id == palette.id,
                    shape = shape,
                    controller = controller,
                    onClick = { controller.selectTheme(theme.id) }
                )
            }
        }
    }

    if (showImportDialog) {
        ImportTomlDialog(
            onDismiss = { showImportDialog = false },
            onImport = { name, toml ->
                controller.importCustomToml(name, toml)
            }
        )
    }
}

@Composable
private fun ThemeCard(
    theme: OmarchyPalette,
    isActive: Boolean,
    shape: RoundedCornerShape,
    controller: LauncherController,
    onClick: () -> Unit
) {
    val thumb by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
        initialValue = null,
        key1 = theme.wallpaperAsset
    ) {
        value = controller.loadWallpaperThumbnailAsync(theme.wallpaperAsset)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(theme.background)
            .border(
                width = if (isActive) 2.dp else 1.dp,
                color = if (isActive) theme.accent else theme.muted,
                shape = shape
            )
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .background(theme.darkerBackground)
        ) {
            thumb?.let { thumbBmp ->
                Image(
                    bitmap = thumbBmp,
                    contentDescription = theme.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(theme.darkerBackground.copy(alpha = 0.35f))
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (isActive) {
                    Text(
                        text = "ACTIVE",
                        color = theme.darkerBackground,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background(theme.accent)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
                if (theme.source != "system") {
                    Text(
                        text = theme.source.uppercase(),
                        color = theme.brightForeground,
                        fontSize = 9.sp,
                        modifier = Modifier
                            .background(theme.darkerBackground.copy(alpha = 0.8f))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
        }

        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = theme.name,
                color = theme.brightForeground,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(
                    theme.accent,
                    theme.green,
                    theme.cyan,
                    theme.yellow,
                    theme.magenta,
                    theme.red
                ).forEach { swatch ->
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .background(swatch)
                    )
                }
            }
        }
    }
}

@Composable
private fun ImportTomlDialog(
    onDismiss: () -> Unit,
    onImport: (String, String) -> Result<OmarchyPalette>
) {
    val palette = LocalOmarchyPalette.current
    var name by remember { mutableStateOf("") }
    var toml by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.accent,
        unfocusedBorderColor = palette.muted,
        focusedTextColor = palette.brightForeground,
        unfocusedTextColor = palette.foreground
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.background,
        title = {
            Text(
                text = "Import Omarchy colors.toml",
                color = palette.brightForeground,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Theme name", color = palette.darkForeground, fontSize = 12.sp) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = toml,
                    onValueChange = { toml = it; errorMsg = null },
                    label = { Text("Paste colors.toml", color = palette.darkForeground, fontSize = 12.sp) },
                    placeholder = {
                        Text(
                            "accent = \"#7aa2f7\"\nbackground = \"#1a1b26\"\nforeground = \"#a9b1d6\"",
                            color = palette.darkForeground,
                            fontSize = 11.sp
                        )
                    },
                    minLines = 5,
                    maxLines = 8,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(text = errorMsg!!, color = palette.red, fontSize = 11.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val res = onImport(name.ifBlank { "Custom TOML" }, toml)
                if (res.isSuccess) {
                    onDismiss()
                } else {
                    errorMsg = res.exceptionOrNull()?.message ?: "Invalid TOML"
                }
            }) {
                Text("Import", color = palette.accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = palette.darkForeground)
            }
        }
    )
}

@Composable
fun SettingsScreen(
    controller: LauncherController,
    onBack: () -> Unit,
    onOpenThemes: () -> Unit
) {
    val palette = LocalOmarchyPalette.current
    val settings by controller.settings.collectAsState()
    val hiddenApps by controller.hiddenApps.collectAsState()
    val notifEnabled by controller.notificationAccessEnabled.collectAsState()
    val notifConnected by controller.notificationServiceConnected.collectAsState()
    val notificationsByPkg by controller.notificationsByPackage.collectAsState()
    val isDefaultHome by controller.isDefaultHome.collectAsState()

    val statusInsets = WindowInsets.statusBars.asPaddingValues()
    val navInsets = WindowInsets.navigationBars.asPaddingValues()
    val shape = RoundedCornerShape(settings.cornerStyle.radius)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.darkerBackground)
            .padding(
                top = statusInsets.calculateTopPadding() + 8.dp,
                bottom = navInsets.calculateBottomPadding() + 8.dp
            )
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "←",
                color = palette.accent,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clickable(onClick = onBack)
                    .padding(end = 12.dp)
            )
            Column {
                Text(
                    text = "omarchy :: config",
                    color = palette.brightForeground,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "launcher preferences & system roles",
                    color = palette.darkForeground,
                    fontSize = 11.sp
                )
            }
        }

        HorizontalDivider(color = palette.muted.copy(alpha = 0.5f))

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionTitle("SYSTEM INTEGRATION")
                Spacer(Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(palette.background)
                        .border(1.dp, palette.muted.copy(alpha = 0.6f), shape)
                ) {
                    ActionSettingRow(
                        title = "Default Home Launcher",
                        subtitle = if (isDefaultHome) "Active default launcher" else "Tap to set Omarchoid as Home",
                        badge = if (isDefaultHome) "ACTIVE" else "SET",
                        badgeColor = if (isDefaultHome) palette.green else palette.accent,
                        onClick = { controller.openDefaultHomePicker() }
                    )
                    HorizontalDivider(color = palette.muted.copy(alpha = 0.35f))
                    ActionSettingRow(
                        title = "System Home Settings",
                        subtitle = "Open Android / HyperOS default launcher list directly",
                        badge = "OPEN",
                        badgeColor = palette.cyan,
                        onClick = { controller.openSystemHomeSettings() }
                    )
                    HorizontalDivider(color = palette.muted.copy(alpha = 0.35f))
                    val activeNotifCount = notificationsByPkg.values.sumOf { it.size }
                    ActionSettingRow(
                        title = "Notification Listener",
                        subtitle = when {
                            !notifEnabled -> "Enable Omarchoid in Notification Access (if blocked: App Info → ⋮ → Allow restricted settings)"
                            !notifConnected -> "Permission granted, listener not bound — tap to rebind or toggle access"
                            else -> "Inline alerts connected ($activeNotifCount active)"
                        },
                        badge = when {
                            !notifEnabled -> "ENABLE"
                            !notifConnected -> "REBIND"
                            else -> "ACTIVE"
                        },
                        badgeColor = when {
                            !notifEnabled -> palette.yellow
                            !notifConnected -> palette.orange
                            else -> palette.green
                        },
                        onClick = { controller.rebindOrOpenNotificationSettings() }
                    )
                    if (!notifEnabled) {
                        HorizontalDivider(color = palette.muted.copy(alpha = 0.35f))
                        ActionSettingRow(
                            title = "App Info (Restricted Settings)",
                            subtitle = "Android 13–15 sideload: tap ⋮ top-right → Allow restricted settings",
                            badge = "INFO",
                            badgeColor = palette.orange,
                            onClick = { controller.openSelfAppInfo() }
                        )
                    }
                    if (controller.hasAutostartSettings()) {
                        HorizontalDivider(color = palette.muted.copy(alpha = 0.35f))
                        ActionSettingRow(
                            title = "Background Autostart (HyperOS)",
                            subtitle = "Enable to keep notifications bound after reboot or updates",
                            badge = "AUTO",
                            badgeColor = palette.cyan,
                            onClick = { controller.openAutostartSettings() }
                        )
                    }
                    HorizontalDivider(color = palette.muted.copy(alpha = 0.35f))
                    ActionSettingRow(
                        title = "Omarchy Theme",
                        subtitle = palette.name,
                        badge = "BROWSE",
                        badgeColor = palette.cyan,
                        onClick = onOpenThemes
                    )
                }
            }

            item {
                SectionTitle("ICON & VISUAL STYLE")
                Spacer(Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(palette.background)
                        .border(1.dp, palette.muted.copy(alpha = 0.6f), shape)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(text = "App Icon Mode", color = palette.lightForeground, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconStyle.entries.forEach { style ->
                            ChipOption(
                                label = style.tag,
                                selected = settings.iconStyle == style,
                                shape = shape,
                                onClick = { controller.setIconStyle(style) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text(text = "Geometry / Borders", color = palette.lightForeground, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CornerStyle.entries.forEach { corner ->
                            ChipOption(
                                label = corner.name.lowercase(),
                                selected = settings.cornerStyle == corner,
                                shape = shape,
                                onClick = { controller.setCornerStyle(corner) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text(text = "Alphabet Scrubber Edge", color = palette.lightForeground, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScrubberSide.entries.forEach { side ->
                            ChipOption(
                                label = side.label,
                                selected = settings.scrubberSide == side,
                                shape = shape,
                                onClick = { controller.setScrubberSide(side) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            item {
                SectionTitle("WALLPAPER & BEHAVIOR")
                Spacer(Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(palette.background)
                        .border(1.dp, palette.muted.copy(alpha = 0.6f), shape)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ToggleRow(
                        title = "Theme Wallpaper Backdrop",
                        subtitle = "Show Omarchy theme wallpaper behind list",
                        checked = settings.showWallpaper,
                        onCheckedChange = { controller.setShowWallpaper(it) }
                    )
                    HorizontalDivider(color = palette.muted.copy(alpha = 0.35f))
                    ToggleRow(
                        title = "Sync Lock & Recents Wallpaper",
                        subtitle = "Apply active Omarchy theme to Android system & lock screen",
                        checked = settings.syncSystemWallpaper,
                        onCheckedChange = { controller.setSyncSystemWallpaper(it) }
                    )
                    ActionSettingRow(
                        title = "Apply Theme to Lock & Recents Now",
                        subtitle = "Replaces previous launcher wallpaper in Recent Apps & Lock Screen",
                        badge = "APPLY",
                        badgeColor = palette.accent,
                        onClick = { controller.syncSystemWallpaperNow() }
                    )
                    if (settings.showWallpaper) {
                        Column {
                            Text(
                                text = "Backdrop Dim: ${(settings.wallpaperDim * 100).toInt()}%",
                                color = palette.lightForeground,
                                fontSize = 12.sp
                            )
                            Slider(
                                value = settings.wallpaperDim,
                                onValueChange = { controller.setWallpaperDim(it) },
                                valueRange = 0.25f..0.95f,
                                colors = SliderDefaults.colors(
                                    thumbColor = palette.accent,
                                    activeTrackColor = palette.accent,
                                    inactiveTrackColor = palette.muted
                                )
                            )
                        }
                    }
                    HorizontalDivider(color = palette.muted.copy(alpha = 0.35f))
                    ToggleRow(
                        title = "Inline Notifications",
                        subtitle = "Show unread messages under apps",
                        checked = settings.showInlineNotifications,
                        onCheckedChange = { controller.setShowInlineNotifications(it) }
                    )
                    HorizontalDivider(color = palette.muted.copy(alpha = 0.35f))
                    ToggleRow(
                        title = "Clock Seconds",
                        subtitle = "Display HH:mm:ss on Home",
                        checked = settings.showClockSeconds,
                        onCheckedChange = { controller.setShowClockSeconds(it) }
                    )
                }
            }

            if (hiddenApps.isNotEmpty()) {
                item {
                    SectionTitle("HIDDEN APPS (${hiddenApps.size})")
                    Spacer(Modifier.height(6.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(palette.background)
                            .border(1.dp, palette.muted.copy(alpha = 0.6f), shape)
                    ) {
                        hiddenApps.forEachIndexed { idx, app ->
                            if (idx > 0) HorizontalDivider(color = palette.muted.copy(alpha = 0.35f))
                            ActionSettingRow(
                                title = app.label,
                                subtitle = app.packageName,
                                badge = "UNHIDE",
                                badgeColor = palette.accent,
                                onClick = { controller.toggleHidden(app) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    val palette = LocalOmarchyPalette.current
    Text(
        text = "── $title",
        color = palette.accent,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun ActionSettingRow(
    title: String,
    subtitle: String,
    badge: String,
    badgeColor: Color,
    onClick: () -> Unit
) {
    val palette = LocalOmarchyPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(text = title, color = palette.brightForeground, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(text = subtitle, color = palette.darkForeground, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text(
            text = "[$badge]",
            color = badgeColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalOmarchyPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, color = palette.brightForeground, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(text = subtitle, color = palette.darkForeground, fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.darkerBackground,
                checkedTrackColor = palette.accent,
                uncheckedThumbColor = palette.foreground,
                uncheckedTrackColor = palette.lighterBackground
            )
        )
    }
}

@Composable
private fun ChipOption(
    label: String,
    selected: Boolean,
    shape: RoundedCornerShape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalOmarchyPalette.current
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (selected) palette.selection else palette.darkerBackground)
            .border(1.dp, if (selected) palette.accent else palette.muted, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) palette.accent else palette.foreground,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}
