package com.barrier.app.ui

import android.graphics.drawable.Drawable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.barrier.app.data.AppRule
import com.barrier.app.data.BlockStore
import com.barrier.app.data.Presets
import com.barrier.app.data.Schedule
import com.barrier.app.i18n.AppStrings
import com.barrier.app.ui.theme.Accent
import com.barrier.app.ui.theme.AccentInk
import com.barrier.app.ui.theme.Stroke
import com.barrier.app.ui.theme.Surface1
import com.barrier.app.ui.theme.Surface2
import com.barrier.app.ui.theme.TextPrimary
import com.barrier.app.ui.theme.TextSecondary
import com.barrier.app.ui.theme.TextTertiary
import com.barrier.app.ui.theme.Warning
import com.barrier.app.util.formatClock
import com.barrier.app.util.formatElapsedClock
import com.barrier.app.util.formatRemaining

@Composable
fun HomeScreen(
    now: Long,
    targets: List<TargetApp>,
    rules: List<AppRule>,
    schedules: List<Schedule>,
    shortsEnabled: Boolean,
    accessibilityOn: Boolean,
    serviceAlive: Boolean,
    protectionOn: Boolean,
    protectionStartedAt: Long,
    batteryUnrestricted: Boolean,
    onOpenAccessibility: () -> Unit,
    onHelp: () -> Unit,
    onRequestBattery: () -> Unit,
    onToggleProtection: () -> Unit,
    onTargetClick: (TargetApp) -> Unit,
    onToggleShorts: (Boolean) -> Unit,
    onPickOther: () -> Unit
) {
    val s = appStrings()

    // First launch or permission revoked: show instructions instead of the
    // normal screen, so there are never two "enable blocking" buttons.
    if (!accessibilityOn) {
        OnboardingScreen(s, onOpenAccessibility, onHelp)
        return
    }

    val manual = if (protectionOn) rules.filter { it.isActive(now) } else emptyList()
    val activeSchedules = if (protectionOn) {
        schedules.filter {
            it.enabled && it.isActiveAt(now) && !BlockStore.isSchedulePaused(it.id, now)
        }
    } else {
        emptyList()
    }
    val blockedPkgs = manual.map { it.pkg }.toSet() + activeSchedules.flatMap { it.packages }
    val activeCount = blockedPkgs.size
    val elapsedMs = if (protectionOn && protectionStartedAt > 0L) {
        (now - protectionStartedAt).coerceAtLeast(0L)
    } else {
        0L
    }
    val youtubeIcon = targets.firstOrNull { it.pkg == Presets.YOUTUBE }?.icon

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            ScreenHeader(s.appName, s.tagline)
        }

        item {
            HeroSection(
                protectionOn = protectionOn,
                serviceAlive = serviceAlive,
                activeCount = activeCount,
                elapsedMs = elapsedMs,
                onToggle = onToggleProtection
            )
        }

        if (!serviceAlive) {
            item { ServiceStuckCard(s, onOpenAccessibility) }
        }

        if (protectionOn && !batteryUnrestricted) {
            item { BackgroundBanner(s, onRequestBattery) }
        }

        item {
            SectionTitle(
                text = s.appsSection,
                trailing = {
                    if (activeCount > 0) StatusPill(s.appsClosedPill(activeCount))
                }
            )
        }

        items(targets, key = { it.pkg }) { target ->
            val rule = manual.firstOrNull { it.pkg == target.pkg }
            val schedule = activeSchedules.firstOrNull { target.pkg in it.packages }
            TargetRow(
                s = s,
                target = target,
                rule = rule,
                schedule = schedule,
                now = now,
                onClick = { onTargetClick(target) }
            )
        }

        item {
            OutlinedActionButton(
                text = s.addOtherApp,
                onClick = onPickOther,
                icon = Icons.Rounded.Add
            )
        }

        item {
            ShortsCard(
                s = s,
                icon = youtubeIcon,
                checked = shortsEnabled,
                onCheckedChange = onToggleShorts
            )
        }

        item { FooterNote(s) }
    }
}

@Composable
private fun OnboardingScreen(
    s: AppStrings,
    onOpen: () -> Unit,
    onHelp: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            ScreenHeader(s.onboardingTitle, s.onboardingSubtitle)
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
                        s.onboardingHeading,
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        s.onboardingBody,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(Modifier.height(18.dp))
                StepRow("1", s.onboardingStep1)
                StepRow("2", s.onboardingStep2)
                StepRow("3", s.onboardingStep3)

                Spacer(Modifier.height(10.dp))
                Text(
                    s.onboardingRestrictedHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextTertiary
                )
                Spacer(Modifier.height(16.dp))
                PrimaryButton(s.onboardingEnableButton, onOpen)
                TextButton(
                    onClick = onHelp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(s.onboardingHelpLink, color = TextSecondary)
                }
            }
        }

        item { FooterNote(s) }
    }
}

/**
 * The single round master button. Off: tap to block every app. On: the same
 * button shows the live elapsed clock (00:00:01); tap again to unblock all.
 */
