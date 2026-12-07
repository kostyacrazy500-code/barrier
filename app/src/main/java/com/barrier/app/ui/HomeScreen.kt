package com.barrier.app.ui

import android.graphics.drawable.Drawable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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
import com.barrier.app.ui.theme.Ink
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
    onOpenAccessibility: () -> Unit,
    onTargetClick: (TargetApp) -> Unit,
    onUnblock: (String) -> Unit,
    onPauseSchedule: (Schedule) -> Unit,
    onToggleShorts: (Boolean) -> Unit,
    onPickOther: () -> Unit
) {
    val manual = rules.filter { it.isActive(now) }
    val activeSchedules = schedules.filter {
        it.isActiveAt(now) && !BlockStore.isSchedulePaused(it.id, now)
    }
    val activeCount = (
        manual.map { it.pkg } +
            activeSchedules.flatMap { it.packages }
        ).toSet().size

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
                accessibilityOn = accessibilityOn,
                activeCount = activeCount,
                shortsEnabled = shortsEnabled,
                onEnable = onOpenAccessibility
            )
        }

        if (!accessibilityOn) {
            item { PermissionSteps(onOpenAccessibility) }
        }

        item { SectionTitle("Активные блокировки") }

        if (manual.isEmpty() && activeSchedules.isEmpty()) {
            item { EmptyBlocks() }
        }

        items(manual, key = { "m_${it.pkg}" }) { rule ->
            RuleCard(
                target = targetFor(rule.pkg, apps, targets),
                rule = rule,
                now = now,
                onUnblock = { onUnblock(rule.pkg) }
            )
        }

        items(activeSchedules, key = { "s_${it.id}" }) { schedule ->
            ActiveScheduleCard(
                schedule = schedule,
                now = now,
                apps = apps,
                targets = targets,
                onPause = { onPauseSchedule(schedule) }
            )
        }

        item { SectionTitle("Быстрый доступ") }
        item {
            Text(
                text = "Нажмите на приложение и выберите: на время или пока вы не отключите.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                modifier = Modifier.padding(bottom = 2.dp)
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
            ShortsCard(
                icon = youtubeIcon,
                checked = shortsEnabled,
                onCheckedChange = onToggleShorts
            )
        }

        item {
            OutlinedActionButton(
                text = "Другое приложение",
                onClick = onPickOther,
                icon = Icons.Rounded.Add
            )
        }

        item { FooterNote() }
    }
}

@Composable
private fun HeroCard(
    accessibilityOn: Boolean,
    activeCount: Int,
    shortsEnabled: Boolean,
    onEnable: () -> Unit
) {
    val shape = RoundedCornerShape(28.dp)
    val background = if (accessibilityOn) {
        Brush.linearGradient(listOf(Color(0xFF1B2718), Color(0xFF131B23)))
    } else {
        Brush.linearGradient(listOf(Color(0xFF2A2318), Color(0xFF1A1B20)))
    }
    val borderColor = if (accessibilityOn) Color(0xFF2E4027) else Color(0xFF443726)

    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(background)
            .border(1.dp, borderColor, shape)
            .padding(20.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconCircle(
                    icon = Icons.Rounded.Shield,
                    tint = if (accessibilityOn) Accent else Warning,
                    size = 52.dp
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (accessibilityOn) "Защита включена" else "Защита выключена",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = if (accessibilityOn) "Барьер работает в фоне"
                        else "Включите доступ к службе",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatChip("Активно: $activeCount", accent = activeCount > 0)
                StatChip(
                    text = if (shortsEnabled) "Shorts: вкл" else "Shorts: выкл",
                    accent = shortsEnabled
                )
            }

            if (!accessibilityOn) {
                Spacer(Modifier.height(16.dp))
                PrimaryButton("Включить защиту", onEnable)
            }
        }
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
private fun PermissionSteps(onOpen: () -> Unit) {
    BarrierCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconCircle(Icons.Rounded.Info, Warning, size = 42.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Как включить блокировку", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Android требует разрешение специальных возможностей",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        StepRow("1", "Откройте настройки специальных возможностей")
        StepRow("2", "Найдите «Барьер» в списке")
        StepRow("3", "Включите переключатель")
        Spacer(Modifier.height(10.dp))
        Text(
            "Если Android не даёт включить службу, откройте «О приложении» → ⋮ → «Разрешить ограниченные настройки».",
            style = MaterialTheme.typography.bodyMedium,
            color = TextTertiary
        )
        Spacer(Modifier.height(14.dp))
        PrimaryButton("Открыть настройки", onOpen)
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
private fun EmptyBlocks() {
    BarrierCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconCircle(Icons.Rounded.CheckCircle, TextTertiary, size = 42.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Сейчас всё открыто", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Выберите приложение ниже и укажите время блокировки.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun RuleCard(
    target: TargetApp,
    rule: AppRule,
    now: Long,
    onUnblock: () -> Unit
) {
    BarrierCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppAvatar(target.icon, target.letter, target.color, 46.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(target.name, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(2.dp))
                val until = rule.until
                val subtitle = if (until == null) {
                    "Пока я не отключаю"
                } else {
                    "До ${formatClock(until)} · ${formatRemaining(until - now)}"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (until == null) TextSecondary else Accent
                )
            }
            TextButton(
                onClick = onUnblock,
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Text("Снять", color = Danger, style = MaterialTheme.typography.labelLarge)
            }
        }

        val until = rule.until
        if (until != null) {
            Spacer(Modifier.height(12.dp))
            val total = (until - rule.createdAt).coerceAtLeast(1L)
            val fraction = ((until - now).toFloat() / total).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = fraction,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(50)),
                color = Accent,
                trackColor = Surface2
            )
        }
    }
}

@Composable
private fun ActiveScheduleCard(
    schedule: Schedule,
    now: Long,
    apps: List<InstalledApp>,
    targets: List<TargetApp>,
    onPause: () -> Unit
) {
    val end = schedule.windowEnd(now)
    BarrierCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconCircle(Icons.Rounded.CalendarMonth, Accent, size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Расписание «${schedule.name}»",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "До ${formatClock(end)} · ${formatRemaining(end - now)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Accent
                )
            }
            TextButton(onClick = onPause) {
                Text("Пауза", color = TextSecondary, style = MaterialTheme.typography.labelLarge)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            schedule.packages.joinToString(", ") { appDisplayName(it, apps, targets) },
            style = MaterialTheme.typography.bodyMedium,
            color = TextTertiary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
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
        onClick = onClick
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppAvatar(target.icon, target.letter, target.color, 46.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(target.name, style = MaterialTheme.typography.titleMedium)
                    if (!target.installed) {
                        Spacer(Modifier.width(8.dp))
                        StatusPill("нет", TextTertiary)
                    }
                }
                Spacer(Modifier.height(2.dp))
                val subtitle = when {
                    rule != null -> rule.until?.let {
                        "До ${formatClock(it)} · ${formatRemaining(it - now)}"
                    } ?: "Пока я не отключаю"
                    schedule != null -> "Расписание «${schedule.name}»"
                    !target.installed -> "Приложение не установлено"
                    else -> "Нажмите, чтобы заблокировать"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (blocked) Accent else TextSecondary
                )
            }
            Spacer(Modifier.width(8.dp))
            if (blocked) {
                StatusPill("Блок")
            } else {
                Icon(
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
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = AccentInk,
                    checkedTrackColor = Accent,
                    uncheckedThumbColor = TextSecondary,
                    uncheckedTrackColor = Surface2,
                    uncheckedBorderColor = Stroke
                )
            )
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
