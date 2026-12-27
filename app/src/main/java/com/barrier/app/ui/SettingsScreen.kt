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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.barrier.app.BuildConfig
import com.barrier.app.i18n.AppLanguage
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
    batteryUnrestricted: Boolean,
    shortsEnabled: Boolean,
    aggressiveShorts: Boolean,
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    onOpenAccessibility: () -> Unit,
    onRequestBattery: () -> Unit,
    onToggleShorts: (Boolean) -> Unit,
    onToggleAggressive: (Boolean) -> Unit
) {
    val s = appStrings()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { ScreenHeader(s.settingsTitle, s.settingsSubtitle) }

        item { SectionTitle(s.languageSection) }

        item {
            BarrierCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppLanguage.ALL.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { lang ->
                                ChipSurface(
                                    text = lang.nativeName,
                                    selected = lang == language,
                                    onClick = { onLanguageChange(lang) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        item { SectionTitle(s.accessSection) }

        item {
            BarrierCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconCircle(
                        Icons.Rounded.AccessibilityNew,
                        if (accessibilityOn && serviceAlive) Accent else Warning,
                        size = 44.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            s.serviceName,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Spacer(Modifier.height(2.dp))
                        val (statusText, statusColor) = when {
                            accessibilityOn && serviceAlive -> s.serviceStatusOn to Accent
                            accessibilityOn -> s.serviceStatusNotRunning to Warning
                            else -> s.serviceStatusOff to Danger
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
                    s.serviceDescription,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Spacer(Modifier.height(12.dp))
                when {
                    !accessibilityOn -> PrimaryButton(s.enable, onOpenAccessibility)
                    !serviceAlive -> PrimaryButton(s.restart, onOpenAccessibility)
                    else -> OutlinedActionButton(s.openSettings, onOpenAccessibility)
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
                        Text(
                            s.backgroundTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            if (batteryUnrestricted) s.backgroundStatusOn else s.backgroundStatusOff,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (batteryUnrestricted) Accent else Warning
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    s.backgroundDescription,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                if (!batteryUnrestricted) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedActionButton(s.allow, onRequestBattery)
                }
            }
        }

        item { SectionTitle(s.reliabilitySection) }

        item {
            BarrierCard {
                Text(
                    s.reliabilityTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Spacer(Modifier.height(10.dp))
                Bullet(s.reliabilityBullet1)
                Bullet(s.reliabilityBullet2)
                Bullet(s.reliabilityBullet3)
                Bullet(s.reliabilityBullet4)
            }
        }

        item { SectionTitle(s.youtubeSection) }

        item {
            BarrierCard {
                ToggleRow(
                    icon = Icons.Rounded.PlayArrow,
                    iconTint = Color(0xFFFF0033),
                    title = s.blockShortsTitle,
                    subtitle = s.blockShortsSubtitle,
                    checked = shortsEnabled,
                    onCheckedChange = onToggleShorts
                )
                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = Stroke)
                Spacer(Modifier.height(14.dp))
                ToggleRow(
                    icon = Icons.Rounded.Bolt,
                    iconTint = Warning,
                    title = s.aggressiveTitle,
                    subtitle = s.aggressiveSubtitle,
                    checked = aggressiveShorts,
                    onCheckedChange = onToggleAggressive
                )
            }
        }

        item { SectionTitle(s.aboutSection) }

        item {
            BarrierCard {
                Text(
                    s.howItWorksTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Spacer(Modifier.height(10.dp))
                Bullet(s.howBullet1)
                Bullet(s.howBullet2)
                Bullet(s.howBullet3)
                Bullet(s.howBullet4)
                Bullet(s.howBullet5)
                Spacer(Modifier.height(14.dp))
                Text(
                    s.version(BuildConfig.VERSION_NAME),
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

