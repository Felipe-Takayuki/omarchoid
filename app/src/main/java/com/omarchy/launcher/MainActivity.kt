package com.omarchy.launcher

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.omarchy.launcher.theme.OmaLauncherTheme
import com.omarchy.launcher.ui.LauncherController
import com.omarchy.launcher.ui.LauncherSurface
import com.omarchy.launcher.ui.components.WalkerSearchOverlay
import com.omarchy.launcher.ui.screens.HomeScreen
import com.omarchy.launcher.ui.screens.SettingsScreen
import com.omarchy.launcher.ui.screens.ThemePickerScreen

class MainActivity : ComponentActivity() {
    private var controllerRef: LauncherController? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            val scope = rememberCoroutineScope()
            lateinit var controller: LauncherController
            val roleLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) { result ->
                controller.refreshSystemStatus()
                // Some OEM ROMs (e.g. HyperOS/MIUI) cancel RoleManager ROLE_HOME; fall back to Home Settings
                if (result.resultCode != RESULT_OK && !controller.checkIsDefaultHome()) {
                    controller.openSystemHomeSettings()
                }
            }
            controller = remember {
                LauncherController(
                    context = applicationContext,
                    scope = scope,
                    launchActivityIntent = { intent -> startActivity(intent) },
                    requestRoleForResult = { intent -> roleLauncher.launch(intent) }
                )
            }
            controllerRef = controller

            DisposableEffect(controller) {
                onDispose { controller.destroy() }
            }

            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        controller.refreshSystemStatus()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            val palette by controller.activePalette.collectAsState()
            val surface by controller.surface.collectAsState()
            val walkerOpen by controller.walkerOpen.collectAsState()
            val visibleApps by controller.visibleApps.collectAsState()
            val settings by controller.settings.collectAsState()

            LaunchedEffect(palette.isDark) {
                val barStyle = if (palette.isDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            BackHandler(enabled = true) {
                when {
                    walkerOpen -> controller.closeWalker()
                    surface != LauncherSurface.HOME -> controller.navigateTo(LauncherSurface.HOME)
                }
            }

            OmaLauncherTheme(palette = palette) {
                when (surface) {
                    LauncherSurface.HOME, LauncherSurface.ALL_APPS -> {
                        HomeScreen(controller = controller, surface = surface)
                    }
                    LauncherSurface.THEME_PICKER -> {
                        ThemePickerScreen(
                            controller = controller,
                            onBack = { controller.navigateTo(LauncherSurface.HOME) }
                        )
                    }
                    LauncherSurface.SETTINGS -> {
                        SettingsScreen(
                            controller = controller,
                            onBack = { controller.navigateTo(LauncherSurface.HOME) },
                            onOpenThemes = { controller.navigateTo(LauncherSurface.THEME_PICKER) }
                        )
                    }
                }

                if (walkerOpen) {
                    WalkerSearchOverlay(
                        controller = controller,
                        apps = visibleApps,
                        settings = settings,
                        onDismiss = { controller.closeWalker() },
                        onOpenSettings = { controller.navigateTo(LauncherSurface.SETTINGS) },
                        onOpenThemePicker = { controller.navigateTo(LauncherSurface.THEME_PICKER) }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            controllerRef?.onHomePressed()
        }
    }
}
