package com.omarchy.launcher.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omarchy.launcher.data.AppEntry
import com.omarchy.launcher.data.IconStyle
import com.omarchy.launcher.data.LauncherSettings
import com.omarchy.launcher.search.WalkerCommand
import com.omarchy.launcher.search.WalkerSearchEngine
import com.omarchy.launcher.theme.JetBrainsMonoFamily
import com.omarchy.launcher.theme.LocalOmarchyPalette
import com.omarchy.launcher.ui.LauncherController

@Composable
fun WalkerSearchOverlay(
    controller: LauncherController,
    apps: List<AppEntry>,
    settings: LauncherSettings,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenThemePicker: () -> Unit
) {
    val palette = LocalOmarchyPalette.current
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val shape = RoundedCornerShape(settings.cornerStyle.radius)

    val themes = controller.allThemes.value
    val commands = remember(query, themes) {
        WalkerSearchEngine.evaluateCommands(query, themes)
    }
    val matches = remember(query, apps) {
        if (query.trim().startsWith(":")) emptyList()
        else WalkerSearchEngine.filterApps(query, apps).take(25)
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    fun executePrimaryAction() {
        val firstCmd = commands.firstOrNull()
        if (firstCmd != null && firstCmd !is WalkerCommand.MathResult) {
            when (firstCmd) {
                is WalkerCommand.SwitchTheme -> {
                    controller.selectTheme(firstCmd.theme.id)
                    onDismiss()
                }
                is WalkerCommand.SetIconMode -> {
                    controller.setIconStyle(IconStyle.valueOf(firstCmd.mode))
                    onDismiss()
                }
                WalkerCommand.ToggleWallpaper -> {
                    controller.setShowWallpaper(!settings.showWallpaper)
                    onDismiss()
                }
                WalkerCommand.OpenSettings -> {
                    onDismiss()
                    onOpenSettings()
                }
                WalkerCommand.OpenThemePicker -> {
                    onDismiss()
                    onOpenThemePicker()
                }
                is WalkerCommand.MathResult -> Unit
            }
            return
        }
        matches.firstOrNull()?.let {
            controller.launchApp(it.app)
            onDismiss()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.darkerBackground.copy(alpha = 0.82f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 28.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(palette.background)
                .border(1.5.dp, palette.accent, shape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            // Walker window header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.darkBackground)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "walker :: ${palette.id}",
                    color = palette.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "[:theme]",
                        color = palette.cyan,
                        fontSize = 11.sp,
                        modifier = Modifier.clickable { query = ":theme " }
                    )
                    Text(
                        text = "[ESC]",
                        color = palette.red,
                        fontSize = 11.sp,
                        modifier = Modifier.clickable(onClick = onDismiss)
                    )
                }
            }

            HorizontalDivider(color = palette.muted.copy(alpha = 0.6f), thickness = 1.dp)

            // Search prompt input
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.darkerBackground)
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = ">_ ",
                    color = palette.green,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = "app, :theme, :icons, :settings, 2+2...",
                            color = palette.darkForeground,
                            fontSize = 14.sp
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        cursorBrush = SolidColor(palette.accent),
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 15.sp,
                            color = palette.brightForeground,
                            fontWeight = FontWeight.Normal
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { executePrimaryAction() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                    )
                }
                if (query.isNotEmpty()) {
                    Text(
                        text = "[clr]",
                        color = palette.darkForeground,
                        fontSize = 11.sp,
                        modifier = Modifier.clickable { query = "" }
                    )
                }
            }

            HorizontalDivider(color = palette.muted.copy(alpha = 0.5f), thickness = 1.dp)

            // Results list
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
            ) {
                items(commands) { cmd ->
                    WalkerCommandRow(
                        command = cmd,
                        onClick = {
                            when (cmd) {
                                is WalkerCommand.SwitchTheme -> {
                                    controller.selectTheme(cmd.theme.id)
                                    onDismiss()
                                }
                                is WalkerCommand.SetIconMode -> {
                                    controller.setIconStyle(IconStyle.valueOf(cmd.mode))
                                    onDismiss()
                                }
                                WalkerCommand.ToggleWallpaper -> {
                                    controller.setShowWallpaper(!settings.showWallpaper)
                                    onDismiss()
                                }
                                WalkerCommand.OpenSettings -> {
                                    onDismiss()
                                    onOpenSettings()
                                }
                                WalkerCommand.OpenThemePicker -> {
                                    onDismiss()
                                    onOpenThemePicker()
                                }
                                is WalkerCommand.MathResult -> {
                                    query = cmd.result
                                }
                            }
                        }
                    )
                }

                items(matches, key = { it.app.key }) { match ->
                    val icon by produceState(
                        initialValue = controller.getCachedAppIcon(match.app),
                        key1 = match.app.key
                    ) {
                        if (value == null) value = controller.loadAppIcon(match.app)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                controller.launchApp(match.app)
                                onDismiss()
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OmarchyAppIcon(
                            label = match.app.label,
                            bitmap = icon,
                            iconStyle = settings.iconStyle,
                            cornerStyle = settings.cornerStyle,
                            hasUnread = false,
                            size = 30.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        val annotated = remember(match.app.label, match.matchedIndices, palette) {
                            buildAnnotatedString {
                                match.app.label.forEachIndexed { i, c ->
                                    if (i in match.matchedIndices) {
                                        withStyle(SpanStyle(color = palette.accent, fontWeight = FontWeight.Bold)) {
                                            append(c)
                                        }
                                    } else {
                                        withStyle(SpanStyle(color = palette.foreground)) {
                                            append(c)
                                        }
                                    }
                                }
                            }
                        }
                        Text(
                            text = annotated,
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "↵",
                            color = palette.darkForeground,
                            fontSize = 12.sp
                        )
                    }
                }

                val trimmed = query.trim()
                if (trimmed.isNotEmpty() && !trimmed.startsWith(":")) {
                    item {
                        HorizontalDivider(color = palette.muted.copy(alpha = 0.35f))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val searchQuery = trimmed.removePrefix("?").trim()
                                    val url = "https://duckduckgo.com/?q=${Uri.encode(searchQuery)}"
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                            }
                                        )
                                    }
                                    onDismiss()
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "[WEB]",
                                color = palette.cyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Search web for \"$trimmed\"",
                                color = palette.lightForeground,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WalkerCommandRow(
    command: WalkerCommand,
    onClick: () -> Unit
) {
    val palette = LocalOmarchyPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.selection.copy(alpha = 0.45f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        when (command) {
            is WalkerCommand.MathResult -> {
                Text(text = "[CALC]", color = palette.yellow, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "${command.expression} = ${command.result}",
                    color = palette.brightForeground,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            is WalkerCommand.SwitchTheme -> {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .background(command.theme.accent)
                        .border(1.dp, command.theme.foreground)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "theme :: ${command.theme.name}",
                    color = palette.brightForeground,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = command.theme.mode,
                    color = palette.cyan,
                    fontSize = 11.sp
                )
            }
            is WalkerCommand.SetIconMode -> {
                Text(text = "[ICON]", color = palette.magenta, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                Text(text = "icons :: ${command.mode.lowercase()}", color = palette.brightForeground, fontSize = 13.sp)
            }
            WalkerCommand.ToggleWallpaper -> {
                Text(text = "[WALL]", color = palette.green, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                Text(text = "Toggle theme wallpaper", color = palette.brightForeground, fontSize = 13.sp)
            }
            WalkerCommand.OpenSettings -> {
                Text(text = "[CONF]", color = palette.blue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                Text(text = "Open OmaLauncher Settings", color = palette.brightForeground, fontSize = 13.sp)
            }
            WalkerCommand.OpenThemePicker -> {
                Text(text = "[THEM]", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                Text(text = "Browse all Omarchy themes", color = palette.brightForeground, fontSize = 13.sp)
            }
        }
    }
}
