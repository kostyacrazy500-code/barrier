package com.barrier.app.ui

import android.graphics.drawable.Drawable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.barrier.app.data.AppRule
import com.barrier.app.data.BlockStore
import com.barrier.app.data.InstalledApp
import com.barrier.app.data.Presets
import com.barrier.app.data.Schedule
import com.barrier.app.ui.theme.Accent
import com.barrier.app.ui.theme.AccentInk
import com.barrier.app.ui.theme.Danger
import com.barrier.app.ui.theme.Stroke
import com.barrier.app.ui.theme.Surface1
import com.barrier.app.ui.theme.Surface2
import com.barrier.app.ui.theme.TextPrimary
import com.barrier.app.ui.theme.TextSecondary
import com.barrier.app.ui.theme.TextTertiary
import com.barrier.app.ui.theme.Warning
import com.barrier.app.util.formatClock
import com.barrier.app.util.formatRemaining

@Composable
fun HomeScreen(
    now: Long,
    apps: List<InstalledApp>,
    targets: List<TargetApp>,
    rules: List<AppRule>,
    schedules: List<Schedule>,
    shortsEnabled: Boolean,
    accessibilityOn: Boolean,
    serviceAlive: Boolean,
    blockingEnabled: Boolean,
    onOpenAccessibility: () -> Unit,
    onTargetClick: (TargetApp) -> Unit,
    onToggleShorts: (Boolean) -> Unit,
    onPickOther: () -> Unit,
    onSetBlockingEnabled: (Boolean) -> Unit,
    onDisableAll: () -> Unit,
    onBlockAll: () -> Unit
) {
    // First launch or permission revoked: show instructions instead of the
    // normal screen, so there are never two "enable blocking" buttons.
    if (!accessibilityOn) {
        OnboardingScreen(onOpenAccessibility)
        return
    }

    val manual = if (blockingEnabled) rules.filter { it.isActive(now) } else emptyList()
    val activeSchedules = schedules.filter {
        blockingEnabled && it.isActiveAt(now) && !BlockStore.isSchedulePaused(it.id, now)
    }
    val activeCount = (
        manual.map { it.pkg } +
            activeSchedules.flatMap { it.packages }
        ).toSet().size
    val blockedPkgs = manual.map { it.pkg }.toSet() +
        activeSchedules.flatMap { it.packages }

    val installedTargets = targets.filter { it.installed }
    val allBlocked = blockingEnabled && installedTargets.isNotEmpty() &&
        installedTargets.all { it.pkg in blockedPkgs }

    val youtubeIcon = apps.firstOrNull { it.pkg == Presets.YOUTUBE }?.icon

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            ScreenHeader("Барьер", "Тишина там, где она вам нужна")
        }

        item {
            HeroCard(
                blockingEnabled = blockingEnabled,
                serviceAlive = serviceAlive,
                activeCount = activeCount,
                shortsEnabled = shortsEnabled,
                onToggleBlocking = { onSetBlockingEnabled(!blockingEnabled) },
                onDisableAll = onDisableAll
            )
        }

        if (!serviceAlive) {
            item { ServiceStuckCard(onOpenAccessibility) }
        }

        item {
            SectionTitle(
                text = "Приложения",
                trailing = {
                    if (activeCount > 0) StatusPill("$activeCount закрыто")
                }
            )
        }
        item {
            Text(
                text = "Нажмите на приложение, чтобы выбрать время. Кнопка ниже блокирует весь список.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                modifier = Modifier.padding(bottom = 2.dp)
            )
        }
        item {
            PrimaryButton(
                text = if (allBlocked) "Все приложения заблокированы" else "Заблокировать все приложения",
                onClick = onBlockAll,
                enabled = !allBlocked,
                icon = Icons.Rounded.Lock
            )
        }

        items(targets, key = { it.pkg }) { target ->
            val rule = manual.firstOrNull { it.pkg == target.pkg }
            val schedule = activeSchedules.firstOrNull { target.pkg in it.packages }
            TargetRow(
                target = target,
                rule = rule,
                schedule = schedule,
                now = now,
                onClick = { onTargetClick(target) }
            )
        }

        item {
            OutlinedActionButton(
                text = "Другое приложение",
                onClick = onPickOther,
                icon = Icons.Rounded.Add
            )
        }

        item {
            ShortsCard(
                icon = youtubeIcon,
                checked = shortsEnabled,
                onCheckedChange = onToggleShorts
            )
        }

        item { FooterNote() }
    }
}

@Composable
private fun OnboardingScreen(onOpen: () -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            ScreenHeader("Барьер", "Один шаг до тишины")
        }

        item {
            BarrierCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    IconCircle(Icons.Rounded.Shield, Accent, size = 64.dp)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "Включите службу «Барьер»",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Android должен разрешить приложению видеть, какое окно открыто. Без этой службы блокировка не работает.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(Modifier.height(18.dp))
                StepRow("1", "Откройте настройки специальных возможностей")
                StepRow("2", "Найдите «Барьер» в списке")
                StepRow("3", "Включите переключатель")

                Spacer(Modifier.height(10.dp))
                Text(
                    "Если Android не даёт включить службу, откройте «О приложении» → ⋮ → «Разрешить ограниченные настройки».",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextTertiary
                )
                Spacer(Modifier.height(16.dp))
                PrimaryButton("Включить службу", onOpen)
            }
        }

        item { FooterNote() }
    }
}

