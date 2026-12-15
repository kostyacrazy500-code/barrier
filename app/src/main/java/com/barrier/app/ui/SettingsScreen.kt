package com.barrier.app.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.barrier.app.ui.theme.Accent
import com.barrier.app.ui.theme.Danger
import com.barrier.app.ui.theme.Stroke
import com.barrier.app.ui.theme.TextPrimary
import com.barrier.app.ui.theme.TextSecondary
import com.barrier.app.ui.theme.TextTertiary
import com.barrier.app.ui.theme.Warning

@Composable
fun SettingsScreen(
    accessibilityOn: Boolean,
    serviceAlive: Boolean,
    blockingEnabled: Boolean,
    batteryUnrestricted: Boolean,
    shortsEnabled: Boolean,
    aggressiveShorts: Boolean,
    onOpenAccessibility: () -> Unit,
    onRequestBattery: () -> Unit,
    onToggleBlocking: (Boolean) -> Unit,
    onToggleShorts: (Boolean) -> Unit,
    onToggleAggressive: (Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { ScreenHeader("Настройки", "Доступы и поведение блокировки") }

        item { SectionTitle("Блокировка") }

        item {
            BarrierCard {
                ToggleRow(
                    icon = Icons.Rounded.Shield,
                    iconTint = if (blockingEnabled) Accent else Warning,
                    title = "Блокировка включена",
                    subtitle = if (blockingEnabled) {
                        "Правила и расписания действуют"
                    } else {
                        "Всё выключено: ничего не блокируется"
                    },
                    checked = blockingEnabled,
                    onCheckedChange = onToggleBlocking
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Выключение останавливает блокировки, правила сохраняются. Красная кнопка на главной снимает всё сразу.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }

        item { SectionTitle("Доступ") }

        item {
            BarrierCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconCircle(
                        Icons.Rounded.AccessibilityNew,
                        if (accessibilityOn) Accent else Warning,
                        size = 44.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Служба специальных возможностей",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(2.dp))
                        val (statusText, statusColor) = when {
                            accessibilityOn && serviceAlive ->
                                "Включена — блокировки работают" to Accent
                            accessibilityOn ->
                                "Включена, но не запущена — выключите и включите снова" to Warning
                            else ->
                                "Выключена — блокировки не работают" to Danger
                        }
                        Text(
                            statusText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = statusColor
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "Android использует эту службу, чтобы приложение видело, какое окно открыто. Без неё блокировка невозможна.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Spacer(Modifier.height(12.dp))
                when {
                    !accessibilityOn -> PrimaryButton("Включить", onOpenAccessibility)
                    !serviceAlive -> PrimaryButton("Перезапустить", onOpenAccessibility)
                    else -> OutlinedActionButton("Открыть настройки", onOpenAccessibility)
                }
            }
        }

        item {
            BarrierCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconCircle(
                        Icons.Rounded.BatteryChargingFull,
                        if (batteryUnrestricted) Accent else Warning,
                        size = 44.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Работа в фоне", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            if (batteryUnrestricted) "Без ограничений"
                            else "Система может останавливать",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (batteryUnrestricted) Accent else Warning
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "Разрешите работу без ограничений, чтобы защита не отключалась, когда экран выключен.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                if (!batteryUnrestricted) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedActionButton("Разрешить", onRequestBattery)
                }
            }
        }

        item { SectionTitle("Надёжность") }

        item {
            BarrierCard {
                Text("Как ведёт себя защита", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                Bullet("После обычной перезагрузки блокировки сохраняются.")
                Bullet("Если телефон полностью разрядился, блокировка снимается сама.")
                Bullet("Службу доступности Android иногда отключает сам — приложение покажет это и напомнит уведомлением.")
                Bullet("Постоянное уведомление подтверждает, что защита работает, и выключает всё одним нажатием.")
            }
        }

        item { SectionTitle("YouTube") }

        item {
            BarrierCard {
                ToggleRow(
                    icon = Icons.Rounded.PlayArrow,
                    iconTint = Color(0xFFFF0033),
                    title = "Блокировать Shorts",
                    subtitle = "Обычные видео и длинные ролики остаются",
                    checked = shortsEnabled,
                    onCheckedChange = onToggleShorts
                )
                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = Stroke)
                Spacer(Modifier.height(14.dp))
                ToggleRow(
                    icon = Icons.Rounded.Bolt,
                    iconTint = Warning,
                    title = "Усиленное обнаружение",
                    subtitle = "Помогает, если YouTube обновил интерфейс. Может срабатывать чаще",
                    checked = aggressiveShorts,
                    onCheckedChange = onToggleAggressive
                )
            }
        }

        item { SectionTitle("О приложении") }

        item {
            BarrierCard {
                Text("Как это работает", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                Bullet("Заблокированное приложение сразу закрывается и звук останавливается.")
                Bullet("Экран блокировки сам исчезает через 3 секунды; кнопка «Выйти из приложения» закрывает его сразу.")
                Bullet("Shorts определяются по интерфейсу YouTube и закрываются автоматически.")
                Bullet("Расписание проверяется при каждом открытии приложения.")
                Bullet("Данные хранятся только на телефоне и никуда не передаются.")
                Spacer(Modifier.height(14.dp))
                Text(
                    "Версия ${com.barrier.app.BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextTertiary
                )
            }
        }
    }
}

@Composable
private fun Bullet(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .size(5.dp)
                .clip(CircleShape)
                .background(Accent)
        )
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
    }
}
