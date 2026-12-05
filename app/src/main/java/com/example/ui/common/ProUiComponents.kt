package com.example.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmberPro
import com.example.ui.theme.AnodizedButtonBg
import com.example.ui.theme.BezelHairline
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElevatedCharcoal
import com.example.ui.theme.IosBlue
import com.example.ui.theme.IosGreen
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SapphireBlue
import com.example.ui.theme.contrastTextOn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import java.util.Locale
import kotlin.math.abs

/**
 * Tactile precision hardware pill replacing generic Material FilterChips across the suite.
 */
@Composable
fun ProHardwarePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    enabled: Boolean = true,
    onDarkCanvas: Boolean = false,
    badgeText: String? = null
) {
    val haptic = LocalHapticFeedback.current
    val baseBg = if (onDarkCanvas) AnodizedButtonBg.copy(alpha = 0.85f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    val baseBorder = if (onDarkCanvas) BezelHairline else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val baseText = if (onDarkCanvas) Color.White.copy(alpha = 0.86f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)

    val containerColor by animateColorAsState(
        targetValue = when {
            !enabled -> baseBg.copy(alpha = 0.35f)
            selected -> accentColor.copy(alpha = 0.22f)
            else -> baseBg
        },
        label = "pillBg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            !enabled -> baseBorder.copy(alpha = 0.25f)
            selected -> accentColor.copy(alpha = 0.92f)
            else -> baseBorder
        },
        label = "pillBorder"
    )
    val contentColor = when {
        !enabled -> baseText.copy(alpha = 0.42f)
        selected -> if (onDarkCanvas) Color.White else MaterialTheme.colorScheme.onSurface
        else -> baseText
    }

    Surface(
        onClick = {
            if (enabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
        },
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 1.2.dp else 0.75.dp, borderColor),
        modifier = modifier.heightIn(min = 38.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(accentColor, CircleShape)
                )
            }
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) accentColor else contentColor.copy(alpha = 0.75f),
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = contentColor,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (badgeText != null) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontFeatureSettings = "tnum"
                    ),
                    color = if (selected) accentColor else contentColor.copy(alpha = 0.65f),
                    fontSize = 9.sp,
                    modifier = Modifier
                        .background(
                            if (onDarkCanvas) Color.Black.copy(alpha = 0.24f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                            RoundedCornerShape(4.dp)
                        )
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }
    }
}

/**
 * Tactile precision ruler slider inspired by Leica / Sony / Lightroom hardware dials.
 * Supports double-tap on header readout to reset to [neutralValue], precision center detent ticks,
 * custom spectrum track (e.g. Kelvin temperature), and [onValueChangeFinished] for undo checkpoints.
 */