@Composable
private fun HeroCard(
    blockingEnabled: Boolean,
    serviceAlive: Boolean,
    activeCount: Int,
    shortsEnabled: Boolean,
    onToggleBlocking: () -> Unit,
    onDisableAll: () -> Unit
) {
    val healthy = blockingEnabled && serviceAlive
    val shape = RoundedCornerShape(30.dp)
    val background = if (healthy) {
        Brush.linearGradient(listOf(Color(0xFF1B2718), Color(0xFF131B23)))
    } else {
        Brush.linearGradient(listOf(Color(0xFF23262B), Color(0xFF141A22)))
    }
    val borderColor = if (healthy) Color(0xFF2E4027) else Color(0xFF3A4048)

    val title = when {
        !blockingEnabled -> "Блокировка выключена"
        !serviceAlive -> "Служба не отвечает"
        else -> "Блокировка включена"
    }
    val subtitle = when {
        !blockingEnabled -> "Нажмите на круг, чтобы включить"
        !serviceAlive -> "Служба включена, но не запущена"
        else -> "Работает в фоне, в том числе после перезагрузки"
    }

    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(background)
            .border(1.dp, borderColor, shape)
            .padding(20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "ЗАЩИТА",
                style = MaterialTheme.typography.labelMedium,
                color = if (healthy) Accent else TextTertiary
            )
            Spacer(Modifier.height(8.dp))

            MasterToggle(checked = blockingEnabled, onClick = onToggleBlocking)

            Spacer(Modifier.height(10.dp))
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(3.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = if (!blockingEnabled || !serviceAlive) Warning else TextSecondary,
                textAlign = TextAlign.Center
            )

            if (blockingEnabled) {
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatChip("Заблокировано: $activeCount", accent = activeCount > 0)
                    StatChip(
                        text = if (shortsEnabled) "Shorts: вкл" else "Shorts: выкл",
                        accent = shortsEnabled
                    )
                }

                Spacer(Modifier.height(18.dp))
                DangerActionButton(
                    text = "Выключить всю блокировку",
                    onClick = onDisableAll,
                    icon = Icons.Rounded.PowerSettingsNew
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Снимает все правила одной кнопкой",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextTertiary
                )
            }
        }
    }
}

/** The round reference-style control: tap to turn protection on or off. */
@Composable
private fun MasterToggle(checked: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(196.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val radius = size.minDimension / 2f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Accent.copy(alpha = if (checked) 0.34f else 0.10f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = radius
                        ),
                        radius = radius,
                        center = center
                    )
                }
        )

        Box(
            modifier = Modifier
                .size(142.dp)
                .shadow(
                    elevation = if (checked) 22.dp else 0.dp,
                    shape = CircleShape,
                    ambientColor = Accent,
                    spotColor = Accent
                )
                .clip(CircleShape)
                .background(
                    if (checked) {
                        Brush.linearGradient(listOf(Accent, Color(0xFF8FD84A)))
                    } else {
                        Brush.linearGradient(listOf(Surface2, Surface1))
                    }
                )
                .border(
                    width = 1.dp,
                    color = if (checked) Accent else Stroke,
                    shape = CircleShape
                )
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.PowerSettingsNew,
                contentDescription = if (checked) "Выключить блокировку" else "Включить блокировку",
                tint = if (checked) AccentInk else TextTertiary,
                modifier = Modifier.size(54.dp)
            )
        }
    }
}

@Composable
private fun ServiceStuckCard(onOpen: () -> Unit) {
    BarrierCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconCircle(Icons.Rounded.Warning, Warning, size = 42.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Служба не запущена", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Android отключил её после перезагрузки или оптимизации батареи. Выключите «Барьер» и включите снова.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        PrimaryButton("Открыть настройки", onOpen)
    }
}

@Composable
private fun StatChip(text: String, accent: Boolean) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (accent) Accent.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.06f)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium,
            color = if (accent) Accent else TextSecondary
        )
    }
}

@Composable
private fun StepRow(number: String, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(Accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Text(number, color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
    }
}

@Composable
private fun TargetRow(
    target: TargetApp,
    rule: AppRule?,
    schedule: Schedule?,
    now: Long,
    onClick: () -> Unit
) {
    val blocked = rule != null || schedule != null

    BarrierCard(
        modifier = if (target.installed) Modifier else Modifier.alpha(0.55f),
        onClick = onClick,
        borderColor = if (blocked) Accent.copy(alpha = 0.45f) else Stroke
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppAvatar(target.icon, target.letter, target.color, 46.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        target.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (target.custom) {
                        Spacer(Modifier.width(8.dp))
                        StatusPill("в списке", TextTertiary)
                    }
                }
                Spacer(Modifier.height(2.dp))
                val subtitle = when {
                    rule != null -> rule.until?.let {
                        "Осталось ${formatRemaining(it - now)}"
                    } ?: "Пока я не отключу"
                    schedule != null -> "Расписание «${schedule.name}»"
                    !target.installed -> "Приложение не установлено"
                    target.custom -> "Добавлено вами · нажмите, чтобы настроить"
                    else -> "Нажмите, чтобы заблокировать"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (blocked) Accent else TextSecondary
                )
            }
            Spacer(Modifier.width(8.dp))
            when {
                rule != null -> StatusPill(
                    text = rule.until?.let { "До ${formatClock(it)}" } ?: "Заблокировано"
                )
                schedule != null -> StatusPill("Расписание")
                !target.installed -> StatusPill("нет", TextTertiary)
                else -> Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = TextTertiary
                )
            }
        }
    }
}

@Composable
private fun ShortsCard(
    icon: Drawable?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    BarrierCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppAvatar(icon, "▶", Color(0xFFFF0033), 46.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Shorts в YouTube", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Длинные видео работают как обычно",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
            Spacer(Modifier.width(8.dp))
            GlowSwitch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun FooterNote() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            Icons.Rounded.Info,
            contentDescription = null,
            tint = TextTertiary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            "Барьер работает в фоне через службу специальных возможностей. Данные остаются на телефоне.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextTertiary
        )
    }
}
