package com.barrier.app.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.barrier.app.blocking.BlockAccessibilityService
import com.barrier.app.blocking.ProtectionRuntime
import com.barrier.app.data.AppsRepository
import com.barrier.app.data.BlockStore
import com.barrier.app.data.InstalledApp
import com.barrier.app.data.Schedule
import com.barrier.app.i18n.AppStrings
import com.barrier.app.notify.BarrierNotifications
import com.barrier.app.ui.theme.Accent
import com.barrier.app.ui.theme.AccentInk
import com.barrier.app.ui.theme.Ink
import com.barrier.app.ui.theme.TextTertiary
import com.barrier.app.util.isAccessibilityEnabled
import com.barrier.app.util.isIgnoringBatteryOptimizations
import com.barrier.app.util.openAccessibilitySettings
import com.barrier.app.util.openAppDetails
import com.barrier.app.util.requestIgnoreBatteryOptimizations
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun BarrierRoot() {
    val context = LocalContext.current
    val s = appStrings()

    val rules by BlockStore.rules.collectAsState()
    val customTargets by BlockStore.customTargets.collectAsState()
    val schedules by BlockStore.schedules.collectAsState()
    val shortsEnabled by BlockStore.shortsEnabled.collectAsState()
    val aggressiveShorts by BlockStore.aggressiveShorts.collectAsState()
    val blockingEnabled by BlockStore.blockingEnabled.collectAsState()
    val language by BlockStore.language.collectAsState()
    val protectionStartedAt by BlockStore.protectionStartedAt.collectAsState()

    var tab by rememberSaveable { mutableStateOf(0) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }

    var accessibilityOn by remember { mutableStateOf(isAccessibilityEnabled(context)) }
    var serviceAlive by remember { mutableStateOf(BlockStore.isServiceAlive()) }
    var batteryUnrestricted by remember {
        mutableStateOf(isIgnoringBatteryOptimizations(context))
    }

    // The single source of truth for the round master button: protection is
    // "on" when blocking is enabled and there is at least one active rule or
    // one enabled schedule.
    val protectionOn = blockingEnabled && (
        rules.any { it.isActive(now) } || schedules.any { it.enabled }
    )

    LaunchedEffect(Unit) {
        var tick = 0
        while (true) {
            delay(1_000)
            val current = System.currentTimeMillis()
            BlockStore.purgeExpired(current)
            now = current
            // Re-check the service every few seconds so the screen tells the
            // truth even if Android disables it while the app is open.
            if (++tick % 5 == 0) {
                accessibilityOn = isAccessibilityEnabled(context)
                serviceAlive = BlockStore.isServiceAlive()
                batteryUnrestricted = isIgnoringBatteryOptimizations(context)
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val accessOn = isAccessibilityEnabled(context)
                val unrestricted = isIgnoringBatteryOptimizations(context)
                accessibilityOn = accessOn
                serviceAlive = BlockStore.isServiceAlive()
                batteryUnrestricted = unrestricted
                ProtectionRuntime.sync(context)
                // One-time battery exemption: asked on the first return from
                // the accessibility settings and never again.
                if (accessOn && !unrestricted && !BlockStore.batteryPromptDone()) {
                    BlockStore.markBatteryPromptDone()
                    requestIgnoreBatteryOptimizations(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val installed by produceState(initialValue = emptyList<InstalledApp>()) {
        value = withContext(Dispatchers.IO) { AppsRepository.load(context) }
    }
    val targets = remember(installed, customTargets, rules, s) {
        buildTargets(installed, customTargets, rules, s)
    }

    var sheetTarget by remember { mutableStateOf<TargetApp?>(null) }
    var pickerOpen by remember { mutableStateOf(false) }
    var editorOpen by remember { mutableStateOf(false) }
    var editorInitial by remember { mutableStateOf<Schedule?>(null) }
    var accessHelp by rememberSaveable { mutableStateOf(false) }

    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    // One press blocks everything, the next press unblocks everything.
    fun toggleProtection() {
        if (protectionOn) {
            BlockStore.disableAllBlocking()
            BlockAccessibilityService.hideNow()
        } else {
            val installedTargets = targets.filter { it.installed }.map { it.pkg }
            if (installedTargets.isEmpty()) {
                // Nothing on this phone can be blocked yet — let the user add an app.
                pickerOpen = true
                return
            }
            BlockStore.enableAll(installedTargets)
        }
        ProtectionRuntime.sync(context)
        now = System.currentTimeMillis()
    }

    Scaffold(
        containerColor = Ink,
        bottomBar = { BarrierBottomBar(s, tab) { tab = it } }
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(inner)) {
            when (tab) {
                0 -> HomeScreen(
                    now = now,
                    targets = targets,
                    rules = rules,
                    schedules = schedules,
                    shortsEnabled = shortsEnabled,
                    accessibilityOn = accessibilityOn,
                    serviceAlive = serviceAlive,
                    protectionOn = protectionOn,
                    protectionStartedAt = protectionStartedAt,
                    batteryUnrestricted = batteryUnrestricted,
                    onOpenAccessibility = { openAccessibilitySettings(context) },
                    onHelp = { accessHelp = true },
                    onRequestBattery = { requestIgnoreBatteryOptimizations(context) },
                    onToggleProtection = { toggleProtection() },
                    onTargetClick = { target ->
                        if (target.installed) {
                            sheetTarget = target
                        } else {
                            toast(s.notInstalledToast(target.name))
                        }
                    },
                    onToggleShorts = { BlockStore.setShortsEnabled(it) },
                    onPickOther = { pickerOpen = true }
                )

                1 -> ScheduleScreen(
                    now = now,
                    schedules = schedules,
                    apps = installed,
                    targets = targets,
                    onAdd = {
                        editorInitial = null
                        editorOpen = true
                    },
                    onEdit = {
                        editorInitial = it
                        editorOpen = true
                    },
                    onToggle = { schedule, enabled ->
                        BlockStore.setScheduleEnabled(schedule.id, enabled)
                        ProtectionRuntime.sync(context)
                        now = System.currentTimeMillis()
                    },
                    onDelete = {
                        BlockStore.deleteSchedule(it.id)
                        ProtectionRuntime.sync(context)
                        now = System.currentTimeMillis()
                        toast(s.scheduleDeletedToast)
                    }
                )

                else -> SettingsScreen(
                    accessibilityOn = accessibilityOn,
                    serviceAlive = serviceAlive,
                    batteryUnrestricted = batteryUnrestricted,
                    shortsEnabled = shortsEnabled,
                    aggressiveShorts = aggressiveShorts,
                    language = language,
                    onLanguageChange = { lang ->
                        BlockStore.setLanguage(lang)
                        BarrierNotifications.ensureChannels(context)
                        ProtectionRuntime.sync(context)
                    },
                    onOpenAccessibility = { openAccessibilitySettings(context) },
                    onRequestBattery = { requestIgnoreBatteryOptimizations(context) },
                    onToggleShorts = { BlockStore.setShortsEnabled(it) },
                    onToggleAggressive = { BlockStore.setAggressiveShorts(it) }
                )
            }
        }
    }

    val currentSheet = sheetTarget
    if (currentSheet != null) {
        val rule = rules.firstOrNull { it.pkg == currentSheet.pkg && it.isActive(now) }
        AppActionSheet(
            app = currentSheet,
            activeRule = rule,
            now = now,
            onDismiss = { sheetTarget = null },
            onBlockFor = { millis ->
                BlockStore.setBlockingEnabled(true)
                BlockStore.setRule(currentSheet.pkg, System.currentTimeMillis() + millis)
                ProtectionRuntime.sync(context)
                now = System.currentTimeMillis()
                sheetTarget = null
            },
            onBlockForever = {
                BlockStore.setBlockingEnabled(true)
                BlockStore.setRule(currentSheet.pkg, null)
                ProtectionRuntime.sync(context)
                now = System.currentTimeMillis()
                sheetTarget = null
            },
            onUnblock = {
                BlockStore.removeRule(currentSheet.pkg)
                ProtectionRuntime.sync(context)
                now = System.currentTimeMillis()
                sheetTarget = null
            }
        )
    }

    if (pickerOpen) {
        AppPickerDialog(
            apps = installed,
            onDismiss = { pickerOpen = false },
            onPick = { app ->
                pickerOpen = false
                // The app stays in the quick-access list forever from now on.
                BlockStore.addCustomTarget(app.pkg, app.label)
                sheetTarget = TargetApp(
                    pkg = app.pkg,
                    name = app.label,
                    color = colorForPackage(app.pkg),
                    letter = app.label.take(1).uppercase(),
                    icon = app.icon,
                    installed = true,
                    custom = true
                )
            }
        )
    }

    if (editorOpen) {
        ScheduleEditorDialog(
            initial = editorInitial,
            targets = targets,
            onDismiss = { editorOpen = false },
            onSave = { schedule ->
                BlockStore.addOrUpdateSchedule(schedule)
                ProtectionRuntime.sync(context)
                now = System.currentTimeMillis()
                editorOpen = false
                toast(s.scheduleSavedToast)
            }
        )
    }

    if (accessHelp) {
        AccessibilityHelpDialog(
            onDismiss = { accessHelp = false },
            onOpenAppInfo = { openAppDetails(context) },
            onOpenAccessibility = {
                accessHelp = false
                openAccessibilitySettings(context)
            }
        )
    }
}

@Composable
private fun BarrierBottomBar(s: AppStrings, selected: Int, onSelect: (Int) -> Unit) {
    val items = listOf(
        Triple(s.tabHome, Icons.Rounded.Shield, 0),
        Triple(s.tabSchedule, Icons.Rounded.Schedule, 1),
        Triple(s.tabSettings, Icons.Rounded.Settings, 2)
    )

    NavigationBar(
        containerColor = Color(0xFF0E131A),
        tonalElevation = 0.dp
    ) {
        items.forEach { (label, icon, index) ->
            NavigationBarItem(
                selected = selected == index,
                onClick = { onSelect(index) },
                icon = { Icon(icon, contentDescription = label) },
                label = { Text(label) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = AccentInk,
                    selectedTextColor = Accent,
                    indicatorColor = Accent,
                    unselectedIconColor = TextTertiary,
                    unselectedTextColor = TextTertiary
                )
            )
        }
    }
}
