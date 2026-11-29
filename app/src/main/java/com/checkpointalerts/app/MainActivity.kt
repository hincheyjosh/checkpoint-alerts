package com.checkpointalerts.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.checkpointalerts.app.data.Checkpoint
import com.checkpointalerts.app.data.SettingsStore
import com.checkpointalerts.app.ui.CheckpointViewModel
import com.checkpointalerts.app.ui.DetailScreen
import com.checkpointalerts.app.ui.HomeScreen
import com.checkpointalerts.app.ui.SettingsScreen

private sealed interface Screen {
    data object Home : Screen
    data object Settings : Screen
    data class Detail(val checkpoint: Checkpoint) : Screen
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Android 16 enforces edge-to-edge; the Scaffold layouts below
        // already pad content for the status + navigation bars.
        enableEdgeToEdge()
        setContent {
            CheckpointAlertsTheme {
                val viewModel: CheckpointViewModel = viewModel()
                val uiState by viewModel.uiState.collectAsState()
                var screen by remember { mutableStateOf<Screen>(Screen.Home) }

                val context = LocalContext.current
                val settings = remember { SettingsStore(context) }
                val permissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { granted -> viewModel.setNotificationGranted(granted) }

                // Notifications are the point of the app: ask once on first
                // launch. After that the in-app card handles re-asking.
                LaunchedEffect(Unit) {
                    val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        ContextCompat.checkSelfPermission(
                            context, Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                    } else {
                        true
                    }
                    viewModel.setNotificationGranted(granted)
                    if (!granted && !settings.notificationPromptShown) {
                        settings.notificationPromptShown = true
                        try {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } catch (_: Exception) {
                            // The prompt can't fire yet if the activity
                            // isn't resumed — the in-app card re-asks later.
                        }
                    }
                }

                // Re-check the battery-optimization exemption every time
                // the app comes back to the foreground — the user may just
                // have changed it in the system settings.
                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            viewModel.refreshBatteryStatus()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                BackHandler(enabled = screen != Screen.Home) {
                    screen = Screen.Home
                }

                when (val current = screen) {
                    Screen.Home -> HomeScreen(
                        uiState = uiState,
                        onRefresh = { viewModel.refresh() },
                        onOpenSettings = { screen = Screen.Settings },
                        onSelect = { screen = Screen.Detail(it) },
                        onToggleShowAll = { viewModel.setShowAll(!uiState.showAll) },
                        onDismissBatteryPrompt = { viewModel.dismissBatteryPrompt() },
                        onRequestNotificationPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    )
                    Screen.Settings -> SettingsScreen(
                        uiState = uiState,
                        onBack = { screen = Screen.Home },
                        onScopeChange = { viewModel.setScope(it) },
                        onCountyChange = { viewModel.setHomeCounty(it) },
                        onNotificationsEnabledChange = { viewModel.setNotificationsEnabled(it) },
                        onHourlyRemindersEnabledChange = { viewModel.setHourlyRemindersEnabled(it) },
                        onRequestNotificationPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        onRefresh = { viewModel.refresh() },
                        // Manual route only: opens this app's page in the
                        // system settings, where the user picks the battery
                        // setting themselves. No exemption permission is
                        // declared and no whitelist intent is used.
                        onOpenBatterySettings = {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                            ).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            context.startActivity(intent)
                        },
                        // Manual route only, same as above: opens the
                        // battery-optimization list, where the user picks
                        // "Don't optimize" for this app. No permission
                        // is needed to open the list.
                        onOpenBatteryOptimization = {
                            val intent = Intent(
                                Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS
                            )
                            context.startActivity(intent)
                        }
                    )
                    is Screen.Detail -> DetailScreen(
                        checkpoint = current.checkpoint,
                        onBack = { screen = Screen.Home }
                    )
                }
            }
        }
    }
}

@Composable
fun CheckpointAlertsTheme(content: @Composable () -> Unit) {
    // Joshua's color scheme, Nov 29, 2026: black backgrounds, dark gray
    // boxes, white text, Facebook blue (#1877F2) highlights. Light mode
    // is the same layout flipped: white background, light gray boxes,
    // black text, same blue. No dynamic / wallpaper colors, so the app
    // looks the same on every phone. Follows the system light/dark setting.
    val facebookBlue = Color(0xFF1877F2)
    val colors = if (isSystemInDarkTheme()) {
        darkColorScheme(
            primary = facebookBlue,
            onPrimary = Color.White,
            primaryContainer = Color(0xFF123A66),
            onPrimaryContainer = Color.White,
            secondary = facebookBlue,
            onSecondary = Color.White,
            secondaryContainer = Color(0xFF242526),
            onSecondaryContainer = Color.White,
            tertiary = facebookBlue,
            onTertiary = Color.White,
            tertiaryContainer = Color(0xFF242526),
            onTertiaryContainer = Color.White,
            background = Color.Black,
            onBackground = Color.White,
            surface = Color.Black,
            onSurface = Color.White,
            surfaceVariant = Color(0xFF242526),
            onSurfaceVariant = Color(0xFFB0B3B8),
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF242526),
            surfaceContainer = Color(0xFF242526),
            surfaceContainerHigh = Color(0xFF2E2F30),
            surfaceContainerHighest = Color(0xFF353637),
            error = Color(0xFFFF8A80),
            onError = Color.Black,
            errorContainer = Color(0xFF5C1A1A),
            onErrorContainer = Color(0xFFFFB4AB)
        )
    } else {
        lightColorScheme(
            primary = facebookBlue,
            onPrimary = Color.White,
            primaryContainer = Color(0xFFDCE9FF),
            onPrimaryContainer = Color(0xFF0B4DA2),
            secondary = facebookBlue,
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFF0F2F5),
            onSecondaryContainer = Color(0xFF050505),
            tertiary = facebookBlue,
            onTertiary = Color.White,
            tertiaryContainer = Color(0xFFF0F2F5),
            onTertiaryContainer = Color(0xFF050505),
            background = Color.White,
            onBackground = Color(0xFF050505),
            surface = Color.White,
            onSurface = Color(0xFF050505),
            surfaceVariant = Color(0xFFF0F2F5),
            onSurfaceVariant = Color(0xFF65676B),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color(0xFFF0F2F5),
            surfaceContainer = Color(0xFFF0F2F5),
            surfaceContainerHigh = Color(0xFFE4E6EB),
            surfaceContainerHighest = Color(0xFFDADDE1),
            error = Color(0xFFB3261E),
            onError = Color.White,
            errorContainer = Color(0xFFFDECEA),
            onErrorContainer = Color(0xFF601410)
        )
    }
    MaterialTheme(colorScheme = colors, content = content)
}
