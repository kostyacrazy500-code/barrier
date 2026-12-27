package com.barrier.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.Surface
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
import com.barrier.app.i18n.AppStrings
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
    val s = appStrings()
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
                        s.scheduleTitle,
                        style = MaterialTheme.typography.headlineLarge,
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        s.scheduleSubtitle,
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
                    Icon(Icons.Rounded.Add, contentDescription = s.addScheduleDesc)
                }
            }
        }

        if (schedules.isEmpty()) {
            item { EmptySchedules(s, onAdd) }
        } else {
            items(schedules, key = { it.id }) { schedule ->
                ScheduleCard(
                    s = s,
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
                    text = s.addScheduleButton,
                    onClick = onAdd,
                    icon = Icons.Rounded.Add
                )
            }
        }

        item {
            Text(
                s.scheduleFooter,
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
            title = { Text(s.deleteScheduleTitle) },
            text = { Text(s.deleteScheduleBody(schedule.name)) },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(schedule)
                    toDelete = null
                }) {
                    Text(s.delete, color = Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { toDelete = null }) {
                    Text(s.cancel, color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun EmptySchedules(s: AppStrings, onAdd: () -> Unit) {
    BarrierCard {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            IconCircle(Icons.Rounded.CalendarMonth, Accent, size = 48.dp)
            Spacer(Modifier.height(14.dp))
            Text(
                s.emptyScheduleTitle,
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                s.emptyScheduleBody,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Spacer(Modifier.height(16.dp))
            PrimaryButton(s.createScheduleButton, onAdd)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleCard(
    s: AppStrings,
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
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (active) {
                        Spacer(Modifier.width(8.dp))
                        StatusPill(s.nowBadge)
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    "${daysLabel(schedule.days, s)} · " +
                        "${formatClock(schedule.startMinute)}–${formatClock(schedule.endMinute)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
            GlowSwitch(
                checked = schedule.enabled,
                onCheckedChange = onToggle
            )
        }

        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Top) {
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                schedule.packages.forEach { pkg ->
                    AppPill(targetFor(pkg, apps, targets, s))
                }
            }
            IconButton(
                onClick = onDeleteRequest,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = s.delete,
                    tint = TextTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun AppPill(target: TargetApp) {
    Surface(
        shape = RoundedCornerShape(50),
        color = Surface2,
        border = BorderStroke(1.dp, Stroke)
    ) {
        Row(
            modifier = Modifier.padding(start = 4.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppAvatar(target.icon, target.letter, target.color, 22.dp)
            Spacer(Modifier.width(6.dp))
            Text(
                target.name,
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
