package com.notiglass.app

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import com.notiglass.app.data.AppLanguage
import com.notiglass.app.data.FilterRule
import com.notiglass.app.data.NotificationDecision
import com.notiglass.app.data.RuleAction
import com.notiglass.app.service.ListenerRecovery
import com.notiglass.app.service.NotiGlassListenerService
import com.notiglass.app.service.SummaryNotificationManager
import com.notiglass.app.ui.MainViewModel
import com.notiglass.app.ui.components.FrostedPrismBackground
import com.notiglass.app.ui.screens.AiBrainScreen
import com.notiglass.app.ui.screens.DashboardScreen
import com.notiglass.app.ui.screens.NotificationFeedScreen
import com.notiglass.app.ui.screens.OnboardingDisclosureScreen
import com.notiglass.app.ui.screens.ProminentDisclosureModal
import com.notiglass.app.ui.screens.RulesScreen
import com.notiglass.app.ui.theme.NotiGlassTheme
import com.notiglass.app.ui.theme.isDarkThemeActive
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val deepLinkTabState = mutableStateOf<Int?>(null)
    private val deepLinkCleanedBucketState = mutableStateOf(true)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshSystemStatus("PERMISSION_RESULT")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleNavigationIntent(intent)

        setContent {
            val themeMode by viewModel.themeMode.collectAsState()
            val useDynamicColor by viewModel.useDynamicColor.collectAsState()
            val appLanguage by viewModel.appLanguage.collectAsState()

            val isDark = isDarkThemeActive(themeMode)
            LaunchedEffect(isDark) {
                val barStyle = if (isDark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            val baseContext = LocalContext.current
            val effectiveLocale = remember(appLanguage, baseContext.resources.configuration) {
                when (appLanguage) {
                    AppLanguage.EN -> Locale.ENGLISH
                    AppLanguage.FA -> Locale.forLanguageTag("fa")
                    AppLanguage.SYSTEM -> baseContext.resources.configuration.locales[0]
                }
            }
            val localizedCtx = remember(baseContext, effectiveLocale) {
                val cfg = Configuration(baseContext.resources.configuration)
                cfg.setLocale(effectiveLocale)
                cfg.setLayoutDirection(effectiveLocale)
                baseContext.createConfigurationContext(cfg)
            }
            val layoutDir = if (effectiveLocale.language.equals("fa", ignoreCase = true) ||
                effectiveLocale.language.equals("ar", ignoreCase = true)
            ) {
                LayoutDirection.Rtl
            } else {
                LayoutDirection.Ltr
            }
            val isPersianUi = effectiveLocale.language.equals("fa", ignoreCase = true)

            CompositionLocalProvider(
                LocalContext provides localizedCtx,
                LocalLayoutDirection provides layoutDir
            ) {
                NotiGlassTheme(
                    themeMode = themeMode,
                    useDynamicColor = useDynamicColor
                ) {
                    NotiGlassRoot(
                        viewModel = viewModel,
                        isPersianUi = isPersianUi,
                        deepLinkTab = deepLinkTabState.value,
                        deepLinkCleanedBucket = deepLinkCleanedBucketState.value,
                        onConsumeDeepLink = { deepLinkTabState.value = null },
                        onOpenNotificationAccess = { openNotificationListenerSettings() },
                        onOpenBatterySettings = { openAppBatterySettings() },
                        onRequestPostNotifications = { requestPostNotificationsIfNeeded() }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNavigationIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        NotiGlassListenerService.ensureBound(this)
        viewModel.refreshSystemStatus("RESUME")
    }

    private fun handleNavigationIntent(intent: Intent?) {
        val targetTab = intent?.getIntExtra(SummaryNotificationManager.EXTRA_OPEN_TAB, -1) ?: -1
        if (targetTab in 0..3) {
            deepLinkTabState.value = targetTab
            if (targetTab == SummaryNotificationManager.TAB_CLEANED) {
                deepLinkCleanedBucketState.value = true
            }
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
        val component = ComponentName(this, NotiGlassListenerService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val detailIntent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).apply {
                    putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component.flattenToString())
                }
                startActivity(detailIntent)
                return
            } catch (_: Exception) {
            }
        }
        try {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (_: Exception) {
            openAppBatterySettings()
        }
    }

    private fun openAppBatterySettings() {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
            }
            startActivity(intent)
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }
}

@Composable
private fun NotiGlassRoot(
    viewModel: MainViewModel,
    isPersianUi: Boolean,
    deepLinkTab: Int?,
    deepLinkCleanedBucket: Boolean,
    onConsumeDeepLink: () -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onRequestPostNotifications: () -> Unit
) {
    val hasAcceptedDisclosure by viewModel.hasAcceptedDisclosure.collectAsState()
    val showDisclosureDialog by viewModel.showDisclosureDialog.collectAsState()
    val health by viewModel.healthSnapshot.collectAsState()
    val stats by viewModel.stats.collectAsState()
    val cleaned by viewModel.cleanedNotifications.collectAsState()
    val kept by viewModel.keptNotifications.collectAsState()
    val rules by viewModel.filterRules.collectAsState()
    val appPolicies by viewModel.appPolicies.collectAsState()
    val availableApps by viewModel.availableApps.collectAsState()
    val diagnostics by viewModel.diagnostics.collectAsState()
    val isFilterEnabled by viewModel.isFilterEnabled.collectAsState()
    val sensitivity by viewModel.sensitivity.collectAsState()
    val showCompactLog by viewModel.showCompactLog.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val useDynamicColor by viewModel.useDynamicColor.collectAsState()
    val appLanguage by viewModel.appLanguage.collectAsState()
    val toastMessage by viewModel.toastMessage.collectAsState()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var feedShowCleaned by rememberSaveable { mutableStateOf(true) }
    var onboardingSkippedForSession by rememberSaveable { mutableStateOf(false) }
    var pendingRuleDraft by remember { mutableStateOf<FilterRule?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(deepLinkTab) {
        if (deepLinkTab != null) {
            selectedTab = deepLinkTab
            if (deepLinkTab == 1) {
                feedShowCleaned = deepLinkCleanedBucket
            }
            onConsumeDeepLink()
        }
    }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeToast()
    }

    val handleEnableAccessClick = {
        if (hasAcceptedDisclosure) {
            onOpenNotificationAccess()
        } else {
            viewModel.openDisclosureDialog()
        }
    }

    FrostedPrismBackground {
        if (!hasAcceptedDisclosure && !onboardingSkippedForSession) {
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing
            ) { innerPadding ->
                Box(modifier = Modifier.padding(innerPadding)) {
                    OnboardingDisclosureScreen(
                        onAgreeAndOpenSettings = {
                            viewModel.acceptDisclosure()
                            onOpenNotificationAccess()
                        },
                        onSkipForNow = {
                            onboardingSkippedForSession = true
                        }
                    )
                }
            }
        } else {
            BackHandler(enabled = selectedTab != 0) {
                selectedTab = 0
            }

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = {
                    SnackbarHost(hostState = snackbarHostState) { data ->
                        Snackbar(snackbarData = data)
                    }
                },
                bottomBar = {
                    NavigationBar {
                        NavigationBarItem(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            icon = { Icon(Icons.Rounded.Dashboard, contentDescription = null) },
                            label = {
                                Text(
                                    text = stringResource(R.string.nav_dashboard),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                        NavigationBarItem(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (stats.cleanedTodayCount > 0) {
                                            Badge {
                                                Text(
                                                    SummaryNotificationManager.formatDigits(
                                                        stats.cleanedTodayCount.coerceAtMost(99),
                                                        isPersianUi
                                                    )
                                                )
                                            }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Rounded.Inbox, contentDescription = null)
                                }
                            },
                            label = {
                                Text(
                                    text = stringResource(R.string.nav_feed),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                        NavigationBarItem(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            icon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                            label = {
                                Text(
                                    text = stringResource(R.string.nav_rules),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                        NavigationBarItem(
                            selected = selectedTab == 3,
                            onClick = { selectedTab = 3 },
                            icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                            label = {
                                Text(
                                    text = stringResource(R.string.nav_ai_settings),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    when (selectedTab) {
                        0 -> DashboardScreen(
                            stats = stats,
                            health = health,
                            isFilterEnabled = isFilterEnabled,
                            appPolicies = appPolicies,
                            isPersianUi = isPersianUi,
                            onToggleFilter = viewModel::toggleFilter,
                            onEnableAccessClick = handleEnableAccessClick,
                            onReconnectService = viewModel::reconnectService,
                            onOpenBatterySettings = onOpenBatterySettings,
                            onJumpToFeed = { showCleaned ->
                                feedShowCleaned = showCleaned
                                selectedTab = 1
                            },
                            onJumpToRules = { selectedTab = 2 },
                            onJumpToDiagnostics = { selectedTab = 3 },
                            onSetAppPolicy = viewModel::setAppPolicy
                        )

                        1 -> NotificationFeedScreen(
                            showCleanedBucket = feedShowCleaned,
                            onSelectBucket = { feedShowCleaned = it },
                            cleanedRecords = cleaned,
                            keptRecords = kept,
                            hasNotificationAccess = health.hasNotificationAccess,
                            isPersianUi = isPersianUi,
                            onMarkImportant = viewModel::markAsImportant,
                            onMarkJunk = viewModel::markAsJunk,
                            onCreateRuleFromRecord = { rec ->
                                pendingRuleDraft = FilterRule(
                                    name = rec.appName,
                                    packageName = rec.packageName,
                                    appName = rec.appName,
                                    keyword = "",
                                    action = if (rec.decision == NotificationDecision.CLEANED) {
                                        RuleAction.KEEP
                                    } else {
                                        RuleAction.CLEAN
                                    }
                                )
                                selectedTab = 2
                            }
                        )

                        2 -> RulesScreen(
                            rules = rules,
                            appPolicies = appPolicies,
                            availableApps = availableApps,
                            isPersianUi = isPersianUi,
                            pendingRuleDraft = pendingRuleDraft,
                            onClearPendingRuleDraft = { pendingRuleDraft = null },
                            onSaveRule = viewModel::saveFilterRule,
                            onToggleRule = viewModel::toggleFilterRule,
                            onDeleteRule = viewModel::deleteFilterRule,
                            onSetAppPolicy = viewModel::setAppPolicy
                        )

                        3 -> AiBrainScreen(
                            stats = stats,
                            health = health,
                            diagnostics = diagnostics,
                            sensitivity = sensitivity,
                            showCompactLog = showCompactLog,
                            themeMode = themeMode,
                            useDynamicColor = useDynamicColor,
                            appLanguage = appLanguage,
                            isPersianUi = isPersianUi,
                            onSensitivityChange = viewModel::updateSensitivity,
                            onToggleCompactLog = viewModel::toggleCompactLog,
                            onRequestPostNotifications = onRequestPostNotifications,
                            onThemeModeChange = viewModel::updateThemeMode,
                            onDynamicColorChange = viewModel::updateDynamicColor,
                            onLanguageChange = viewModel::updateAppLanguage,
                            onTestSample = viewModel::testSampleAsync,
                            onReconnectService = viewModel::reconnectService,
                            onOpenBatterySettings = onOpenBatterySettings,
                            onClearHistory = viewModel::clearHistory,
                            onResetAiMemory = viewModel::resetAiMemory
                        )
                    }
                }
            }
        }

        if (showDisclosureDialog) {
            ProminentDisclosureModal(
                onAgreeAndOpenSettings = {
                    viewModel.acceptDisclosure()
                    onOpenNotificationAccess()
                },
                onDismiss = viewModel::dismissDisclosureDialog
            )
        }
    }
}
