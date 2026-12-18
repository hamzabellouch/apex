package com.tkno.apex.ui.main

import com.tkno.apex.ui.icon.Bolt
import com.tkno.apex.ui.icon.DataUsage
import com.tkno.apex.ui.icon.InfoOutline

import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.core.graphics.drawable.toBitmap
import com.tkno.apex.service.ManualOperationManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.res.stringResource
import com.tkno.apex.R
import com.tkno.apex.model.AppCacheInfo
import com.tkno.apex.ui.component.ConfirmButton
import com.tkno.apex.ui.component.DismissButton
import com.tkno.apex.service.CacheCleanerAccessibilityService
import com.tkno.apex.service.ServiceMode
import com.tkno.apex.ui.page.AppUpdater
import com.tkno.apex.ui.page.settings.about.UpdatePage
import com.tkno.apex.ui.page.settings.appearance.DarkThemePreferences
import com.tkno.apex.util.AppStorageHelper
import com.tkno.apex.util.RamInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class MainTab {
    Stop, Clean, Optimize, Data, Apps, Statistics, Menu
}

enum class SubScreen {
    None, Analyze, StopWhitelist, CleanWhitelist, CleanHistory, StopHistory, OptimizeHistory,
    Settings, GeneralSettings, CustomSpeedSettings, LookAndFeel, Languages, DarkTheme,
    InterfaceAndInteraction, Sponsor, Troubleshooting, About, Credits, Update
}