@Composable
fun ProTactileSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onValueChangeFinished: (() -> Unit)? = null,
    neutralValue: Float? = null,
    valueFormatter: (Float) -> String = { String.format(Locale.US, "%+.2f", it) },
    accentColor: Color = MaterialTheme.colorScheme.secondary,
    trackGradient: List<Color>? = null,
    onDarkCanvas: Boolean = true,
    tickCount: Int = 25
) {
    val haptic = LocalHapticFeedback.current
    val clamped = value.coerceIn(valueRange.start, valueRange.endInclusive)
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val norm = ((clamped - valueRange.start) / span).coerceIn(0f, 1f)
    val isNeutral = neutralValue != null && abs(clamped - neutralValue) < (span * 0.015f)

    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestOnFinished by rememberUpdatedState(onValueChangeFinished)
    val labelColor = if (onDarkCanvas) Color.White.copy(alpha = 0.88f) else MaterialTheme.colorScheme.onSurface
    val mutedTickColor = if (onDarkCanvas) Color.White.copy(alpha = 0.24f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
    val thumbRingColor = if (onDarkCanvas) Color(0xFF10131C) else MaterialTheme.colorScheme.surface
    val neutralThumbColor = if (onDarkCanvas) Color.White else MaterialTheme.colorScheme.onSurface

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .pointerInput(neutralValue) {
                    if (neutralValue != null) {
                        detectTapGestures(
                            onDoubleTap = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                latestOnChange(neutralValue.coerceIn(valueRange.start, valueRange.endInclusive))
                                latestOnFinished?.invoke()
                            }
                        )
                    }
                }
                .padding(horizontal = 2.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = labelColor,
                    fontSize = 12.sp
                )
                if (neutralValue != null && !isNeutral) {
                    Text(
                        text = "↺ 2× tap",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor.copy(alpha = 0.72f),
                        fontSize = 9.sp
                    )
                }
            }
            Text(
                text = valueFormatter(clamped),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.SemiBold
                ),
                color = if (isNeutral) labelColor.copy(alpha = 0.55f) else accentColor,
                fontSize = 11.sp,
                modifier = Modifier
                    .background(
                        if (isNeutral) Color.Transparent else accentColor.copy(alpha = 0.14f),
                        RoundedCornerShape(6.dp)
                    )
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .pointerInput(valueRange) {
                    detectTapGestures { offset ->
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        val pad = 12.dp.toPx()
                        val usable = (width - pad * 2f).coerceAtLeast(1f)
                        val fraction = ((offset.x - pad) / usable).coerceIn(0f, 1f)
                        val nextVal = valueRange.start + fraction * span
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        latestOnChange(nextVal)
                        latestOnFinished?.invoke()
                    }
                }
                .pointerInput(valueRange) {
                    detectHorizontalDragGestures(
                        onDragEnd = { latestOnFinished?.invoke() },
                        onDragCancel = { latestOnFinished?.invoke() }
                    ) { change, _ ->
                        change.consume()
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        val pad = 12.dp.toPx()
                        val usable = (width - pad * 2f).coerceAtLeast(1f)
                        val fraction = ((change.position.x - pad) / usable).coerceIn(0f, 1f)
                        val nextVal = valueRange.start + fraction * span
                        latestOnChange(nextVal)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(34.dp)) {
                val pad = 12.dp.toPx()
                val trackW = (size.width - pad * 2f).coerceAtLeast(1f)
                val cy = size.height / 2f

                // Precision scale ticks above track
                val safeTicks = tickCount.coerceAtLeast(5)
                for (i in 0..safeTicks) {
                    val f = i.toFloat() / safeTicks
                    val tx = pad + f * trackW
                    val isMajor = i == 0 || i == safeTicks || i % 4 == 0
                    val tickH = if (isMajor) 7.dp.toPx() else 4.dp.toPx()
                    drawLine(
                        color = if (isMajor) mutedTickColor.copy(alpha = 0.45f) else mutedTickColor,
                        start = Offset(tx, cy - 8.dp.toPx()),
                        end = Offset(tx, cy - 8.dp.toPx() - tickH),
                        strokeWidth = if (isMajor) 1.3.dp.toPx() else 0.9.dp.toPx()
                    )
                }

                // Base rail track
                val railH = 4.dp.toPx()
                if (trackGradient != null && trackGradient.size >= 2) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(trackGradient),
                        topLeft = Offset(pad, cy + 2.dp.toPx() - railH / 2f),
                        size = Size(trackW, railH),
                        cornerRadius = CornerRadius(railH / 2f, railH / 2f)
                    )
                } else {
                    drawRoundRect(
                        color = mutedTickColor.copy(alpha = 0.45f),
                        topLeft = Offset(pad, cy + 2.dp.toPx() - railH / 2f),
                        size = Size(trackW, railH),
                        cornerRadius = CornerRadius(railH / 2f, railH / 2f)
                    )
                    // Active segment from neutral (or start) to thumb
                    val anchorNorm = neutralValue?.let {
                        ((it - valueRange.start) / span).coerceIn(0f, 1f)
                    } ?: 0f
                    val leftX = pad + minOf(anchorNorm, norm) * trackW
                    val rightX = pad + maxOf(anchorNorm, norm) * trackW
                    drawRoundRect(
                        color = accentColor,
                        topLeft = Offset(leftX, cy + 2.dp.toPx() - railH / 2f),
                        size = Size((rightX - leftX).coerceAtLeast(2f), railH),
                        cornerRadius = CornerRadius(railH / 2f, railH / 2f)
                    )
                }

                // Neutral detent notch
                if (neutralValue != null && neutralValue in valueRange) {
                    val nx = pad + ((neutralValue - valueRange.start) / span).coerceIn(0f, 1f) * trackW
                    drawCircle(
                        color = labelColor.copy(alpha = 0.7f),
                        radius = 2.5.dp.toPx(),
                        center = Offset(nx, cy + 2.dp.toPx())
                    )
                }

                // Machined precision thumb reticle
                val thumbX = pad + norm * trackW
                val thumbY = cy + 2.dp.toPx()
                drawCircle(
                    color = accentColor.copy(alpha = 0.25f),
                    radius = 12.dp.toPx(),
                    center = Offset(thumbX, thumbY)
                )
                drawCircle(
                    color = thumbRingColor,
                    radius = 7.5.dp.toPx(),
                    center = Offset(thumbX, thumbY)
                )
                drawCircle(
                    color = if (isNeutral) neutralThumbColor else accentColor,
                    radius = 5.dp.toPx(),
                    center = Offset(thumbX, thumbY)
                )
            }
        }
    }
}

/**
 * Compact monospace hardware telemetry pill used on viewfinders, headers, and EXIF inspectors.
 */
@Composable
fun ProTelemetryPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    dotColor: Color? = null,
    accentColor: Color = SapphireBlue,
    onClick: (() -> Unit)? = null
) {
    val clickableMod = if (onClick != null) modifier.clickable(onClick = onClick) else modifier
    Row(
        modifier = clickableMod
            .background(Color(0xD90A0D14), RoundedCornerShape(8.dp))
            .border(0.75.dp, BezelHairline, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (dotColor != null) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(dotColor, CircleShape)
            )
        }
        if (label.isNotBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 9.sp
                ),
                color = Color.White.copy(alpha = 0.62f)
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontFeatureSettings = "tnum",
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp
            ),
            color = accentColor
        )
    }
}

/**
 * Anodized darkroom instrument card with hairline metallic bezel and optional header.
 */
