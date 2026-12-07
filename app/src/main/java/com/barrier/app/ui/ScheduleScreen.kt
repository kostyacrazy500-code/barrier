package com.barrier.app.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.barrier.app.data.BlockStore
import com.barrier.app.data.InstalledApp
import com.barrier.app.data.Schedule
import com.barrier.app.ui.theme.Accent
import com.barrier.app.ui.theme.AccentInk
import com.barrier.app.ui.theme.Danger
import com.barrier.app.ui.theme.Stroke
import com.barrier.app.ui.theme.Surface2
import com.barrier.app.ui.theme.TextPrimary
import com.barrier.app.ui.theme.TextSecondary
import com.barrier.app.ui.theme.TextTertiary
import com.barrier.app.util.daysLabel
import com.barrier.app.util.formatClock

@Composable
fun ScheduleScreen(
    now: Long,
    schedules: List<Schedule>,
    apps: List<InstalledApp>,
    targets: List<TargetApp>,
    onAdd: () -> Unit,
    onEdit: (Schedule) -> Unit,
    onToggle: (Schedule, Boolean) -> Unit,
    onDelete: (Schedule) -> Unit
) {
    var toDelete by remember { mutableStateOf<Schedule?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Расписание",
                        style = MaterialTheme.typography.headlineLarge,
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Автоматические окна блокировки",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
                FilledIconButton(
                    onClick = onAdd,
                    modifier = Modifier.size(48.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = Accent,
                        contentColor = AccentInk
                    )
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Добавить расписание")
                }
            }
        }

        if (schedules.isEmpty()) {
            item { EmptySchedules(onAdd) }
        } else {
            items(schedules, key = { it.id }) { schedule ->
                ScheduleCard(
                    schedule = schedule,
                    now = now,
                    apps = apps,
                    targets = targets,
                    onEdit = { onEdit(schedule) },
                    onToggle = { enabled -> onToggle(schedule, enabled) },
                    onDeleteRequest = { toDelete = schedule }
                )
            }
            item {
                Spacer(Modifier.height(2.dp))
                OutlinedActionButton(
                    text = "Добавить расписание",
                    onClick = onAdd,
                    icon = Icons.Rounded.Add
                )
            }
        }

        item {
            Text(
                "Расписание проверяется при каждом открытии приложения. Оно работает, пока включена служба специальных возможностей.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextTertiary,
                modifier = Modifier.padding(top = 10.dp)
            )
        }
    }

    toDelete?.let { schedule ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            containerColor = Surface2,
            title = { Text("Удалить расписание?") },
            text = {
                Text("«${schedule.name}» больше не будет блокировать приложения.")
            },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(schedule)
                    toDelete = null
                }) {
                    Text("Удалить", color = Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { toDelete = null }) {
                    Text("Отмена", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun EmptySchedules(onAdd: () -> Unit) {
    BarrierCard {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            IconCircle(Icons.Rounded.CalendarMonth, Accent, size = 48.dp)
            Spacer(Modifier.height(14.dp))
            Text("Пока нет расписаний", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                "Например: блокировать Telegram и TikTok по будням с 09:00 до 18:00.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Spacer(Modifier.height(16.dp))
            PrimaryButton("Создать расписание", onAdd)
        }
    }
}

@Composable
private fun ScheduleCard(
    schedule: Schedule,
    now: Long,
    apps: List<InstalledApp>,
    targets: List<TargetApp>,
    onEdit: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDeleteRequest: () -> Unit
) {
    val active = schedule.enabled &&
        schedule.isActiveAt(now) &&
        !BlockStore.isSchedulePaused(schedule.id, now)

    BarrierCard(onClick = onEdit) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconCircle(
                Icons.Rounded.CalendarMonth,
                if (schedule.enabled) Accent else TextTertiary,
                size = 42.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        schedule.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (active) {
                        Spacer(Modifier.width(8.dp))
                        StatusPill("Сейчас")
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    "${daysLabel(schedule.days)} · ${formatClock(schedule.startMinute)}–${formatClock(schedule.endMinute)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
            Switch(
                checked = schedule.enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = AccentInk,
                    checkedTrackColor = Accent,
                    uncheckedThumbColor = TextSecondary,
                    uncheckedTrackColor = Surface2,
                    uncheckedBorderColor = Stroke
                )
            )
        }

        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                schedule.packages.joinToString(", ") { appDisplayName(it, apps, targets) },
                style = MaterialTheme.typography.bodyMedium,
                color = TextTertiary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDeleteRequest,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = "Удалить",
                    tint = TextTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