@Composable
fun MainScreen(
    isUsageAccessGranted: Boolean,
    isAccessibilityEnabled: Boolean,
    isInPipMode: Boolean = false,
    onEnterPip: () -> Unit = {},
    onRequestUsageAccess: () -> Unit,
    onRequestAccessibility: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val prefs = remember(context) { context.getSharedPreferences("apex_prefs", android.content.Context.MODE_PRIVATE) }

    AppUpdater()

    var isOptimizeMode by remember {
        mutableStateOf(prefs.getBoolean("optimize_mode", false))
    }

    val initialTab = remember(prefs) {
        if (prefs.getBoolean("optimize_mode", false)) {
            MainTab.Optimize
        } else {
            val isSwapped = prefs.getBoolean("tab_order_swapped", false)
            if (isSwapped) MainTab.Clean else MainTab.Stop
        }
    }

    var currentTab by remember { mutableStateOf(initialTab) }
    var currentSubScreen by rememberSaveable { mutableStateOf(SubScreen.None) }
    var isMenuSubScreenActive by remember { mutableStateOf(false) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    // System Back Button handler for SubScreens (Whitelist, Analyze, Settings, etc.)
    BackHandler(enabled = currentSubScreen != SubScreen.None) {
        when (currentSubScreen) {
            SubScreen.GeneralSettings -> currentSubScreen = SubScreen.Settings
            SubScreen.CustomSpeedSettings -> currentSubScreen = SubScreen.GeneralSettings
            SubScreen.Languages -> currentSubScreen = SubScreen.LookAndFeel
            SubScreen.DarkTheme -> currentSubScreen = SubScreen.LookAndFeel
            SubScreen.LookAndFeel -> currentSubScreen = SubScreen.Settings
            SubScreen.InterfaceAndInteraction -> currentSubScreen = SubScreen.Settings
            SubScreen.Credits -> currentSubScreen = SubScreen.About
            SubScreen.Update -> currentSubScreen = SubScreen.About
            else -> currentSubScreen = SubScreen.None
        }
    }

    // Registered after SubScreen BackHandler so closing an open drawer takes precedence
    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    // Dynamic states for storage & RAM sizes
    var installedApps by remember { mutableStateOf(emptyList<AppCacheInfo>()) }
    var totalCacheBytes by remember { mutableStateOf(0L) }
    var totalStorageBytes by remember { mutableStateOf(0L) }
    var usedStorageBytes by remember { mutableStateOf(0L) }
    var ramInfo by remember { mutableStateOf(AppStorageHelper.getRamInfo(context)) }
    var isScanning by remember { mutableStateOf(false) }

    var hideNavLabels by remember {
        mutableStateOf(prefs.getBoolean("hide_navigation_labels", false))
    }
    var hideMenuButton by remember {
        mutableStateOf(prefs.getBoolean("hide_menu_button", false))
    }
    var animateNavIndicator by remember {
        mutableStateOf(prefs.getBoolean("animate_taskbar_indicator", true))
    }
    var isHistoryEnabled by remember {
        mutableStateOf(prefs.getBoolean("history_enabled", true))
    }

    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
            if (key == "hide_navigation_labels") {
                hideNavLabels = p.getBoolean("hide_navigation_labels", false)
            } else if (key == "hide_menu_button") {
                hideMenuButton = p.getBoolean("hide_menu_button", false)
            } else if (key == "animate_taskbar_indicator") {
                animateNavIndicator = p.getBoolean("animate_taskbar_indicator", true)
            } else if (key == "history_enabled") {
                isHistoryEnabled = p.getBoolean("history_enabled", true)
            } else if (key == "optimize_mode") {
                isOptimizeMode = p.getBoolean("optimize_mode", false)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    var isPermissionSuccessCompleted by remember {
        mutableStateOf(prefs.getBoolean("permission_success_completed", false))
    }

    val loadNavOrder = remember(prefs) {
        {
            if (prefs.getBoolean("optimize_mode", false)) {
                listOf(MainTab.Optimize, MainTab.Data, MainTab.Apps, MainTab.Statistics)
            } else {
                val isSwapped = prefs.getBoolean("tab_order_swapped", false)
                if (isSwapped) {
                    listOf(MainTab.Clean, MainTab.Stop, MainTab.Apps, MainTab.Statistics)
                } else {
                    listOf(MainTab.Stop, MainTab.Clean, MainTab.Apps, MainTab.Statistics)
                }
            }
        }
    }

    val reorderableTabs = remember {
        mutableStateListOf(*loadNavOrder().toTypedArray())
    }

    LaunchedEffect(isOptimizeMode) {
        val expected = if (isOptimizeMode) {
            listOf(MainTab.Optimize, MainTab.Data, MainTab.Apps, MainTab.Statistics)
        } else {
            val isSwapped = prefs.getBoolean("tab_order_swapped", false)
            if (isSwapped) {
                listOf(MainTab.Clean, MainTab.Stop, MainTab.Apps, MainTab.Statistics)
            } else {
                listOf(MainTab.Stop, MainTab.Clean, MainTab.Apps, MainTab.Statistics)
            }
        }
        reorderableTabs.clear()
        reorderableTabs.addAll(expected)
        if (isOptimizeMode && (currentTab == MainTab.Stop || currentTab == MainTab.Clean)) {
            currentTab = MainTab.Optimize
        } else if (!isOptimizeMode && (currentTab == MainTab.Optimize || currentTab == MainTab.Data)) {
            currentTab = expected.first()
        }
    }
    var draggingIndex by remember { mutableStateOf<Int?>(null) }
    var currentDragOffset by remember { mutableStateOf(0f) }
    var itemWidthPx by remember { mutableStateOf(0f) }
    val viewConfiguration = LocalViewConfiguration.current
    val haptic = LocalHapticFeedback.current

    val isTabsSwapped = reorderableTabs.firstOrNull() == MainTab.Clean

    var stopWhitelist by remember {
        mutableStateOf(prefs.getStringSet("stop_whitelist", emptySet()) ?: emptySet())
    }

    var cleanWhitelist by remember {
        mutableStateOf(prefs.getStringSet("clean_whitelist", emptySet()) ?: emptySet())
    }

    fun updateStopWhitelist(newSet: Set<String>) {
        stopWhitelist = newSet
        prefs.edit().putStringSet("stop_whitelist", newSet).apply()
    }

    fun updateCleanWhitelist(newSet: Set<String>) {
        cleanWhitelist = newSet
        prefs.edit().putStringSet("clean_whitelist", newSet).apply()
    }

    // Target User apps AND allowed pre-installed system apps for Stop action
    val stoppableUserAppsOnly = remember(installedApps) {
        installedApps.filter { it.isStoppable }
    }

    // Target cleanable apps for Clean action
    val cleanableAppsOnly = remember(installedApps) {
        installedApps.filter { it.isCleanable }
    }

    var isIgnoreTinyCache by remember {
        mutableStateOf(prefs.getBoolean("ignore_tiny_cache", false))
    }

    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
            if (key == "ignore_tiny_cache") {
                isIgnoreTinyCache = p.getBoolean("ignore_tiny_cache", false)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    // ONLY apps that actually have cache (> 0 Bytes or >= 3 MB if ignore_tiny_cache enabled) for Clean actions (excluding clean whitelist)
    val appsWithCacheOnly = remember(cleanableAppsOnly, cleanWhitelist, isIgnoreTinyCache) {
        val minCacheBytes = if (isIgnoreTinyCache) 3 * 1024 * 1024L else 1L
        cleanableAppsOnly.filter { it.cacheBytes >= minCacheBytes && it.packageName !in cleanWhitelist }
    }

    // Total cache bytes excluding clean whitelist (strictly synchronized with appsWithCacheOnly)
    val filteredTotalCacheBytes = remember(appsWithCacheOnly) {
        appsWithCacheOnly.sumOf { it.cacheBytes }
    }

    // Tracking stopped & cleaned packages to update counts and state in real-time across session
    var stoppedPackages by remember { mutableStateOf(setOf<String>()) }
    var cleanedPackages by remember { mutableStateOf(setOf<String>()) }
    var successfulPackages by remember { mutableStateOf(setOf<String>()) }
    var optimizeSucceededStopPackages by remember { mutableStateOf(setOf<String>()) }
    var optimizeSucceededCleanPackages by remember { mutableStateOf(setOf<String>()) }

    fun applySessionOverrides(apps: List<AppCacheInfo>): List<AppCacheInfo> {
        if (stoppedPackages.isEmpty() && cleanedPackages.isEmpty()) return apps
        return apps.map { app ->
            var modified = app
            if (app.packageName in stoppedPackages) {
                modified = modified.copy(isStopped = true)
            }
            if (app.packageName in cleanedPackages) {
                modified = modified.copy(cacheBytes = 0L, cacheSizeString = "0 KB")
            }
            modified
        }
    }

    // ONLY apps that are active and NOT force-stopped and NOT in stop whitelist
    val activeRunningUserApps = remember(stoppableUserAppsOnly, stoppedPackages, stopWhitelist) {
        stoppableUserAppsOnly.filter { !it.isStopped && it.packageName !in stoppedPackages && it.packageName !in stopWhitelist }
    }

    // Union of apps needing Stop and/or Clean for Optimize mode
    val optimizeStopTargetSet = remember(activeRunningUserApps) {
        activeRunningUserApps
            .filter { !AppStorageHelper.isProtectedFromStop(it.packageName) }
            .map { it.packageName }
            .toSet()
    }
    val optimizeCleanTargetSet = remember(appsWithCacheOnly) {
        appsWithCacheOnly.map { it.packageName }.toSet()
    }
    val optimizeTargetPackages = remember(optimizeStopTargetSet, optimizeCleanTargetSet) {
        (optimizeStopTargetSet + optimizeCleanTargetSet).toList()
    }

    // Operation cleaning progress states
    var showCleaningOverlay by remember { mutableStateOf(false) }
    var currentCleaningAppIndex by remember { mutableStateOf(0) }
    var currentCleaningAppName by remember { mutableStateOf("") }
    var currentCleaningPackage by remember { mutableStateOf<String?>(null) }
    var currentProcessingPackages by remember { mutableStateOf(emptyList<String>()) }
    var cleaningProgress by remember { mutableStateOf(0f) }

    // Dialog trigger
    var showAccessibilityPromptDialog by remember { mutableStateOf(false) }
    var accessibilityPromptMode by remember { mutableStateOf(ServiceMode.CLEAR_CACHE) }
    var showModeSelectionDialog by remember { mutableStateOf<ServiceMode?>(null) }

    var showOperationDoneScreen by remember { mutableStateOf(false) }
    var completedActionType by remember { mutableStateOf("STOP") }
    var completedAppsCount by remember { mutableStateOf(0) }
    var completedCleanedBytes by remember { mutableStateOf(0L) }
    var hasCompletedStopSession by remember { mutableStateOf(false) }
    var hasCompletedCleanSession by remember { mutableStateOf(false) }
    var hasCompletedOptimizeSession by remember { mutableStateOf(false) }

    val isShowingPermissionScreen = !isUsageAccessGranted ||
            (showAccessibilityPromptDialog && !isAccessibilityEnabled) ||
            (isUsageAccessGranted && isAccessibilityEnabled && !isPermissionSuccessCompleted) ||
            showOperationDoneScreen

    val accentBlue = Color(0xFF48AFFF)
    val stopOrange = Color(0xFFFF6D00)
    val optimizePurple = OptimizePurple
    val androidGreen = Color(0xFF3DDC84)
    val menuGray = MaterialTheme.colorScheme.onSurface
    val appBackground = MaterialTheme.colorScheme.background

    fun setupOperationCallbacks(packages: List<String>, mode: ServiceMode) {
        successfulPackages = emptySet()
        optimizeSucceededStopPackages = emptySet()
        optimizeSucceededCleanPackages = emptySet()
        val initialCacheMap = installedApps.associate { it.packageName to it.cacheBytes }

        val onProgress: (Int, Int, String) -> Unit = { index, total, packageName ->
            val totalCount = if (total > 0) total else packages.size.coerceAtLeast(1)
            currentCleaningAppIndex = (index + 1).coerceIn(1, totalCount)
            currentCleaningPackage = packageName
            
            val pm = context.packageManager
            val appLabel = try {
                val appInfo = pm.getApplicationInfo(packageName, 0)
                appInfo.loadLabel(pm).toString()
            } catch (e: Exception) {
                packageName
            }
            currentCleaningAppName = appLabel
            cleaningProgress = if (totalCount > 0) ((index + 1).toFloat() / totalCount.toFloat()).coerceIn(0f, 1f) else 0f
        }

        val onItemResult: (String, Boolean, ServiceMode) -> Unit = { packageName, success, itemMode ->
            if (success) {
                successfulPackages = successfulPackages + packageName
                if (itemMode == ServiceMode.FORCE_STOP) {
                    stoppedPackages = stoppedPackages + packageName
                    optimizeSucceededStopPackages = optimizeSucceededStopPackages + packageName
                } else {
                    cleanedPackages = cleanedPackages + packageName
                    optimizeSucceededCleanPackages = optimizeSucceededCleanPackages + packageName
                }
                installedApps = applySessionOverrides(installedApps)
                totalCacheBytes = installedApps.sumOf { it.cacheBytes }
            }
        }

        val onComplete: () -> Unit = {
            scope.launch(Dispatchers.Main) {
                val targetSet = successfulPackages
                val stoppedSetSnapshot = optimizeSucceededStopPackages
                val cleanedSetSnapshot = optimizeSucceededCleanPackages

                val finishedMode = mode
                when (finishedMode) {
                    ServiceMode.FORCE_STOP -> {
                        hasCompletedStopSession = true
                        completedActionType = "STOP"
                        completedAppsCount = targetSet.size
                        completedCleanedBytes = 0L
                        currentTab = MainTab.Stop
                    }
                    ServiceMode.STOP_AND_CLEAN -> {
                        hasCompletedOptimizeSession = true
                        completedActionType = "OPTIMIZE"
                        completedAppsCount = stoppedSetSnapshot.size
                        completedCleanedBytes = cleanedSetSnapshot.sumOf { pkg -> initialCacheMap[pkg] ?: 0L }
                        currentTab = MainTab.Optimize
                    }
                    ServiceMode.CLEAR_CACHE -> {
                        hasCompletedCleanSession = true
                        completedActionType = "CLEAN"
                        completedAppsCount = targetSet.size
                        completedCleanedBytes = targetSet.sumOf { pkg -> initialCacheMap[pkg] ?: 0L }
                        currentTab = MainTab.Clean
                    }
                }

                // INSTANT (0ms) Main Thread UI State Update
                installedApps = applySessionOverrides(installedApps)
                totalCacheBytes = installedApps.sumOf { it.cacheBytes }

                showCleaningOverlay = false
                currentCleaningPackage = null
                currentCleaningAppIndex = packages.size
                cleaningProgress = 1f
                currentCleaningAppName = ""
                currentSubScreen = SubScreen.None
                showOperationDoneScreen = true

                // Offload History Recording & OS StorageStats refresh to background thread (0ms UI lag)
                scope.launch(Dispatchers.IO) {
                    if (isHistoryEnabled) {
                        val pm = context.packageManager
                        val now = System.currentTimeMillis()
                        if (finishedMode == ServiceMode.FORCE_STOP || finishedMode == ServiceMode.STOP_AND_CLEAN) {
                            val stopTargets = if (finishedMode == ServiceMode.STOP_AND_CLEAN) stoppedSetSnapshot else targetSet
                            if (stopTargets.isNotEmpty()) {
                                val entries = stopTargets.map { pkg ->
                                    val label = try {
                                        val info = pm.getApplicationInfo(pkg, 0)
                                        info.loadLabel(pm).toString()
                                    } catch (e: Exception) {
                                        pkg
                                    }
                                    com.tkno.apex.util.StopHistoryEntry(packageName = pkg, appName = label, timestamp = now)
                                }
                                com.tkno.apex.util.HistoryManager.addStopRecords(context, entries)
                            }
                        }
                        if (finishedMode == ServiceMode.CLEAR_CACHE || finishedMode == ServiceMode.STOP_AND_CLEAN) {
                            val cleanTargets = if (finishedMode == ServiceMode.STOP_AND_CLEAN) cleanedSetSnapshot else targetSet
                            if (cleanTargets.isNotEmpty()) {
                                val entries = cleanTargets.map { pkg ->
                                    val appInfo = installedApps.find { it.packageName == pkg }
                                    val label = appInfo?.name ?: try {
                                        val info = pm.getApplicationInfo(pkg, 0)
                                        info.loadLabel(pm).toString()
                                    } catch (e: Exception) {
                                        pkg
                                    }
                                    val bytes = initialCacheMap[pkg] ?: appInfo?.cacheBytes ?: 0L
                                    com.tkno.apex.util.CleanHistoryEntry(packageName = pkg, appName = label, bytesCleared = bytes, timestamp = now)
                                }
                                com.tkno.apex.util.HistoryManager.addCleanRecords(context, entries)
                            }
                        }
                    }

                    val freshApps = applySessionOverrides(AppStorageHelper.getInstalledAppsWithCache(context, forceRefresh = true))
                    val freshTotalBytes = freshApps.sumOf { it.cacheBytes }
                    val freshTotalStorage = AppStorageHelper.getTotalStorageBytes(context)
                    val freshUsedStorage = AppStorageHelper.getUsedStorageBytes(context)
                    
                    withContext(Dispatchers.Main) {
                        installedApps = freshApps
                        totalCacheBytes = freshTotalBytes
                        totalStorageBytes = freshTotalStorage
                        usedStorageBytes = freshUsedStorage
                    }
                }
            }
        }

        CacheCleanerAccessibilityService.progressCallback = onProgress
        CacheCleanerAccessibilityService.itemResultCallback = onItemResult
        CacheCleanerAccessibilityService.completionCallback = onComplete

        ManualOperationManager.progressCallback = onProgress
        ManualOperationManager.itemResultCallback = onItemResult
        ManualOperationManager.completionCallback = onComplete
    }

    fun startAutoOperation(
        packages: List<String>,
        mode: ServiceMode,
        stopPackages: Set<String> = emptySet(),
        cleanPackages: Set<String> = emptySet()
    ) {
        val effectivePackages = when (mode) {
            ServiceMode.FORCE_STOP -> packages.filter { !AppStorageHelper.isProtectedFromStop(it) }
            ServiceMode.STOP_AND_CLEAN -> packages.filter { it in stopPackages || it in cleanPackages }
            else -> packages
        }
        if (effectivePackages.isEmpty()) {
            val toastRes = when (mode) {
                ServiceMode.FORCE_STOP -> R.string.toast_all_bg_apps_stopped
                ServiceMode.STOP_AND_CLEAN -> R.string.toast_all_optimized
                else -> R.string.toast_all_cache_cleaned
            }
            Toast.makeText(context, context.getString(toastRes), Toast.LENGTH_SHORT).show()
            return
        }
        currentProcessingPackages = effectivePackages
        if (mode == ServiceMode.CLEAR_CACHE || mode == ServiceMode.STOP_AND_CLEAN) {
            completedCleanedBytes = filteredTotalCacheBytes
        }
        currentCleaningAppIndex = 1
        val firstPkg = effectivePackages.first()
        currentCleaningPackage = firstPkg
        val pm = context.packageManager
        currentCleaningAppName = try {
            val info = pm.getApplicationInfo(firstPkg, 0)
            info.loadLabel(pm).toString()
        } catch (e: Exception) {
            firstPkg
        }
        cleaningProgress = if (effectivePackages.isNotEmpty()) (1f / effectivePackages.size.toFloat()) else 0f
        showCleaningOverlay = true
        setupOperationCallbacks(effectivePackages, mode)
        onEnterPip()
        CacheCleanerAccessibilityService.startCleaning(
            context = context,
            packages = effectivePackages,
            mode = mode,
            stopPackages = stopPackages,
            cleanPackages = cleanPackages
        )
    }

    fun startManualOperation(packages: List<String>, mode: ServiceMode) {
        val effectivePackages = if (mode == ServiceMode.FORCE_STOP) {
            packages.filter { !AppStorageHelper.isProtectedFromStop(it) }
        } else {
            packages
        }
        if (effectivePackages.isEmpty()) {
            val toastRes = if (mode == ServiceMode.FORCE_STOP) R.string.toast_all_bg_apps_stopped else R.string.toast_all_cache_cleaned
            Toast.makeText(context, context.getString(toastRes), Toast.LENGTH_SHORT).show()
            return
        }
        currentProcessingPackages = effectivePackages
        if (mode == ServiceMode.CLEAR_CACHE) {
            completedCleanedBytes = filteredTotalCacheBytes
        }
        currentCleaningAppIndex = 1
        val firstPkg = effectivePackages.first()
        currentCleaningPackage = firstPkg
        val pm = context.packageManager
        currentCleaningAppName = try {
            val info = pm.getApplicationInfo(firstPkg, 0)
            info.loadLabel(pm).toString()
        } catch (e: Exception) {
            firstPkg
        }
        cleaningProgress = if (effectivePackages.isNotEmpty()) (1f / effectivePackages.size.toFloat()) else 0f
        showCleaningOverlay = true
        setupOperationCallbacks(effectivePackages, mode)
        onEnterPip()
        ManualOperationManager.start(context, effectivePackages, mode = mode)
    }

    fun handleStartStop(forcedMode: Int? = null) {
        if (!isUsageAccessGranted) {
            onRequestUsageAccess()
            return
        }
        val mode = forcedMode ?: prefs.getInt("force_stop_mode", 1)
        if (mode == 2) {
            showModeSelectionDialog = ServiceMode.FORCE_STOP
            return
        }

        val packages = if (activeRunningUserApps.isNotEmpty()) {
            activeRunningUserApps.map { it.packageName }
        } else {
            stoppableUserAppsOnly.filter { it.packageName !in stopWhitelist }.map { it.packageName }
        }

        if (packages.isEmpty()) {
            Toast.makeText(context, context.getString(R.string.toast_all_bg_apps_stopped), Toast.LENGTH_SHORT).show()
            return
        }

        if (mode == 0) {
            startManualOperation(packages, ServiceMode.FORCE_STOP)
        } else {
            if (!isAccessibilityEnabled) {
                accessibilityPromptMode = ServiceMode.FORCE_STOP
                showAccessibilityPromptDialog = true
            } else {
                startAutoOperation(packages, ServiceMode.FORCE_STOP)
            }
        }
    }

    fun handleStartClean(forcedMode: Int? = null) {
        if (!isUsageAccessGranted) {
            onRequestUsageAccess()
            return
        }
        val mode = forcedMode ?: prefs.getInt("cleaning_mode", 1)
        if (mode == 2) {
            showModeSelectionDialog = ServiceMode.CLEAR_CACHE
            return
        }

        val packages = appsWithCacheOnly.map { it.packageName }

        if (packages.isEmpty()) {
            Toast.makeText(context, context.getString(R.string.toast_all_cache_cleaned), Toast.LENGTH_SHORT).show()
            return
        }

        if (mode == 0) {
            startManualOperation(packages, ServiceMode.CLEAR_CACHE)
        } else {
            if (!isAccessibilityEnabled) {
                accessibilityPromptMode = ServiceMode.CLEAR_CACHE
                showAccessibilityPromptDialog = true
            } else {
                startAutoOperation(packages, ServiceMode.CLEAR_CACHE)
            }
        }
    }

    fun handleStartOptimize() {
        if (!isUsageAccessGranted) {
            onRequestUsageAccess()
            return
        }

        if (optimizeTargetPackages.isEmpty()) {
            Toast.makeText(context, context.getString(R.string.toast_all_optimized), Toast.LENGTH_SHORT).show()
            return
        }

        if (!isAccessibilityEnabled) {
            accessibilityPromptMode = ServiceMode.STOP_AND_CLEAN
            showAccessibilityPromptDialog = true
        } else {
            startAutoOperation(
                packages = optimizeTargetPackages,
                mode = ServiceMode.STOP_AND_CLEAN,
                stopPackages = optimizeStopTargetSet,
                cleanPackages = optimizeCleanTargetSet
            )
        }
    }

    // Load actual apps & system metrics ONLY when app is actively open and in focus (resumes on foreground, halts completely when paused/closed)
    LaunchedEffect(lifecycleOwner, isUsageAccessGranted, showCleaningOverlay) {
        if (isUsageAccessGranted && !showCleaningOverlay) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                isScanning = true
                // ULTRA-FAST (0ms) Instant initial fetch when user enters/resumes app
                val initialApps = applySessionOverrides(AppStorageHelper.getInstalledAppsWithCache(context, forceRefresh = true))
                installedApps = initialApps
                totalCacheBytes = initialApps.sumOf { it.cacheBytes }
                totalStorageBytes = withContext(Dispatchers.IO) { AppStorageHelper.getTotalStorageBytes(context) }
                usedStorageBytes = withContext(Dispatchers.IO) { AppStorageHelper.getUsedStorageBytes(context) }
                ramInfo = AppStorageHelper.getRamInfo(context)
                isScanning = false

                // Real-time live update loop (Runs ONLY while app is actively open in foreground)
                while (true) {
                    ramInfo = AppStorageHelper.getRamInfo(context)

                    val rawApps = AppStorageHelper.getInstalledAppsWithCache(context, forceRefresh = true)
                    
                    // Release session overrides for apps that have actually restarted or generated cache in OS
                    if (stoppedPackages.isNotEmpty()) {
                        stoppedPackages = stoppedPackages.filterTo(mutableSetOf()) { pkg ->
                            val raw = rawApps.find { it.packageName == pkg }
                            raw != null && raw.isStopped
                        }
                    }
                    if (cleanedPackages.isNotEmpty()) {
                        cleanedPackages = cleanedPackages.filterTo(mutableSetOf()) { pkg ->
                            val raw = rawApps.find { it.packageName == pkg }
                            raw != null && raw.cacheBytes == 0L
                        }
                    }

                    val apps = applySessionOverrides(rawApps)
                    val totalBytes = apps.sumOf { it.cacheBytes }
                    val totalStorage = withContext(Dispatchers.IO) { AppStorageHelper.getTotalStorageBytes(context) }
                    val usedStorage = withContext(Dispatchers.IO) { AppStorageHelper.getUsedStorageBytes(context) }

                    val isDataChanged = installedApps.size != apps.size ||
                            totalCacheBytes != totalBytes ||
                            totalStorageBytes != totalStorage ||
                            usedStorageBytes != usedStorage ||
                            installedApps.zip(apps).any { (old, new) ->
                                old.packageName != new.packageName || old.cacheBytes != new.cacheBytes || old.isStopped != new.isStopped
                            }

                    if (isDataChanged) {
                        installedApps = apps
                        totalCacheBytes = totalBytes
                        totalStorageBytes = totalStorage
                        usedStorageBytes = usedStorage
                    }

                    kotlinx.coroutines.delay(1500L) // Continuous live pulse
                }
            }
        }
    }

    // Clean up callbacks if cleaning overlay is closed
    LaunchedEffect(showCleaningOverlay) {
        if (!showCleaningOverlay && !showOperationDoneScreen) {
            CacheCleanerAccessibilityService.stopCleaning()
            ManualOperationManager.stop(context)
            currentCleaningPackage = null
        }
    }

    if (isInPipMode) {
        val activeServiceMode = if (ManualOperationManager.isRunning) {
            ManualOperationManager.currentMode
        } else {
            CacheCleanerAccessibilityService.currentMode
        }
        val pipAccentColor = when (activeServiceMode) {
            ServiceMode.STOP_AND_CLEAN -> optimizePurple
            ServiceMode.FORCE_STOP -> stopOrange
            ServiceMode.CLEAR_CACHE -> accentBlue
        }
        val totalCount = currentProcessingPackages.size.coerceAtLeast(1)
        val displayIndex = currentCleaningAppIndex.coerceIn(1, totalCount)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0E141D))
        ) {
            // 1. Top Section: Cyan/Orange/Purple Progress Line
            LinearProgressIndicator(
                progress = { cleaningProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp),
                color = pipAccentColor,
                trackColor = Color(0xFF1B2636)
            )

            // 2. Middle Section: Body Container with Centered Title
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 2.dp)
            ) {
                val titleText = when {
                    showOperationDoneScreen -> stringResource(R.string.done)
                    activeServiceMode == ServiceMode.STOP_AND_CLEAN -> stringResource(R.string.pip_optimizing)
                    activeServiceMode == ServiceMode.FORCE_STOP -> stringResource(R.string.pip_force_stopping)
                    else -> stringResource(R.string.pip_cleaning_cache)
                }
                Text(
                    text = titleText,
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // 3. Bottom Section: Full-Width Bright Cyan/Orange Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .background(pipAccentColor),
                contentAlignment = Alignment.Center
            ) {
                val statusText = if (showOperationDoneScreen) {
                    stringResource(R.string.done)
                } else {
                    currentCleaningAppName
                }
                Text(
                    text = "\u200E# $displayIndex/$totalCount\u200E  $statusText",
                    color = Color(0xFF090D10),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
        }
        return
    }

    val unselectedNavColor = MaterialTheme.colorScheme.onSurface

    val isBottomBarVisible = currentSubScreen == SubScreen.None && !isShowingPermissionScreen

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !isShowingPermissionScreen,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier
                    .width(320.dp)
                    .fillMaxHeight(),
                drawerShape = RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp),
                drawerContainerColor = MaterialTheme.colorScheme.surface,
                windowInsets = DrawerDefaults.windowInsets
            ) {
                MainMenuList(
                    currentSubScreen = currentSubScreen,
                    onCloseDrawer = {
                        scope.launch { drawerState.close() }
                    },
                    onNavigateTo = { menuSub ->
                        scope.launch {
                            drawerState.close()
                            delay(50)
                            currentSubScreen = when (menuSub) {
                                MenuSubScreen.Settings -> SubScreen.Settings
                                MenuSubScreen.Sponsor -> SubScreen.Sponsor
                                MenuSubScreen.Troubleshooting -> SubScreen.Troubleshooting
                                MenuSubScreen.About -> SubScreen.About
                                else -> SubScreen.None
                            }
                        }
                    }
                )
            }
        }
    ) {
        Scaffold(
            bottomBar = {
                AnimatedVisibility(
                    visible = isBottomBarVisible,
                    enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(220)) + fadeIn(animationSpec = tween(220)),
                    exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(200)) + fadeOut(animationSpec = tween(200))
                ) {
                    Box(
                        modifier = Modifier
                            .navigationBarsPadding()
                            .fillMaxWidth()
                            .padding(bottom = 16.dp, start = 22.dp, end = 22.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.95f),
                                shape = RoundedCornerShape(percent = 50),
                                tonalElevation = 0.dp,
                                shadowElevation = 0.dp,
                                modifier = Modifier
                                    .height(64.dp)
                                    .fillMaxWidth()
                                    .onGloballyPositioned { coordinates ->
                                        val totalWidth = coordinates.size.width.toFloat()
                                        if (totalWidth > 0 && reorderableTabs.isNotEmpty()) {
                                            itemWidthPx = totalWidth / reorderableTabs.size.toFloat()
                                        }
                                    }
                            ) {
                                if (animateNavIndicator) {
                                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                        val itemCount = reorderableTabs.size.coerceAtLeast(1)
                                        val horizontalMargin = 6.dp
                                        val verticalMargin = if (hideNavLabels) 10.dp else 6.dp
                                        val itemSpacing = 4.dp

                                        val totalReservedSpacing = horizontalMargin * 2 + itemSpacing * (itemCount - 1)
                                        val slotWidth = (maxWidth - totalReservedSpacing) / itemCount

                                        val indicatorWidth = if (hideNavLabels) 56.dp.coerceAtMost(slotWidth) else slotWidth
                                        val indicatorHeight = 64.dp - verticalMargin * 2

                                        val activeIndex = reorderableTabs.indexOf(currentTab).coerceIn(0, itemCount - 1)
                                        val slotLeft = horizontalMargin + (slotWidth + itemSpacing) * activeIndex
                                        val targetOffsetX = slotLeft + (slotWidth - indicatorWidth) / 2

                                        val animatedOffsetX by animateDpAsState(
                                            targetValue = targetOffsetX,
                                            animationSpec = spring(
                                                dampingRatio = 0.8f,
                                                stiffness = Spring.StiffnessMediumLow
                                            ),
                                            label = "indicatorOffsetX"
                                        )

                                        val activeTabColor = when (currentTab) {
                                            MainTab.Stop -> stopOrange
                                            MainTab.Clean -> accentBlue
                                            MainTab.Optimize -> optimizePurple
                                            MainTab.Data -> accentBlue
                                            MainTab.Apps -> androidGreen
                                            MainTab.Statistics -> Color(0xFFFF5252)
                                            else -> stopOrange
                                        }

                                        val animatedIndicatorColor by animateColorAsState(
                                            targetValue = activeTabColor.copy(alpha = 0.22f),
                                            animationSpec = tween(250),
                                            label = "slidingIndicatorColor"
                                        )

                                        // Sliding Pill Indicator / Halo
                                        Box(
                                            modifier = Modifier
                                                .offset(x = animatedOffsetX, y = verticalMargin)
                                                .width(indicatorWidth)
                                                .height(indicatorHeight)
                                                .clip(RoundedCornerShape(percent = 50))
                                                .background(animatedIndicatorColor)
                                        )

                                        // Row of tabs
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(itemSpacing),
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = horizontalMargin, vertical = verticalMargin)
                                        ) {
                                            reorderableTabs.forEachIndexed { index, tab ->
                                                val isSelected = currentTab == tab
                                                val isDragging = draggingIndex == index
                                                val canDrag = !isOptimizeMode && index < 2

                                                val (tabLabel, tabIcon, tabColor) = when (tab) {
                                                    MainTab.Stop -> Triple(stringResource(R.string.nav_stop), Icons.Default.Block, stopOrange)
                                                    MainTab.Clean -> Triple(stringResource(R.string.nav_clean), Icons.Default.CleaningServices, accentBlue)
                                                    MainTab.Optimize -> Triple(stringResource(R.string.nav_optimize), Bolt, optimizePurple)
                                                    MainTab.Data -> Triple(stringResource(R.string.nav_data), InfoOutline, accentBlue)
                                                    MainTab.Apps -> Triple(stringResource(R.string.nav_apps), Icons.Default.Android, androidGreen)
                                                    MainTab.Statistics -> Triple(stringResource(R.string.nav_statistics), DataUsage, Color(0xFFFF5252))
                                                    else -> Triple("", Icons.Default.Block, stopOrange)
                                                }

                                                val iconTint by animateColorAsState(
                                                    targetValue = if (isSelected) tabColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    animationSpec = tween(250),
                                                    label = "iconTint_$index"
                                                )

                                                val textColor by animateColorAsState(
                                                    targetValue = if (isSelected) tabColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                                    animationSpec = tween(250),
                                                    label = "textColor_$index"
                                                )

                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxHeight()
                                                        .graphicsLayer {
                                                            if (isDragging) {
                                                                translationX = currentDragOffset
                                                                scaleX = 1.12f
                                                                scaleY = 1.12f
                                                            }
                                                        }
                                                        .clickable(
                                                            interactionSource = remember { MutableInteractionSource() },
                                                            indication = null
                                                        ) {
                                                            currentTab = tab
                                                        }
                                                        .then(
                                                            if (canDrag) {
                                                                Modifier.pointerInput(index) {
                                                                    awaitEachGesture {
                                                                        val down = awaitFirstDown(requireUnconsumed = false)
                                                                        var isLongPressActive = false

                                                                        val longPressTimer = scope.launch {
                                                                            delay(viewConfiguration.longPressTimeoutMillis)
                                                                            isLongPressActive = true
                                                                            draggingIndex = index
                                                                            currentDragOffset = 0f
                                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                        }

                                                                        val pointer = down.id
                                                                        while (true) {
                                                                            val event = awaitPointerEvent()
                                                                            val change = event.changes.firstOrNull { it.id == pointer }

                                                                            if (change == null || !change.pressed) {
                                                                                longPressTimer.cancel()
                                                                                if (isLongPressActive) {
                                                                                    draggingIndex = null
                                                                                    currentDragOffset = 0f
                                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                                }
                                                                                break
                                                                            }

                                                                            if (!isLongPressActive) {
                                                                                val diff = change.position - down.position
                                                                                if (diff.getDistance() > viewConfiguration.touchSlop) {
                                                                                    longPressTimer.cancel()
                                                                                }
                                                                            } else {
                                                                                change.consume()
                                                                                val deltaX = change.position.x - change.previousPosition.x
                                                                                val activeIndex = draggingIndex ?: break
                                                                                currentDragOffset += deltaX

                                                                                val threshold = if (itemWidthPx > 0f) itemWidthPx * 0.5f else 100f

                                                                                if (currentDragOffset > threshold && activeIndex == 0) {
                                                                                    val temp = reorderableTabs[0]
                                                                                    reorderableTabs[0] = reorderableTabs[1]
                                                                                    reorderableTabs[1] = temp
                                                                                    draggingIndex = 1
                                                                                    currentDragOffset -= itemWidthPx
                                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                                    prefs.edit().putBoolean("tab_order_swapped", reorderableTabs[0] == MainTab.Clean).apply()
                                                                                } else if (currentDragOffset < -threshold && activeIndex == 1) {
                                                                                    val temp = reorderableTabs[1]
                                                                                    reorderableTabs[1] = reorderableTabs[0]
                                                                                    reorderableTabs[0] = temp
                                                                                    draggingIndex = 0
                                                                                    currentDragOffset += itemWidthPx
                                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                                    prefs.edit().putBoolean("tab_order_swapped", reorderableTabs[0] == MainTab.Clean).apply()
                                                                                }
                                                                            }
                                                                        }
                                                                    }
                                                                }
                                                            } else Modifier
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Column(
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.Center,
                                                        modifier = Modifier.padding(horizontal = 4.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = tabIcon,
                                                            contentDescription = tabLabel,
                                                            tint = iconTint,
                                                            modifier = Modifier.size(22.dp)
                                                        )
                                                        if (!hideNavLabels) {
                                                            Text(
                                                                text = tabLabel,
                                                                style = MaterialTheme.typography.labelSmall.copy(
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    fontSize = 11.sp
                                                                ),
                                                                color = textColor,
                                                                maxLines = 1,
                                                                modifier = Modifier.padding(top = 2.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        if (isScanning) {
                                            LinearProgressIndicator(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(3.dp)
                                                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                                                    .align(Alignment.TopCenter),
                                                color = when (currentTab) {
                                                    MainTab.Stop -> stopOrange
                                                    MainTab.Clean -> accentBlue
                                                    MainTab.Optimize -> optimizePurple
                                                    MainTab.Data -> accentBlue
                                                    MainTab.Apps -> androidGreen
                                                    MainTab.Statistics -> Color(0xFFFF5252)
                                                    MainTab.Menu -> accentBlue
                                                },
                                                trackColor = Color.Transparent
                                            )
                                        }
                                    }
                                } else {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 6.dp)
                                        ) {
                                            reorderableTabs.forEachIndexed { index, tab ->
                                                val isSelected = currentTab == tab
                                                val isDragging = draggingIndex == index
                                                val canDrag = !isOptimizeMode && index < 2

                                                val (tabLabel, tabIcon, tabColor) = when (tab) {
                                                    MainTab.Stop -> Triple(stringResource(R.string.nav_stop), Icons.Default.Block, stopOrange)
                                                    MainTab.Clean -> Triple(stringResource(R.string.nav_clean), Icons.Default.CleaningServices, accentBlue)
                                                    MainTab.Optimize -> Triple(stringResource(R.string.nav_optimize), Bolt, optimizePurple)
                                                    MainTab.Data -> Triple(stringResource(R.string.nav_data), InfoOutline, accentBlue)
                                                    MainTab.Apps -> Triple(stringResource(R.string.nav_apps), Icons.Default.Android, androidGreen)
                                                    MainTab.Statistics -> Triple(stringResource(R.string.nav_statistics), DataUsage, Color(0xFFFF5252))
                                                    else -> Triple("", Icons.Default.Block, stopOrange)
                                                }

                                                val indicatorColor by animateColorAsState(
                                                    targetValue = if (isSelected) tabColor.copy(alpha = 0.22f) else Color.Transparent,
                                                    animationSpec = tween(250),
                                                    label = "indicatorColor_$index"
                                                )

                                                val iconTint by animateColorAsState(
                                                    targetValue = if (isSelected) tabColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    animationSpec = tween(250),
                                                    label = "iconTint_$index"
                                                )

                                                val textColor by animateColorAsState(
                                                    targetValue = if (isSelected) tabColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                                    animationSpec = tween(250),
                                                    label = "textColor_$index"
                                                )

                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxHeight()
                                                        .graphicsLayer {
                                                            if (isDragging) {
                                                                translationX = currentDragOffset
                                                                scaleX = 1.12f
                                                                scaleY = 1.12f
                                                            }
                                                        }
                                                        .clickable(
                                                            interactionSource = remember { MutableInteractionSource() },
                                                            indication = null
                                                        ) {
                                                            currentTab = tab
                                                        }
                                                        .then(
                                                            if (canDrag) {
                                                                Modifier.pointerInput(index) {
                                                                    awaitEachGesture {
                                                                        val down = awaitFirstDown(requireUnconsumed = false)
                                                                        var isLongPressActive = false

                                                                        val longPressTimer = scope.launch {
                                                                            delay(viewConfiguration.longPressTimeoutMillis)
                                                                            isLongPressActive = true
                                                                            draggingIndex = index
                                                                            currentDragOffset = 0f
                                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                        }

                                                                        val pointer = down.id
                                                                        while (true) {
                                                                            val event = awaitPointerEvent()
                                                                            val change = event.changes.firstOrNull { it.id == pointer }

                                                                            if (change == null || !change.pressed) {
                                                                                longPressTimer.cancel()
                                                                                if (isLongPressActive) {
                                                                                    draggingIndex = null
                                                                                    currentDragOffset = 0f
                                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                                }
                                                                                break
                                                                            }

                                                                            if (!isLongPressActive) {
                                                                                val diff = change.position - down.position
                                                                                if (diff.getDistance() > viewConfiguration.touchSlop) {
                                                                                    longPressTimer.cancel()
                                                                                }
                                                                            } else {
                                                                                change.consume()
                                                                                val deltaX = change.position.x - change.previousPosition.x
                                                                                val activeIndex = draggingIndex ?: break
                                                                                currentDragOffset += deltaX

                                                                                val threshold = if (itemWidthPx > 0f) itemWidthPx * 0.5f else 100f

                                                                                if (currentDragOffset > threshold && activeIndex == 0) {
                                                                                    val temp = reorderableTabs[0]
                                                                                    reorderableTabs[0] = reorderableTabs[1]
                                                                                    reorderableTabs[1] = temp
                                                                                    draggingIndex = 1
                                                                                    currentDragOffset -= itemWidthPx
                                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                                    prefs.edit().putBoolean("tab_order_swapped", reorderableTabs[0] == MainTab.Clean).apply()
                                                                                } else if (currentDragOffset < -threshold && activeIndex == 1) {
                                                                                    val temp = reorderableTabs[1]
                                                                                    reorderableTabs[1] = reorderableTabs[0]
                                                                                    reorderableTabs[0] = temp
                                                                                    draggingIndex = 0
                                                                                    currentDragOffset += itemWidthPx
                                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                                    prefs.edit().putBoolean("tab_order_swapped", reorderableTabs[0] == MainTab.Clean).apply()
                                                                                }
                                                                            }
                                                                        }
                                                                    }
                                                                }
                                                            } else Modifier
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Box(
                                                        modifier = if (hideNavLabels) {
                                                            Modifier
                                                                .height(44.dp)
                                                                .width(56.dp)
                                                                .clip(RoundedCornerShape(percent = 50))
                                                                .background(indicatorColor)
                                                        } else {
                                                            Modifier
                                                                .fillMaxHeight()
                                                                .padding(vertical = 6.dp)
                                                                .fillMaxWidth()
                                                                .clip(RoundedCornerShape(percent = 50))
                                                                .background(indicatorColor)
                                                        },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Column(
                                                            horizontalAlignment = Alignment.CenterHorizontally,
                                                            verticalArrangement = Arrangement.Center,
                                                            modifier = Modifier.padding(horizontal = 4.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = tabIcon,
                                                                contentDescription = tabLabel,
                                                                tint = iconTint,
                                                                modifier = Modifier.size(22.dp)
                                                            )
                                                            if (!hideNavLabels) {
                                                                Text(
                                                                    text = tabLabel,
                                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                                        fontWeight = FontWeight.SemiBold,
                                                                        fontSize = 11.sp
                                                                    ),
                                                                    color = textColor,
                                                                    maxLines = 1,
                                                                    modifier = Modifier.padding(top = 2.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        if (isScanning) {
                                            LinearProgressIndicator(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(3.dp)
                                                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                                                    .align(Alignment.TopCenter),
                                                color = when (currentTab) {
                                                    MainTab.Stop -> stopOrange
                                                    MainTab.Clean -> accentBlue
                                                    MainTab.Optimize -> optimizePurple
                                                    MainTab.Data -> accentBlue
                                                    MainTab.Apps -> androidGreen
                                                    MainTab.Statistics -> Color(0xFFFF5252)
                                                    MainTab.Menu -> accentBlue
                                                },
                                                trackColor = Color.Transparent
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
            },
        containerColor = appBackground,
        contentWindowInsets = WindowInsets.systemBars,
        modifier = modifier
    ) { paddingValues ->
        val layoutDirection = LocalLayoutDirection.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(appBackground)
                .padding(
                    top = paddingValues.calculateTopPadding(),
                    bottom = 0.dp,
                    start = paddingValues.calculateLeftPadding(layoutDirection),
                    end = paddingValues.calculateRightPadding(layoutDirection)
                )
        ) {
            if (!isUsageAccessGranted) {
                UsageAccessPermissionScreen(
                    onContinueClick = onRequestUsageAccess
                )
            } else {
                AnimatedContent(
                    targetState = currentSubScreen,
                    transitionSpec = {
                        if (targetState != SubScreen.None) {
                            (fadeIn(animationSpec = tween(220)) + slideInVertically(animationSpec = tween(220)) { it / 10 }) togetherWith
                                    fadeOut(animationSpec = tween(180))
                        } else {
                            fadeIn(animationSpec = tween(200)) togetherWith
                                    (fadeOut(animationSpec = tween(180)) + slideOutVertically(animationSpec = tween(180)) { it / 10 })
                        }
                    },
                    label = "SubScreenTransition"
                ) { subScreen ->
                    when (subScreen) {
                        SubScreen.Analyze -> {
                            AnalyzeScreen(
                                installedApps = appsWithCacheOnly,
                                totalCacheBytes = filteredTotalCacheBytes,
                                currentCleaningPackage = currentCleaningPackage,
                                onBackClick = { currentSubScreen = SubScreen.None },
                                onClearClick = { handleStartClean() }
                            )
                        }
                        SubScreen.StopWhitelist -> {
                            WhitelistScreen(
                                type = WhitelistType.STOP,
                                whitelistedPackages = stopWhitelist,
                                allApps = stoppableUserAppsOnly,
                                onAddPackages = { pkgs -> updateStopWhitelist(stopWhitelist + pkgs) },
                                onRemovePackage = { pkg -> updateStopWhitelist(stopWhitelist - pkg) },
                                onBackClick = { currentSubScreen = SubScreen.None }
                            )
                        }
                        SubScreen.CleanWhitelist -> {
                            WhitelistScreen(
                                type = WhitelistType.CLEAN,
                                whitelistedPackages = cleanWhitelist,
                                allApps = cleanableAppsOnly,
                                onAddPackages = { pkgs -> updateCleanWhitelist(cleanWhitelist + pkgs) },
                                onRemovePackage = { pkg -> updateCleanWhitelist(cleanWhitelist - pkg) },
                                onBackClick = { currentSubScreen = SubScreen.None }
                            )
                        }
                        SubScreen.CleanHistory -> {
                            HistoryScreen(
                                mode = HistoryMode.CLEAN,
                                onBackClick = { currentSubScreen = SubScreen.None }
                            )
                        }
                        SubScreen.StopHistory -> {
                            HistoryScreen(
                                mode = HistoryMode.STOP,
                                onBackClick = { currentSubScreen = SubScreen.None }
                            )
                        }
                        SubScreen.OptimizeHistory -> {
                            HistoryScreen(
                                mode = HistoryMode.OPTIMIZE,
                                onBackClick = { currentSubScreen = SubScreen.None }
                            )
                        }
                        SubScreen.Settings -> {
                            SettingsPage(
                                onNavigateBack = { currentSubScreen = SubScreen.None },
                                onNavigateTo = { route ->
                                    when (route) {
                                        "general" -> currentSubScreen = SubScreen.GeneralSettings
                                        "appearance" -> currentSubScreen = SubScreen.LookAndFeel
                                        "interface_and_interaction" -> currentSubScreen = SubScreen.InterfaceAndInteraction
                                    }
                                }
                            )
                        }
                        SubScreen.GeneralSettings -> {
                            GeneralSettingsPage(
                                onNavigateBack = { currentSubScreen = SubScreen.Settings },
                                onNavigateToCustomSpeed = { currentSubScreen = SubScreen.CustomSpeedSettings }
                            )
                        }
                        SubScreen.CustomSpeedSettings -> {
                            CustomSpeedSettingsPage(
                                onNavigateBack = { currentSubScreen = SubScreen.GeneralSettings }
                            )
                        }
                        SubScreen.LookAndFeel -> {
                            AppearancePreferences(
                                onNavigateBack = { currentSubScreen = SubScreen.Settings },
                                onNavigateTo = { route ->
                                    if (route == "languages") currentSubScreen = SubScreen.Languages
                                    else if (route == "dark_theme") currentSubScreen = SubScreen.DarkTheme
                                }
                            )
                        }
                        SubScreen.DarkTheme -> {
                            DarkThemePreferences(
                                onNavigateBack = { currentSubScreen = SubScreen.LookAndFeel }
                            )
                        }
                        SubScreen.Languages -> {
                            LanguagesPage(
                                onNavigateBack = { currentSubScreen = SubScreen.LookAndFeel }
                            )
                        }
                        SubScreen.InterfaceAndInteraction -> {
                            InterfaceAndInteractionPreferences(
                                onNavigateBack = { currentSubScreen = SubScreen.Settings }
                            )
                        }
                        SubScreen.Sponsor -> {
                            SponsorsPage(
                                onNavigateBack = { currentSubScreen = SubScreen.None }
                            )
                        }
                        SubScreen.Troubleshooting -> {
                            TroubleShootingPage(
                                onNavigateBack = { currentSubScreen = SubScreen.None }
                            )
                        }
                        SubScreen.About -> {
                            AboutPage(
                                onNavigateBack = { currentSubScreen = SubScreen.None },
                                onNavigateToCreditsPage = { currentSubScreen = SubScreen.Credits },
                                onNavigateToUpdatePage = { currentSubScreen = SubScreen.Update }
                            )
                        }
                        SubScreen.Credits -> {
                            CreditsPage(
                                onNavigateBack = { currentSubScreen = SubScreen.About }
                            )
                        }
                        SubScreen.Update -> {
                            UpdatePage(
                                onNavigateBack = { currentSubScreen = SubScreen.About },
                                triggerUpdate = false
                            )
                        }
                        SubScreen.None -> {
                            AnimatedContent(
                                targetState = currentTab,
                                transitionSpec = {
                                    (fadeIn(animationSpec = tween(220)) + scaleIn(initialScale = 0.98f, animationSpec = tween(220))) togetherWith
                                            fadeOut(animationSpec = tween(180))
                                },
                                label = "TabTransition"
                            ) { tab ->
                                when (tab) {
                                    MainTab.Stop -> {
                                        StopScreen(
                                            installedApps = activeRunningUserApps,
                                            ramInfo = ramInfo,
                                            onOpenWhitelist = { currentSubScreen = SubScreen.StopWhitelist },
                                            onOpenHistory = { currentSubScreen = SubScreen.StopHistory },
                                            onOpenDrawer = { scope.launch { drawerState.open() } },
                                            showMenuButton = !hideMenuButton && reorderableTabs.firstOrNull() == MainTab.Stop,
                                            showInfoIcon = hasCompletedStopSession && activeRunningUserApps.isNotEmpty(),
                                            isHistoryEnabled = isHistoryEnabled,
                                            onAnalyzeStopClick = { handleStartStop() }
                                        )
                                    }
                                    MainTab.Clean -> {
                                        CleanScreen(
                                            totalStorageBytes = totalStorageBytes,
                                            usedStorageBytes = usedStorageBytes,
                                            totalCacheBytes = filteredTotalCacheBytes,
                                            onOpenWhitelist = { currentSubScreen = SubScreen.CleanWhitelist },
                                            onOpenHistory = { currentSubScreen = SubScreen.CleanHistory },
                                            onOpenDrawer = { scope.launch { drawerState.open() } },
                                            showMenuButton = !hideMenuButton && reorderableTabs.firstOrNull() == MainTab.Clean,
                                            showInfoIcon = hasCompletedCleanSession && filteredTotalCacheBytes > 0L,
                                            isHistoryEnabled = isHistoryEnabled,
                                            onAnalyzeClick = { handleStartClean() }
                                        )
                                    }
                                    MainTab.Optimize -> {
                                        OptimizeScreen(
                                            optimizeAppsCount = activeRunningUserApps.size,
                                            runningAppsCount = activeRunningUserApps.size,
                                            ramInfo = ramInfo,
                                            totalStorageBytes = totalStorageBytes,
                                            usedStorageBytes = usedStorageBytes,
                                            totalCacheBytes = filteredTotalCacheBytes,
                                            onOpenHistory = { currentSubScreen = SubScreen.OptimizeHistory },
                                            onOpenDrawer = { scope.launch { drawerState.open() } },
                                            showMenuButton = !hideMenuButton && reorderableTabs.firstOrNull() == MainTab.Optimize,
                                            showInfoIcon = hasCompletedOptimizeSession && activeRunningUserApps.isNotEmpty(),
                                            isHistoryEnabled = isHistoryEnabled
                                        )
                                    }
                                    MainTab.Data -> {
                                        DataScreen(
                                            runningApps = activeRunningUserApps,
                                            ramInfo = ramInfo,
                                            totalStorageBytes = totalStorageBytes,
                                            usedStorageBytes = usedStorageBytes,
                                            totalCacheBytes = filteredTotalCacheBytes,
                                            onOpenStopWhitelist = { currentSubScreen = SubScreen.StopWhitelist },
                                            onOpenCleanWhitelist = { currentSubScreen = SubScreen.CleanWhitelist },
                                            onOpenDrawer = { scope.launch { drawerState.open() } },
                                            showMenuButton = false
                                        )
                                    }
                                    MainTab.Apps -> {
                                        AppsScreen(
                                            installedApps = installedApps,
                                            currentCleaningPackage = currentCleaningPackage,
                                            onOpenDrawer = { scope.launch { drawerState.open() } },
                                            showMenuButton = false
                                        )
                                    }
                                    MainTab.Statistics -> {
                                        StatisticsScreen(
                                            onOpenDrawer = { scope.launch { drawerState.open() } },
                                            showMenuButton = false
                                        )
                                    }
                                    else -> {}
                                }
                            }
                        }
                    }
                }
            }

            // Fixed Bottom-Right Action Button for Stop, Clean, and Optimize tabs (remains stationary during tab transitions)
            if (currentSubScreen == SubScreen.None && !isShowingPermissionScreen && (currentTab == MainTab.Stop || currentTab == MainTab.Clean || currentTab == MainTab.Optimize)) {
                val buttonIconColor = when (currentTab) {
                    MainTab.Optimize -> optimizePurple
                    MainTab.Stop -> stopOrange
                    else -> accentBlue
                }
                val buttonBgColor = buttonIconColor.copy(alpha = 0.2f)
                val buttonIcon = when (currentTab) {
                    MainTab.Optimize -> Bolt
                    MainTab.Stop -> Icons.Default.Block
                    else -> Icons.Default.CleaningServices
                }
                val buttonIconDesc = stringResource(
                    id = when (currentTab) {
                        MainTab.Optimize -> R.string.optimize_button_icon_desc
                        MainTab.Stop -> R.string.stop_button_icon_desc
                        else -> R.string.clean_button_icon_desc
                    }
                )
                val onButtonClick = {
                    when (currentTab) {
                        MainTab.Optimize -> handleStartOptimize()
                        MainTab.Stop -> handleStartStop()
                        else -> handleStartClean()
                    }
                }

                FloatingActionButton(
                    onClick = onButtonClick,
                    containerColor = buttonBgColor,
                    contentColor = buttonIconColor,
                    shape = RoundedCornerShape(20.dp),
                    elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(end = 16.dp, bottom = 88.dp)
                ) {
                    Icon(
                        imageVector = buttonIcon,
                        contentDescription = buttonIconDesc,
                        tint = buttonIconColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            // Accessibility Service Permission Screen
            if (showAccessibilityPromptDialog && !isAccessibilityEnabled) {
                AccessibilityPermissionScreen(
                    descriptionResId = when (accessibilityPromptMode) {
                        ServiceMode.STOP_AND_CLEAN -> R.string.accessibility_permission_desc1_optimize
                        ServiceMode.FORCE_STOP -> R.string.accessibility_permission_desc1_stop
                        else -> R.string.accessibility_permission_desc1
                    },
                    onContinueClick = {
                        showAccessibilityPromptDialog = false
                        onRequestAccessibility()
                    },
                    onCancelClick = {
                        showAccessibilityPromptDialog = false
                    }
                )
            }

            // Mode Selection Dialog (Appears when mode is set to "Ask each time")
            if (showModeSelectionDialog != null) {
                val targetMode = showModeSelectionDialog!!
                val isStop = targetMode == ServiceMode.FORCE_STOP
                AlertDialog(
                    onDismissRequest = { showModeSelectionDialog = null },
                    title = {
                        Text(
                            text = stringResource(id = if (isStop) R.string.force_stop_mode_title else R.string.cleaning_mode_title),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Auto Option Row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        val modeToRun = targetMode
                                        showModeSelectionDialog = null
                                        if (modeToRun == ServiceMode.FORCE_STOP) {
                                            handleStartStop(forcedMode = 1)
                                        } else {
                                            handleStartClean(forcedMode = 1)
                                        }
                                    }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = if (isStop) stopOrange else accentBlue,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = stringResource(id = R.string.cleaning_mode_automatic),
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(id = R.string.mode_dialog_auto_desc),
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // Manual Option Row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        val modeToRun = targetMode
                                        showModeSelectionDialog = null
                                        if (modeToRun == ServiceMode.FORCE_STOP) {
                                            handleStartStop(forcedMode = 0)
                                        } else {
                                            handleStartClean(forcedMode = 0)
                                        }
                                    }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.TouchApp,
                                    contentDescription = null,
                                    tint = if (isStop) stopOrange else accentBlue,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = stringResource(id = R.string.cleaning_mode_manual),
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(id = R.string.mode_dialog_manual_desc),
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = {},
                    dismissButton = {
                        DismissButton(
                            text = stringResource(id = R.string.cancel),
                            onClick = { showModeSelectionDialog = null }
                        )
                    }
                )
            }

            // In-App Manual Operation Dialog (when user returns to Apex without PIP)
            if (ManualOperationManager.isRunning && !isInPipMode) {
                val isStop = ManualOperationManager.currentMode == ServiceMode.FORCE_STOP
                val accentColor = if (isStop) stopOrange else accentBlue
                val pm = context.packageManager
                val currentPkg = currentCleaningPackage ?: ""
                val appLabel = currentCleaningAppName.ifEmpty { currentPkg }
                val appIcon = remember(currentPkg) {
                    try {
                        if (currentPkg.isNotEmpty()) pm.getApplicationIcon(currentPkg) else null
                    } catch (e: Exception) {
                        null
                    }
                }

                AlertDialog(
                    onDismissRequest = { /* Modal during manual processing */ },
                    title = {
                        Text(
                            text = if (isStop) stringResource(R.string.stop_process_title) else stringResource(R.string.clean_process_title),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    },
                    text = {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (appIcon != null) {
                                val bitmap = remember(currentPkg) {
                                    try {
                                        appIcon.toBitmap().asImageBitmap()
                                    } catch (e: Exception) {
                                        null
                                    }
                                }
                                if (bitmap != null) {
                                    Image(
                                        bitmap = bitmap,
                                        contentDescription = appLabel,
                                        modifier = Modifier.size(54.dp)
                                    )
                                }
                            }
                            Text(
                                text = appLabel,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(
                                    id = if (isStop) R.string.manual_stop_instruction else R.string.manual_clean_instruction
                                ),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            LinearProgressIndicator(
                                progress = { cleaningProgress },
                                modifier = Modifier.fillMaxWidth().height(6.dp),
                                color = accentColor,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                            Text(
                                text = "\u200E# ${currentCleaningAppIndex.coerceIn(1, currentProcessingPackages.size.coerceAtLeast(1))}/${currentProcessingPackages.size.coerceAtLeast(1)}\u200E",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    confirmButton = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DismissButton(
                                text = stringResource(id = R.string.stop_action_dialog_cancel),
                                onClick = {
                                    ManualOperationManager.stop(context, returnToApp = true)
                                }
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                DismissButton(
                                    text = stringResource(id = R.string.skip_app),
                                    icon = null,
                                    onClick = {
                                        ManualOperationManager.skipCurrentApp(context)
                                    }
                                )
                                ConfirmButton(
                                    text = stringResource(id = R.string.open_settings),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = accentColor,
                                        contentColor = Color.White
                                    ),
                                    onClick = {
                                        onEnterPip()
                                        ManualOperationManager.retryCurrentApp(context)
                                    }
                                )
                            }
                        }
                    }
                )
            }

            // Final Permission Success Screen (Appears when both permissions are granted for the first time)
            if (isUsageAccessGranted && isAccessibilityEnabled && !isPermissionSuccessCompleted) {
                PermissionSuccessScreen(
                    onDoneClick = {
                        prefs.edit().putBoolean("permission_success_completed", true).apply()
                        isPermissionSuccessCompleted = true
                    }
                )
            }

            // Operation Done Screen (Appears after Start Stop or Start Clean finishes)
            if (showOperationDoneScreen) {
                OperationDoneScreen(
                    actionType = completedActionType,
                    completedAppsCount = completedAppsCount,
                    cleanedCacheBytes = completedCleanedBytes,
                    onDoneClick = {
                        showOperationDoneScreen = false
                        stoppedPackages = emptySet()
                        cleanedPackages = emptySet()
                        currentCleaningAppIndex = 0
                        currentCleaningAppName = ""
                        cleaningProgress = 0f
                        AppStorageHelper.invalidateCache()
                    }
                )
            }
            }
        }
    }
}
