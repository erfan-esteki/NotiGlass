package com.notiglass.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.notiglass.app.service.NotiGlassListenerService
import com.notiglass.app.service.SummaryNotificationManager
import com.notiglass.app.ui.MainViewModel
import com.notiglass.app.ui.components.FloatingGlassBottomBar
import com.notiglass.app.ui.components.NavTabItem
import com.notiglass.app.ui.components.NeonGlassBackground
import com.notiglass.app.ui.screens.AiBrainScreen
import com.notiglass.app.ui.screens.DashboardScreen
import com.notiglass.app.ui.screens.NotificationFeedScreen
import com.notiglass.app.ui.theme.NotiGlassColors
import com.notiglass.app.ui.theme.NotiGlassTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val selectedTabState = mutableIntStateOf(0)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshSystemStatus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        requestPostNotificationsIfNeeded()
        handleNavigationIntent(intent)

        setContent {
            NotiGlassTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    NotiGlassRoot(
                        viewModel = viewModel,
                        selectedTab = selectedTabState.intValue,
                        onSelectTab = { selectedTabState.intValue = it },
                        onOpenNotificationAccess = { openNotificationListenerSettings() },
                        onRequestBatteryExemption = { requestIgnoreBatteryOptimizations() }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleNavigationIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        NotiGlassListenerService.ensureBound(this)
        viewModel.refreshSystemStatus()
    }

    private fun handleNavigationIntent(intent: Intent?) {
        val targetTab = intent?.getIntExtra(SummaryNotificationManager.EXTRA_OPEN_TAB, -1) ?: -1
        if (targetTab in 0..3) {
            selectedTabState.intValue = targetTab
        }
    }

    private fun requestPostNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun openNotificationListenerSettings() {
        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    private fun requestIgnoreBatteryOptimizations() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
    }
}

@Composable
private fun NotiGlassRoot(
    viewModel: MainViewModel,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onRequestBatteryExemption: () -> Unit
) {
    val stats by viewModel.stats.collectAsState()
    val cleaned by viewModel.cleanedNotifications.collectAsState()
    val kept by viewModel.keptNotifications.collectAsState()
    val isFilterEnabled by viewModel.isFilterEnabled.collectAsState()
    val sensitivity by viewModel.sensitivity.collectAsState()
    val showCompactLog by viewModel.showCompactLog.collectAsState()
    val hasAccess by viewModel.hasNotificationAccess.collectAsState()
    val isServiceConnected by viewModel.isServiceConnected.collectAsState()
    val isBatteryOpt by viewModel.isBatteryOptimized.collectAsState()
    val toastMessage by viewModel.toastMessage.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeToast()
    }

    val navItems = listOf(
        NavTabItem(0, "گزارش", Icons.Rounded.Dashboard),
        NavTabItem(1, "پاک‌شده", Icons.Rounded.CleaningServices, badgeCount = stats.cleanedTodayCount),
        NavTabItem(2, "مهم‌ها", Icons.Rounded.NotificationsActive),
        NavTabItem(3, "هوش مصنوعی", Icons.Rounded.AutoAwesome)
    )

    NeonGlassBackground {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            when (selectedTab) {
                0 -> DashboardScreen(
                    stats = stats,
                    isFilterEnabled = isFilterEnabled,
                    sensitivity = sensitivity,
                    showCompactLog = showCompactLog,
                    hasNotificationAccess = hasAccess,
                    isServiceConnected = isServiceConnected,
                    isBatteryOptimized = isBatteryOpt,
                    onToggleFilter = viewModel::toggleFilter,
                    onSensitivityChange = viewModel::updateSensitivity,
                    onToggleCompactLog = viewModel::toggleCompactLog,
                    onOpenNotificationAccess = onOpenNotificationAccess,
                    onReconnectService = viewModel::reconnectService,
                    onRequestBatteryExemption = onRequestBatteryExemption,
                    onJumpToCleaned = { onSelectTab(1) },
                    onJumpToKept = { onSelectTab(2) },
                    onClearHistory = viewModel::clearHistory
                )

                1 -> NotificationFeedScreen(
                    isCleanedTab = true,
                    records = cleaned,
                    onMarkImportant = viewModel::markAsImportant,
                    onMarkJunk = viewModel::markAsJunk
                )

                2 -> NotificationFeedScreen(
                    isCleanedTab = false,
                    records = kept,
                    onMarkImportant = viewModel::markAsImportant,
                    onMarkJunk = viewModel::markAsJunk
                )

                3 -> AiBrainScreen(
                    stats = stats,
                    sensitivity = sensitivity,
                    showCompactLog = showCompactLog,
                    onSensitivityChange = viewModel::updateSensitivity,
                    onToggleCompactLog = viewModel::toggleCompactLog,
                    onTestSample = viewModel::testAiOnSample,
                    onClearHistory = viewModel::clearHistory,
                    onResetAiMemory = viewModel::resetAiMemory
                )
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 92.dp, start = 18.dp, end = 18.dp)
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = Color(0xF0151924),
                    contentColor = NotiGlassColors.TextPrimary
                )
            }

            FloatingGlassBottomBar(
                items = navItems,
                selectedIndex = selectedTab,
                onSelect = onSelectTab,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

