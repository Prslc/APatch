package me.bmax.apatch.ui

import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import me.bmax.apatch.data.repository.SettingsRepositoryImpl
import me.bmax.apatch.ui.component.bottombar.LocalNavigationBadgesEnabled
import me.bmax.apatch.ui.navigation.LocalNavigator
import me.bmax.apatch.ui.navigation.NavGraph
import me.bmax.apatch.ui.navigation.Navigator
import me.bmax.apatch.ui.page.theme.pageScale
import me.bmax.apatch.ui.theme.APatchAppTheme
import me.bmax.apatch.ui.theme.AppThemeSettings
import me.bmax.apatch.ui.theme.blurEnabled
import me.bmax.apatch.util.Shortcut
import me.bmax.apatch.util.ui.applyAppLocale


open class MainActivity : ComponentActivity() {

    protected open val acceptsModuleActionShortcuts = false
    private var isLoading = true
    private val incomingIntents = Channel<Intent>(Channel.BUFFERED)

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(applyAppLocale(newBase))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        lifecycleScope.launch { incomingIntents.send(intent) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition { isLoading }
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            incomingIntents.trySend(intent)
            if (!acceptsModuleActionShortcuts) {
                val context = applicationContext
                lifecycleScope.launch(Dispatchers.IO) { Shortcut.migrateModuleActionShortcuts(context) }
            }
        }
        setIntent(Intent())

        // Apply persisted page scale and blur preference immediately
        // instead of waiting for ThemeViewModel (only created when the
        // theme screen is opened)
        val prefs = getSharedPreferences("config", MODE_PRIVATE)
        pageScale = prefs.getFloat("page_scale", 1.0f).coerceIn(0.8f, 1.1f)
        blurEnabled = prefs.getBoolean("blur_enabled", true)

        setContent {
            val navController = rememberNavController()
            val navigator = remember { Navigator(navController) }

            val context = LocalActivity.current ?: this
            val prefs = context.getSharedPreferences("config", MODE_PRIVATE)
            var colorMode by remember { mutableIntStateOf(prefs.getInt("color_mode", 0)) }
            var keyColorInt by remember { mutableIntStateOf(prefs.getInt("key_color", 0)) }
            var paletteStyle by remember {
                mutableStateOf(
                    prefs.getString(
                        "palette_style",
                        "TonalSpot"
                    ) ?: "TonalSpot"
                )
            }
            var colorSpec by remember {
                mutableStateOf(
                    prefs.getString("color_spec", "SPEC_2025") ?: "SPEC_2025"
                )
            }
            var uiMode by remember {
                mutableStateOf(
                    prefs.getString("ui_mode", "miuix") ?: "miuix"
                )
            }
            val navigationBadgesEnabled by SettingsRepositoryImpl.navigationBadgesEnabled
                .collectAsStateWithLifecycle()
            val keyColor =
                remember(keyColorInt) { if (keyColorInt == 0) null else Color(keyColorInt) }

            val darkMode = when (colorMode) {
                2, 5 -> true
                0, 3 -> isSystemInDarkTheme()
                else -> false
            }

            DisposableEffect(prefs, darkMode) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        Color.Transparent.value.toInt(),
                        Color.Transparent.value.toInt()
                    ) { darkMode },
                    navigationBarStyle = SystemBarStyle.auto(
                        Color.Transparent.value.toInt(),
                        Color.Transparent.value.toInt()
                    ) { darkMode },
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                }

                val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                    when (key) {
                        "color_mode" -> colorMode = prefs.getInt("color_mode", 0)
                        "key_color" -> keyColorInt = prefs.getInt("key_color", 0)
                        "palette_style" -> paletteStyle =
                            prefs.getString("palette_style", "TonalSpot") ?: "TonalSpot"

                        "color_spec" -> colorSpec =
                            prefs.getString("color_spec", "SPEC_2025") ?: "SPEC_2025"

                        "ui_mode" -> uiMode = prefs.getString("ui_mode", "miuix") ?: "miuix"
                    }
                }
                prefs.registerOnSharedPreferenceChangeListener(listener)
                onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
            }

            val density = LocalDensity.current
            val scale = pageScale
            val scaledDensity = remember(density, scale) {
                Density(density.density * scale, density.fontScale)
            }

            CompositionLocalProvider(LocalDensity provides scaledDensity) {
                APatchAppTheme(
                    settings = AppThemeSettings(
                        uiMode = UiMode.fromValue(uiMode),
                        colorMode = colorMode,
                        keyColor = keyColor,
                        paletteStyle = paletteStyle,
                        colorSpec = colorSpec,
                    )
                ) {
                    CompositionLocalProvider(
                        LocalNavigator provides navigator,
                        LocalNavigationBadgesEnabled provides navigationBadgesEnabled,
                    ) {
                        NavGraph()
                        LaunchedEffect(navigator) {
                            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                                for (incomingIntent in incomingIntents) {
                                    navigator.onNewIntent(incomingIntent, acceptsModuleActionShortcuts)
                                }
                            }
                        }
                    }
                }
            }
        }
        isLoading = false
    }
}

class ModuleActionShortcutActivity : MainActivity() {
    override val acceptsModuleActionShortcuts = true
}