@Composable
fun ProInstrumentCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    kicker: String? = null,
    icon: ImageVector? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    rightBadge: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(0.65.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (title != null || kicker != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(20.dp)
                            .background(accentColor, RoundedCornerShape(2.dp))
                    )
                    if (icon != null) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        if (kicker != null) {
                            Text(
                                text = kicker.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    letterSpacing = 0.9.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 9.sp
                            )
                        }
                        if (title != null) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                if (rightBadge != null) {
                    Text(
                        text = rightBadge,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontFeatureSettings = "tnum"
                        ),
                        color = accentColor,
                        fontSize = 10.sp,
                        modifier = Modifier
                            .background(accentColor.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                            .border(0.7.dp, accentColor.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
        }
        content()
    }
}

/**
 * Tactile metallic studio action button with optional gradient active style.
 */
@Composable
fun ProStudioButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    isPrimary: Boolean = false,
    accentColor: Color = IosBlue,
    @Suppress("UNUSED_PARAMETER") secondaryColor: Color = IosBlue,
    isDanger: Boolean = false
) {
    val haptic = LocalHapticFeedback.current
    val resolvedAccent = when {
        isDanger -> CrimsonAlert
        accentColor != IosBlue -> accentColor
        else -> MaterialTheme.colorScheme.primary
    }
    val fillColor = when {
        !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        isPrimary -> resolvedAccent
        isDanger -> CrimsonAlert.copy(alpha = 0.14f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val borderColor = when {
        !enabled -> MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
        isPrimary -> Color.Transparent
        isDanger -> CrimsonAlert.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    }
    val textColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        isPrimary -> contrastTextOn(resolvedAccent)
        isDanger -> CrimsonAlert
        else -> MaterialTheme.colorScheme.onSurface
    }

    Row(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(fillColor)
            .border(0.75.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = textColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Horizontal progress gauge bar for Diagnostics, Storage, Stability, and AI Scores.
 */
@Composable
fun ProScoreGaugeBar(
    label: String,
    scoreText: String,
    fraction: Float,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
            Text(
                text = scoreText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.SemiBold
                ),
                color = accentColor,
                fontSize = 11.sp
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                    .height(6.dp)
                    .background(
                        Brush.horizontalGradient(listOf(accentColor.copy(alpha = 0.7f), accentColor)),
                        RoundedCornerShape(3.dp)
                    )
            )
        }
    }
}

/**
 * Subtle tactile +/- stepper for precision counts (Bracketing EV step, Intervalometer shots/sec).
 */
@Composable
fun ProPrecisionStepper(
    label: String,
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    canDecrement: Boolean,
    canIncrement: Boolean,
    accentColor: Color = AmberPro,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .background(AnodizedButtonBg.copy(alpha = 0.8f), RoundedCornerShape(10.dp))
            .border(0.75.dp, BezelHairline, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.75f),
            fontSize = 10.sp
        )
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (canDecrement) Color.White.copy(alpha = 0.1f) else Color.Transparent)
                .clickable(enabled = canDecrement) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDecrement()
                },
            contentAlignment = Alignment.Center
        ) {
            Text("−", color = if (canDecrement) Color.White else Color.White.copy(alpha = 0.25f), fontWeight = FontWeight.Bold)
        }
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontFeatureSettings = "tnum",
                fontWeight = FontWeight.Bold
            ),
            color = accentColor,
            fontSize = 11.sp
        )
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (canIncrement) Color.White.copy(alpha = 0.1f) else Color.Transparent)
                .clickable(enabled = canIncrement) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onIncrement()
                },
            contentAlignment = Alignment.Center
        ) {
            Text("+", color = if (canIncrement) Color.White else Color.White.copy(alpha = 0.25f), fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * Clean Apple iOS UISegmentedControl style selector.
 */
@Composable
fun IosSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    testTags: List<String> = emptyList()
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            val tagMod = testTags.getOrNull(idx)?.let { Modifier.testTag(it) } ?: Modifier
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (selected) MaterialTheme.colorScheme.surface else Color.Transparent
                    )
                    .border(
                        width = if (selected) 0.6.dp else 0.dp,
                        color = if (selected) MaterialTheme.colorScheme.outline.copy(alpha = 0.5f) else Color.Transparent,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(idx)
                    }
                    .then(tagMod)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * iOS Inset Grouped Settings container with uppercase section header and optional footer note.
 */
@Composable
fun IosSettingsSection(
    header: String,
    modifier: Modifier = Modifier,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = header.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(0.55.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
        ) {
            content()
        }
        if (footer != null) {
            Text(
                text = footer,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }
    }
}

@Composable
fun IosSettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 52.dp),
        thickness = 0.55.dp,
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    )
}

@Composable
fun IosSettingsIconBadge(
    icon: ImageVector,
    backgroundColor: Color
) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(backgroundColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contrastTextOn(backgroundColor),
            modifier = Modifier.size(17.dp)
        )
    }
}

@Composable
fun IosSwitchRow(
    icon: ImageVector,
    iconBgColor: Color,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        IosSettingsIconBadge(icon = icon, backgroundColor = iconBgColor)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = IosGreen,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        )
    }
}

