package com.barrier.app.ui

import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.Color
import com.barrier.app.data.AppRule
import com.barrier.app.data.CustomTarget
import com.barrier.app.data.InstalledApp
import com.barrier.app.data.Presets
import com.barrier.app.i18n.AppStrings
import com.barrier.app.i18n.Strings

/** A UI-friendly app entry (preset, custom app, or any installed app). */
data class TargetApp(
    val pkg: String,
    val name: String,
    val color: Color,
    val letter: String,
    val icon: Drawable?,
    val installed: Boolean,
    val custom: Boolean = false
)

private val fallbackColors = listOf(
    Color(0xFF5B8CFF),
    Color(0xFF8B5CF6),
    Color(0xFF34D399),
    Color(0xFFF59E0B),
    Color(0xFFEC4899),
    Color(0xFF06B6D4)
)

fun colorForPackage(pkg: String): Color =
    fallbackColors[(pkg.hashCode() and 0x7fffffff) % fallbackColors.size]

/**
 * Presets first, then every app the user added forever, then any package that
 * still has a rule from an older version. The result is the single list shown
 * on the home screen and offered to schedules.
 */
fun buildTargets(
    installed: List<InstalledApp>,
    custom: List<CustomTarget> = emptyList(),
    rules: List<AppRule> = emptyList(),
    strings: AppStrings = Strings.current
): List<TargetApp> {
    val byPkg = installed.associateBy { it.pkg }
    val seen = HashSet<String>()

    val presetTargets = Presets.ALL.map { preset ->
        val resolved = Presets.resolvePackage(preset, byPkg.keys)
        val pkg = resolved ?: preset.pkg
        seen += pkg
        val app = resolved?.let { byPkg[it] }
        TargetApp(
            pkg = pkg,
            name = if (preset.pkg == Presets.VK) strings.vkName else preset.name,
            color = Color(preset.color),
            letter = preset.letter,
            icon = app?.icon,
            installed = app != null
        )
    }

    val customTargets = custom.mapNotNull { target ->
        if (!seen.add(target.pkg)) return@mapNotNull null
        val app = byPkg[target.pkg]
        TargetApp(
            pkg = target.pkg,
            name = target.name,
            color = colorForPackage(target.pkg),
            letter = target.name.take(1).uppercase(),
            icon = app?.icon,
            installed = app != null,
            custom = true
        )
    }

    val orphanRules = rules.mapNotNull { rule ->
        if (!seen.add(rule.pkg)) return@mapNotNull null
        val app = byPkg[rule.pkg]
        val name = app?.label ?: rule.pkg.substringAfterLast('.')
        TargetApp(
            pkg = rule.pkg,
            name = name,
            color = colorForPackage(rule.pkg),
            letter = name.take(1).uppercase(),
            icon = app?.icon,
            installed = app != null
        )
    }

    return presetTargets + customTargets + orphanRules
}

fun targetFor(
    pkg: String,
    apps: List<InstalledApp>,
    targets: List<TargetApp>,
    strings: AppStrings = Strings.current
): TargetApp {
    targets.firstOrNull { it.pkg == pkg }?.let { return it }
    val app = apps.firstOrNull { it.pkg == pkg }
    val name = when {
        pkg == Presets.VK -> strings.vkName
        app != null -> app.label
        else -> pkg.substringAfterLast('.')
    }
    return TargetApp(
        pkg = pkg,
        name = name,
        color = colorForPackage(pkg),
        letter = name.take(1).uppercase(),
        icon = app?.icon,
        installed = app != null
    )
}

fun appDisplayName(
    pkg: String,
    apps: List<InstalledApp>,
    targets: List<TargetApp>,
    strings: AppStrings = Strings.current
): String = targetFor(pkg, apps, targets, strings).name