@Composable
private fun HeroSection(
    protectionOn: Boolean,
    serviceAlive: Boolean,
    activeCount: Int,
    elapsedMs: Long,
    onToggle: () -> Unit
) {
    val s = appStrings()

    val transition = rememberInfiniteTransition(label = "hero_glow")
    val glow by transition.animateFloat(
        initialValue = 0.26f,
        targetValue = 0.54f,
        animationSpec = infiniteRepeatable(
            animation = tween(1700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow"
    )
    val haloAlpha = if (protectionOn) glow else 0f

    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (protectionOn) s.heroActiveCaption else s.heroInactiveCaption,
            style = MaterialTheme.typography.labelMedium,
            letterSpacing = 1.8.sp,
            color = if (protectionOn) Accent else TextTertiary
        )
        Spacer(Modifier.height(8.dp))

        Box(
            modifier = Modifier.size(232.dp),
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
                                    Accent.copy(alpha = haloAlpha),
                                    Accent.copy(alpha = haloAlpha * 0.28f),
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
                    .size(188.dp)
                    .border(
                        width = 1.dp,
                        color = if (protectionOn) Accent.copy(alpha = 0.28f) else Stroke,
                        shape = CircleShape
                    )
            )

            Box(
                modifier = Modifier
                    .size(158.dp)
                    .shadow(
                        elevation = if (protectionOn) 24.dp else 0.dp,
                        shape = CircleShape,
                        ambientColor = Accent,
                        spotColor = Accent
                    )
                    .clip(CircleShape)
                    .background(
                        if (protectionOn) {
                            Brush.linearGradient(listOf(Accent, Color(0xFF8FD84A)))
                        } else {
                            Brush.linearGradient(listOf(Surface2, Surface1))
                        }
                    )
                    .border(
                        width = 1.dp,
                        color = if (protectionOn) Accent else Stroke,
                        shape = CircleShape
                    )
                    .clickable(
                        onClickLabel = if (protectionOn) {
                            s.heroTapToUnblockDesc
                        } else {
                            s.heroTapToBlockDesc
                        },
                        onClick = onToggle
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (protectionOn) {
                    val clock = formatElapsedClock(elapsedMs)
                    Text(
                        text = clock,
                        color = AccentInk,
                        fontSize = when {
                            clock.length <= 8 -> 26.sp
                            clock.length <= 10 -> 21.sp
                            else -> 17.sp
                        },
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = (-0.4).sp,
                        maxLines = 1,
                        textAlign = TextAlign.Center
                    )
                } else {
                    Icon(
                        Icons.Rounded.PowerSettingsNew,
                        contentDescription = s.heroTapToBlockDesc,
                        tint = TextTertiary,
                        modifier = Modifier.size(56.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Text(
            text = when {
                protectionOn && serviceAlive -> s.heroBlockedTitle
                protectionOn && !serviceAlive -> s.heroServiceOffTitle
                else -> s.heroInactiveTitle
            },
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = when {
                !serviceAlive -> s.heroServiceOffSubtitle
                protectionOn -> s.heroBlockedSubtitle(activeCount)
                else -> s.heroInactiveSubtitle
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (!serviceAlive) Warning else TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
    }
}

@Composable
private fun BackgroundBanner(s: AppStrings, onAllow: () -> Unit) {
    BarrierCard(borderColor = Warning.copy(alpha = 0.35f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconCircle(Icons.Rounded.BatteryChargingFull, Warning, size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    s.backgroundBannerTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Text(
                    s.backgroundBannerBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = onAllow) {
                Text(s.allow, color = Accent, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ServiceStuckCard(s: AppStrings, onOpen: () -> Unit) {
    BarrierCard(borderColor = Warning.copy(alpha = 0.35f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconCircle(Icons.Rounded.Warning, Warning, size = 42.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    s.serviceStuckTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Text(
                    s.serviceStuckBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        PrimaryButton(s.openSettings, onOpen)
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
    s: AppStrings,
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
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (target.custom) {
                        Spacer(Modifier.width(8.dp))
                        StatusPill(s.inListBadge, TextTertiary)
                    }
                }
                Spacer(Modifier.height(2.dp))
                val subtitle = when {
                    rule != null -> rule.until?.let {
                        s.remaining(formatRemaining(it - now))
                    } ?: s.untilOff
                    schedule != null -> s.scheduleSubtitle(schedule.name)
                    !target.installed -> s.notInstalled
                    target.custom -> s.customSubtitle
                    else -> s.tapToBlock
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
                    text = rule.until?.let { s.untilClock(formatClock(it)) } ?: s.blockedBadge
                )
                schedule != null -> StatusPill(s.scheduleBadge)
                !target.installed -> StatusPill(s.noneBadge, TextTertiary)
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
    s: AppStrings,
    icon: Drawable?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    BarrierCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppAvatar(icon, "▶", Color(0xFFFF0033), 46.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    s.shortsTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Text(
                    s.shortsSubtitle,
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
private fun FooterNote(s: AppStrings) {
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
            s.footerNote,
            style = MaterialTheme.typography.bodyMedium,
            color = TextTertiary
        )
    }
}
