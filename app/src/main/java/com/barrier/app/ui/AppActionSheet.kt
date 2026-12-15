package com.barrier.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.barrier.app.data.AppRule
import com.barrier.app.ui.theme.Accent
import com.barrier.app.ui.theme.Danger
import com.barrier.app.ui.theme.Surface1
import com.barrier.app.ui.theme.TextPrimary
import com.barrier.app.ui.theme.TextSecondary
import com.barrier.app.ui.theme.TextTertiary
import com.barrier.app.util.formatRemaining

private val durations = listOf(
    "15 мин" to 15L * 60_000,
    "30 мин" to 30L * 60_000,
    "1 час" to 60L * 60_000,
    "2 часа" to 120L * 60_000,
    "4 часа" to 240L * 60_000,
    "8 часов" to 480L * 60_000
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppActionSheet(
    app: TargetApp,
    activeRule: AppRule?,
    now: Long,
    onDismiss: () -> Unit,
    onBlockFor: (Long) -> Unit,
    onBlockForever: () -> Unit,
    onUnblock: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Surface1,
        contentColor = TextPrimary,
        scrimColor = Color.Black.copy(alpha = 0.65f),
        dragHandle = { BottomSheetDefaults.DragHandle(color = TextTertiary) }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppAvatar(app.icon, app.letter, app.color, 54.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(app.name, style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(2.dp))
                    val until = activeRule?.until
                    val status = when {
                        activeRule == null -> "Выберите время или заблокируйте сразу"
                        until == null -> "Заблокировано, пока вы не отключите"
                        else -> "Осталось ${formatRemaining(until - now)}"
                    }
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (activeRule != null) Accent else TextSecondary
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            Text(
                "НА ВРЕМЯ",
                style = MaterialTheme.typography.labelMedium,
                color = TextTertiary
            )
            Spacer(Modifier.height(8.dp))

            durations.chunked(3).forEachIndexed { index, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (label, millis) ->
                        ChipSurface(
                            text = label,
                            selected = false,
                            onClick = { onBlockFor(millis) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (index == 0) Spacer(Modifier.height(8.dp))
            }

            Spacer(Modifier.height(18.dp))
            PrimaryButton(
                text = "Заблокировать",
                onClick = onBlockForever,
                icon = Icons.Rounded.Lock
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "До ручного снятия блокировки.",
                style = MaterialTheme.typography.bodySmall,
                color = TextTertiary
            )

            if (activeRule != null) {
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = onUnblock,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Снять блокировку",
                        color = Danger,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                "Блокировка на время снимется автоматически.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextTertiary
            )
        }
    }
}
