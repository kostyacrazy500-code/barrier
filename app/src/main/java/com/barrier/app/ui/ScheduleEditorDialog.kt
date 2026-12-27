package com.barrier.app.ui

import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.barrier.app.data.Schedule
import com.barrier.app.i18n.AppStrings
import com.barrier.app.ui.theme.Accent
import com.barrier.app.ui.theme.Stroke
import com.barrier.app.ui.theme.Surface1
import com.barrier.app.ui.theme.Surface2
import com.barrier.app.ui.theme.TextPrimary
import com.barrier.app.ui.theme.TextSecondary
import com.barrier.app.ui.theme.TextTertiary
import com.barrier.app.util.formatClock
import java.util.Calendar
import java.util.UUID

private val dayValues = listOf(
    Calendar.MONDAY,
    Calendar.TUESDAY,
    Calendar.WEDNESDAY,
    Calendar.THURSDAY,
    Calendar.FRIDAY,
    Calendar.SATURDAY,
    Calendar.SUNDAY
)

private val defaultDays = setOf(
    Calendar.MONDAY,
    Calendar.TUESDAY,
    Calendar.WEDNESDAY,
    Calendar.THURSDAY,
    Calendar.FRIDAY
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleEditorDialog(
    initial: Schedule?,
    targets: List<TargetApp>,
    onDismiss: () -> Unit,
    onSave: (Schedule) -> Unit
) {
    val s = appStrings()
    var name by remember(initial?.id) { mutableStateOf(initial?.name ?: "") }
    var days by remember(initial?.id) { mutableStateOf(initial?.days ?: defaultDays) }
    var start by remember(initial?.id) { mutableIntStateOf(initial?.startMinute ?: 9 * 60) }
    var end by remember(initial?.id) { mutableIntStateOf(initial?.endMinute ?: 18 * 60) }
    var selected by remember(initial?.id) {
        mutableStateOf(initial?.packages ?: targets.map { it.pkg }.toSet())
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    val valid = days.isNotEmpty() && selected.isNotEmpty() && start != end

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                shape = RoundedCornerShape(28.dp),
                color = Surface1,
                border = BorderStroke(1.dp, Stroke)
            ) {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, top = 16.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (initial == null) s.editorNewTitle else s.editorEditTitle,
                                style = MaterialTheme.typography.headlineMedium,
                                color = TextPrimary
                            )
                            Text(
                                s.editorSubtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, s.close, tint = TextSecondary)
                        }
                    }

                    Column(
                        Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp)
                    ) {
                        Spacer(Modifier.height(10.dp))

                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(s.fieldName) },
                            placeholder = { Text(s.fieldNamePlaceholder) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Accent,
                                unfocusedBorderColor = Stroke,
                                cursorColor = Accent,
                                focusedLabelColor = Accent
                            )
                        )

                        Spacer(Modifier.height(20.dp))
                        FieldLabel(s.fieldDays)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            dayValues.forEachIndexed { index, value ->
                                val isSelected = value in days
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        days = if (isSelected) days - value else days + value
                                    },
                                    label = { Text(s.weekdayShort.getOrElse(index) { "" }) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = Surface2,
                                        labelColor = TextSecondary,
                                        selectedContainerColor = Accent.copy(alpha = 0.18f),
                                        selectedLabelColor = Accent
                                    )
                                )
                            }
                        }

                        Spacer(Modifier.height(20.dp))
                        FieldLabel(s.fieldTime)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TimeCard(
                                label = s.startLabel,
                                value = formatClock(start),
                                modifier = Modifier.weight(1f)
                            ) {
                                showTimePicker(context, start) { start = it }
                            }
                            TimeCard(
                                label = s.endLabel,
                                value = formatClock(end),
                                modifier = Modifier.weight(1f)
                            ) {
                                showTimePicker(context, end) { end = it }
                            }
                        }
                        if (start == end) {
                            ErrorText(s.timeError)
                        }

                        Spacer(Modifier.height(20.dp))
                        FieldLabel(s.fieldApps)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            targets.chunked(2).forEach { rowTargets ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    rowTargets.forEach { target ->
                                        val isSelected = target.pkg in selected
                                        AppSelectRow(
                                            target = target,
                                            selected = isSelected,
                                            modifier = Modifier.weight(1f),
                                            onClick = {
                                                selected = if (isSelected) {
                                                    selected - target.pkg
                                                } else {
                                                    selected + target.pkg
                                                }
                                            }
                                        )
                                    }
                                    if (rowTargets.size == 1) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                        Text(
                            s.editorAppsHint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextTertiary,
                            modifier = Modifier.padding(top = 10.dp)
                        )

                        Spacer(Modifier.height(20.dp))
                    }

                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        PrimaryButton(
                            text = s.save,
                            enabled = valid,
                            onClick = {
                                onSave(
                                    Schedule(
                                        id = initial?.id ?: UUID.randomUUID().toString(),
                                        name = name.trim().ifBlank { s.defaultScheduleName },
                                        days = days,
                                        startMinute = start,
                                        endMinute = end,
                                        packages = selected,
                                        enabled = initial?.enabled ?: true
                                    )
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppSelectRow(
    target: TargetApp,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = if (selected) Accent.copy(alpha = 0.16f) else Surface2,
        border = BorderStroke(1.dp, if (selected) Accent.copy(alpha = 0.55f) else Stroke)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppAvatar(
                icon = target.icon,
                letter = target.letter,
                color = target.color,
                size = 30.dp
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = target.name,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) Accent else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (selected) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Accent,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = TextSecondary,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

@Composable
private fun TimeCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = Surface2,
        border = BorderStroke(1.dp, Stroke)
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = TextTertiary)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleLarge, color = Accent)
        }
    }
}

private fun showTimePicker(context: Context, current: Int, onPicked: (Int) -> Unit) {
    TimePickerDialog(
        context,
        { _, hour, minute -> onPicked(hour * 60 + minute) },
        current / 60,
        current % 60,
        true
    ).show()
}
