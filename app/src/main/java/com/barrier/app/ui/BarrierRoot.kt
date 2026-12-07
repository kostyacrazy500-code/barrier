package com.barrier.app.ui

import android.os.Build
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
import com.barrier.app.data.AppsRepository
import com.barrier.app.data.BlockStore
import com.barrier.app.data.InstalledApp
import com.barrier.app.data.Schedule
import com.barrier.app.ui.theme.Accent
import com.barrier.app.ui.theme.AccentInk
import com.barrier.app.ui.theme.Ink
import com.barrier.app.ui.theme.TextTertiary
import com.barrier.app.util.formatClock
import com.barrier.app.util.formatDurationShort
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

    val rules by BlockStore.rules.collectAsState()
    val schedules by BlockStore.schedules.collectAsState()
    val shortsEnabled by BlockStore.shortsEnabled.collectAsState()
    val aggressiveShorts by BlockStore.aggressiveShorts.collectAsState()

    var tab by rememberSaveable { mutableStateOf(0) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(500)
            now = System.currentTimeMillis()
        }
    }

    var accessibilityOn by remember { mutableStateOf(isAccessibilityEnabled(context)) }
    var batteryUnrestricted by remember {
        mutableStateOf(isIgnoringBatteryOptimizations(context))
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                accessibilityOn = isAccessibilityEnabled(context)
                batteryUnrestricted = isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val installed by produceState(initialValue = emptyList<InstalledApp>()) {
        value = withContext(Dispatchers.IO) { AppsRepository.load(context) }
    }
    val targets = remember(installed) { buildTargets(installed) }

    var sheetTarget by remember { mutableStateOf<TargetApp?>(null) }
    var pickerOpen by remember { mutableStateOf(false) }
    var editorOpen by remember { mutableStateOf(false) }
    var editorInitial by remember { mutableStateOf<Schedule?>(null) }
    var accessHelp by rememberSaveable { mutableStateOf(false) }

    fun requestAccessibility() {
        if (!accessibilityOn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            accessHelp = true
        } else {
            openAccessibilitySettings(context)
        }
    }

    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    Scaffold(
        containerColor = Ink,
        bottomBar = { BarrierBottomBar(tab) { tab = it } }
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(inner)) {
            when (tab) {
                0 -> HomeScreen(
                    now = now,
                    apps = installed,
                    targets = targets,
                    rules = rules,
                    schedules = schedules,
                    shortsEnabled = shortsEnabled,
                    accessibilityOn = accessibilityOn,
                    onOpenAccessibility = { requestAccessibility() },
                    onTargetClick = { target ->
                        if (target.installed) {
                            sheetTarget = target
                        } else {
                            toast("«${target.name}» не установлен на этом телефоне")
                        }
                    },
                    onUnblock = { pkg ->
                        BlockStore.removeRule(pkg)
                        toast("Блокировка снята")
                    },
                    onPauseSchedule = { schedule ->
                        val until = schedule.windowEnd(now)
                        BlockStore.pauseSchedule(schedule.id, until)
                        toast("Расписание приостановлено до ${formatClock(until)}")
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
                    },
                    onDelete = {
                        BlockStore.deleteSchedule(it.id)
                        toast("Расписание удалено")
                    }
                )

                else -> SettingsScreen(
                    accessibilityOn = accessibilityOn,
                    batteryUnrestricted = batteryUnrestricted,
                    shortsEnabled = shortsEnabled,
                    aggressiveShorts = aggressiveShorts,
                    onOpenAccessibility = { requestAccessibility() },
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
                BlockStore.setRule(currentSheet.pkg, System.currentTimeMillis() + millis)
                toast("Доступ к «${currentSheet.name}» закрыт на ${formatDurationShort(millis)}")
                sheetTarget = null
            },
            onBlockForever = {
                BlockStore.setRule(currentSheet.pkg, null)
                toast("Доступ к «${currentSheet.name}» закрыт")
                sheetTarget = null
            },
            onUnblock = {
                BlockStore.removeRule(currentSheet.pkg)
                toast("Блокировка снята")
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
                sheetTarget = TargetApp(
                    pkg = app.pkg,
                    name = app.label,
                    color = colorForPackage(app.pkg),
                    letter = app.label.take(1).uppercase(),
                    icon = app.icon,
                    installed = true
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
                editorOpen = false
                toast("Расписание сохранено")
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
private fun BarrierBottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val items = listOf(
        Triple("Главная", Icons.Rounded.Shield, 0),
        Triple("Расписание", Icons.Rounded.Schedule, 1),
        Triple("Настройки", Icons.Rounded.Settings, 2)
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
