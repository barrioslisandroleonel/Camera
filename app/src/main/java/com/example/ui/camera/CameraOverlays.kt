package com.example.ui.camera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.GridOverlayType
import com.example.domain.model.LiveTelemetry
import com.example.ui.theme.AmberPro
import com.example.ui.theme.BezelHairline
import com.example.ui.theme.CinemaRecRed
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldFocus
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PanelGlassStrong
import com.example.ui.theme.SapphireBlue
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Optical viewfinder L-bracket corner reticles + optional Focus Peaking cyan trim.
 */
@Composable
fun ViewfinderCornerFrameOverlay(
    focusPeakingActive: Boolean,
    isRecording: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val margin = 12.dp.toPx()
        val arm = 18.dp.toPx()
        val stroke = if (isRecording) 2.2.dp.toPx() else 1.4.dp.toPx()
        val bracketColor = when {
            isRecording -> CinemaRecRed.copy(alpha = 0.9f)
            focusPeakingActive -> SapphireBlue.copy(alpha = 0.85f)
            else -> Color.White.copy(alpha = 0.48f)
        }

        val w = size.width
        val h = size.height
        // Top-Left
        drawLine(bracketColor, Offset(margin, margin), Offset(margin + arm, margin), stroke, StrokeCap.Square)
        drawLine(bracketColor, Offset(margin, margin), Offset(margin, margin + arm), stroke, StrokeCap.Square)
        // Top-Right
        drawLine(bracketColor, Offset(w - margin - arm, margin), Offset(w - margin, margin), stroke, StrokeCap.Square)
        drawLine(bracketColor, Offset(w - margin, margin), Offset(w - margin, margin + arm), stroke, StrokeCap.Square)
        // Bottom-Left
        drawLine(bracketColor, Offset(margin, h - margin), Offset(margin + arm, h - margin), stroke, StrokeCap.Square)
        drawLine(bracketColor, Offset(margin, h - margin - arm), Offset(margin, h - margin), stroke, StrokeCap.Square)
        // Bottom-Right
        drawLine(bracketColor, Offset(w - margin - arm, h - margin), Offset(w - margin, h - margin), stroke, StrokeCap.Square)
        drawLine(bracketColor, Offset(w - margin, h - margin - arm), Offset(w - margin, h - margin), stroke, StrokeCap.Square)

        // Subtle center optical crosshair
        val cx = w / 2f
        val cy = h / 2f
        val crossArm = 7.dp.toPx()
        val crossColor = Color.White.copy(alpha = 0.25f)
        drawLine(crossColor, Offset(cx - crossArm, cy), Offset(cx - 2.dp.toPx(), cy), 1.dp.toPx())
        drawLine(crossColor, Offset(cx + 2.dp.toPx(), cy), Offset(cx + crossArm, cy), 1.dp.toPx())
        drawLine(crossColor, Offset(cx, cy - crossArm), Offset(cx, cy - 2.dp.toPx()), 1.dp.toPx())
        drawLine(crossColor, Offset(cx, cy + 2.dp.toPx()), Offset(cx, cy + crossArm), 1.dp.toPx())
    }
}

/**
 * Spatial 8x6 Focus Peaking overlay visualizing zones with strongest edge focus energy.
 */
@Composable
fun ViewfinderFocusPeakingOverlay(
    peakingGrid: FloatArray,
    modifier: Modifier = Modifier
) {
    if (peakingGrid.size < 48) return
    Canvas(modifier = modifier.fillMaxSize()) {
        val cols = 8
        val rows = 6
        val cellW = size.width / cols
        val cellH = size.height / rows
        val strokePx = 1.6.dp.toPx()
        val cornerArm = (minOf(cellW, cellH) * 0.28f).coerceAtLeast(6.dp.toPx())

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val energy = peakingGrid[r * cols + c]
                if (energy > 0.26f) {
                    val strength = ((energy - 0.26f) / 0.74f).coerceIn(0.2f, 1f)
                    val color = SapphireBlue.copy(alpha = 0.35f + 0.55f * strength)
                    val left = c * cellW + 4.dp.toPx()
                    val top = r * cellH + 4.dp.toPx()
                    val right = (c + 1) * cellW - 4.dp.toPx()
                    val bottom = (r + 1) * cellH - 4.dp.toPx()
                    if (right > left && bottom > top) {
                        drawRect(
                            color = color.copy(alpha = 0.08f * strength),
                            topLeft = Offset(left, top),
                            size = Size(right - left, bottom - top)
                        )
                        drawLine(color, Offset(left, top), Offset(left + cornerArm, top), strokePx)
                        drawLine(color, Offset(left, top), Offset(left, top + cornerArm), strokePx)
                        drawLine(color, Offset(right - cornerArm, bottom), Offset(right, bottom), strokePx)
                        drawLine(color, Offset(right, bottom - cornerArm), Offset(right, bottom), strokePx)
                    }
                }
            }
        }
    }
}

@Composable
fun ViewfinderZebraWarningOverlay(
    overexposedPercent: Float,
    modifier: Modifier = Modifier
) {
    if (overexposedPercent <= 0.08f) return
    Canvas(modifier = modifier.fillMaxSize()) {
        val bandH = 6.dp.toPx()
        val stripeStep = 14.dp.toPx()
        val color = CrimsonAlert.copy(alpha = (overexposedPercent * 2.2f).coerceIn(0.35f, 0.85f))
        var x = 0f
        while (x < size.width) {
            drawLine(
                color = color,
                start = Offset(x, 0f),
                end = Offset((x + bandH).coerceAtMost(size.width), bandH),
                strokeWidth = 2.2.dp.toPx()
            )
            x += stripeStep
        }
    }
}

@Composable
fun CompositionGridOverlay(
    gridType: GridOverlayType,
    modifier: Modifier = Modifier
) {
    if (gridType == GridOverlayType.NONE) return
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val lineColor = Color.White.copy(alpha = 0.24f)
        val dotColor = Color.White.copy(alpha = 0.55f)
        val stroke = 0.85.dp.toPx()

        when (gridType) {
            GridOverlayType.RULE_OF_THIRDS -> {
                val x1 = w / 3f
                val x2 = 2f * w / 3f
                val y1 = h / 3f
                val y2 = 2f * h / 3f
                drawLine(lineColor, Offset(x1, 0f), Offset(x1, h), stroke)
                drawLine(lineColor, Offset(x2, 0f), Offset(x2, h), stroke)
                drawLine(lineColor, Offset(0f, y1), Offset(w, y1), stroke)
                drawLine(lineColor, Offset(0f, y2), Offset(w, y2), stroke)
                listOf(Offset(x1, y1), Offset(x2, y1), Offset(x1, y2), Offset(x2, y2)).forEach { pt ->
                    drawCircle(dotColor, radius = 2.dp.toPx(), center = pt)
                }
            }
            GridOverlayType.GOLDEN_RATIO -> {
                val g1 = 0.382f
                val g2 = 0.618f
                drawLine(lineColor, Offset(w * g1, 0f), Offset(w * g1, h), stroke)
                drawLine(lineColor, Offset(w * g2, 0f), Offset(w * g2, h), stroke)
                drawLine(lineColor, Offset(0f, h * g1), Offset(w, h * g1), stroke)
                drawLine(lineColor, Offset(0f, h * g2), Offset(w, h * g2), stroke)
            }
            GridOverlayType.DIAGONAL -> {
                drawLine(lineColor, Offset(0f, 0f), Offset(w, h), stroke)
                drawLine(lineColor, Offset(w, 0f), Offset(0f, h), stroke)
            }
            GridOverlayType.SQUARE -> {
                for (i in 1..3) {
                    drawLine(lineColor, Offset(w * i / 4f, 0f), Offset(w * i / 4f, h), stroke)
                    drawLine(lineColor, Offset(0f, h * i / 4f), Offset(w, h * i / 4f), stroke)
                }
            }
            GridOverlayType.NONE -> Unit
        }
    }
}

@Composable
fun ElectronicHorizonLevel(
    rollDegrees: Float,
    modifier: Modifier = Modifier
) {
    val isLevel = abs(rollDegrees) < 1.5f
    val animRoll by animateFloatAsState(targetValue = rollDegrees.coerceIn(-35f, 35f), label = "horizonRoll")
    val color = if (isLevel) EmeraldFocus else Color.White.copy(alpha = 0.78f)

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(modifier = Modifier.size(width = 160.dp, height = 26.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            drawLine(Color.White.copy(alpha = 0.45f), Offset(cx - 64.dp.toPx(), cy), Offset(cx - 42.dp.toPx(), cy), 1.4.dp.toPx())
            drawLine(Color.White.copy(alpha = 0.45f), Offset(cx + 42.dp.toPx(), cy), Offset(cx + 64.dp.toPx(), cy), 1.4.dp.toPx())

            rotate(degrees = -animRoll, pivot = Offset(cx, cy)) {
                drawLine(
                    color = color,
                    start = Offset(cx - 34.dp.toPx(), cy),
                    end = Offset(cx - 8.dp.toPx(), cy),
                    strokeWidth = if (isLevel) 2.4.dp.toPx() else 1.7.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = color,
                    start = Offset(cx + 8.dp.toPx(), cy),
                    end = Offset(cx + 34.dp.toPx(), cy),
                    strokeWidth = if (isLevel) 2.4.dp.toPx() else 1.7.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawCircle(color = color, radius = 2.dp.toPx(), center = Offset(cx, cy))
            }
        }
        Text(
            text = String.format(Locale.US, "%+.1f°", rollDegrees),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontFeatureSettings = "tnum"
            ),
            color = color.copy(alpha = if (isLevel) 0.95f else 0.7f),
            fontSize = 9.sp
        )
    }
}

@Composable
fun LiveHistogramCard(
    telemetry: LiveTelemetry,
    showRgb: Boolean,
    showZebraAlerts: Boolean,
    showFocusScore: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(PanelGlassStrong, RoundedCornerShape(12.dp))
            .border(0.8.dp, BezelHairline, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .width(154.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (showRgb) "RGB WAVE" else "LUMA HIST",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = Color.White.copy(alpha = 0.88f),
                fontSize = 9.sp
            )
            if (showFocusScore) {
                val sharpPct = (telemetry.focusSharpnessScore * 100).roundToInt()
                Text(
                    text = if (sharpPct > 45) "AF OK" else "AF $sharpPct%",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontFeatureSettings = "tnum"
                    ),
                    color = if (sharpPct > 45) EmeraldFocus else AmberPro,
                    fontSize = 9.sp
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
        ) {
            val w = size.width
            val h = size.height
            // Subtle calibration grid lines
            listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
                drawLine(Color.White.copy(alpha = 0.08f), Offset(w * frac, 0f), Offset(w * frac, h), 0.7.dp.toPx())
            }
            drawLine(Color.White.copy(alpha = 0.08f), Offset(0f, h * 0.5f), Offset(w, h * 0.5f), 0.7.dp.toPx())

            if (showRgb) {
                drawChannelPath(telemetry.redHistogram, Color(0xCCEF4444), w, h)
                drawChannelPath(telemetry.greenHistogram, Color(0xCC10B981), w, h)
                drawChannelPath(telemetry.blueHistogram, Color(0xCC38BDF8), w, h)
            } else {
                val bins = telemetry.lumaHistogram
                val stepW = w / bins.size.coerceAtLeast(1)
                bins.forEachIndexed { idx, v ->
                    val barH = v.coerceIn(0f, 1f) * h
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.9f), SapphireBlue.copy(alpha = 0.45f))
                        ),
                        topLeft = Offset(idx * stepW, h - barH),
                        size = Size((stepW - 1f).coerceAtLeast(1f), barH)
                    )
                }
            }
        }
        if (showZebraAlerts && (telemetry.overexposedPercent > 0.08f || telemetry.underexposedPercent > 0.25f)) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        (if (telemetry.overexposedPercent > 0.08f) CrimsonAlert else AmberPro).copy(alpha = 0.16f),
                        RoundedCornerShape(5.dp)
                    )
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = "Alerta de exposición",
                    tint = if (telemetry.overexposedPercent > 0.08f) CrimsonAlert else AmberPro,
                    modifier = Modifier.size(11.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (telemetry.overexposedPercent > 0.08f) "CLIP ALTAS LUCES" else "SUBEXPUESTO",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = if (telemetry.overexposedPercent > 0.08f) CrimsonAlert else AmberPro,
                    fontSize = 8.sp
                )
            }
        }
    }
}

private fun DrawScope.drawChannelPath(
    bins: FloatArray,
    color: Color,
    w: Float,
    h: Float
) {
    if (bins.isEmpty()) return
    val strokePath = Path()
    val fillPath = Path()
    val stepW = w / (bins.size - 1).coerceAtLeast(1)
    fillPath.moveTo(0f, h)
    bins.forEachIndexed { idx, v ->
        val x = idx * stepW
        val y = h - v.coerceIn(0f, 1f) * h
        if (idx == 0) strokePath.moveTo(x, y) else strokePath.lineTo(x, y)
        fillPath.lineTo(x, y)
    }
    fillPath.lineTo(w, h)
    fillPath.close()
    drawPath(path = fillPath, color = color.copy(alpha = 0.16f))
    drawPath(path = strokePath, color = color, style = Stroke(width = 1.35.dp.toPx()))
}

/**
 * Cinema-grade segmented audio VU meter wired to live Audio Amplitude.
 */
@Composable
fun LiveAudioVuMeter(
    amplitude: Double,
    audioEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val normalized by animateFloatAsState(
        targetValue = if (!audioEnabled) 0f else (amplitude.toFloat() / 32768f).coerceIn(0f, 1f),
        label = "vuAmp"
    )
    Row(
        modifier = modifier
            .background(PanelGlassStrong, RoundedCornerShape(10.dp))
            .border(0.75.dp, BezelHairline, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = if (audioEnabled) Icons.Default.Mic else Icons.Default.MicOff,
            contentDescription = if (audioEnabled) "Audio activo" else "Audio silenciado",
            tint = if (audioEnabled) EmeraldFocus else CrimsonAlert,
            modifier = Modifier.size(13.dp)
        )
        Canvas(modifier = Modifier.width(68.dp).height(10.dp)) {
            val segments = 12
            val gap = 2.dp.toPx()
            val segW = (size.width - gap * (segments - 1)) / segments
            val activeCount = (normalized * segments).roundToInt()
            for (i in 0 until segments) {
                val active = i < activeCount
                val segColor = when {
                    i >= 10 -> CinemaRecRed
                    i >= 7 -> AmberPro
                    else -> EmeraldFocus
                }
                drawRoundRect(
                    color = if (active) segColor else Color.White.copy(alpha = 0.12f),
                    topLeft = Offset(i * (segW + gap), 1.dp.toPx()),
                    size = Size(segW, size.height - 2.dp.toPx()),
                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                )
            }
        }
        Text(
            text = if (audioEnabled) "dB" else "MUTE",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 8.sp
        )
    }
}

@Composable
fun FocusReticleOverlay(
    focusPointNormalized: Pair<Float, Float>?,
    isLocked: Boolean,
    containerWidthPx: Float,
    containerHeightPx: Float,
    evIndex: Int = 0,
    evStep: Float = 0.33f,
    canAdjustEv: Boolean = false,
    onAdjustEvStep: (Int) -> Unit = {}
) {
    AnimatedVisibility(
        visible = focusPointNormalized != null,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        focusPointNormalized?.let { (nx, ny) ->
            val xPx = (nx * containerWidthPx).roundToInt().coerceIn(24, (containerWidthPx - 140).roundToInt().coerceAtLeast(24)) - 24
            val yPx = (ny * containerHeightPx).roundToInt().coerceIn(36, (containerHeightPx - 120).roundToInt().coerceAtLeast(36)) - 36
            val ringColor = if (isLocked || evIndex != 0) AmberPro else Color.White.copy(alpha = 0.94f)
            val showRightSun = nx < 0.78f
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.offset { IntOffset(xPx, yPx) }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!showRightSun && canAdjustEv) {
                        FocusSunExposureColumn(
                            evIndex = evIndex,
                            evStep = evStep,
                            ringColor = ringColor,
                            onAdjustEvStep = onAdjustEvStep
                        )
                    }
                    Canvas(modifier = Modifier.size(64.dp)) {
                        val boxSize = size.minDimension - 8.dp.toPx()
                        val left = (size.width - boxSize) / 2f
                        val top = (size.height - boxSize) / 2f
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        drawRoundRect(
                            color = ringColor,
                            topLeft = Offset(left, top),
                            size = Size(boxSize, boxSize),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                            style = Stroke(width = 1.6.dp.toPx())
                        )
                        // iOS style inward edge ticks on all 4 sides
                        val tick = 5.dp.toPx()
                        drawLine(ringColor, Offset(cx, top), Offset(cx, top + tick), 1.4.dp.toPx())
                        drawLine(ringColor, Offset(cx, top + boxSize - tick), Offset(cx, top + boxSize), 1.4.dp.toPx())
                        drawLine(ringColor, Offset(left, cy), Offset(left + tick, cy), 1.4.dp.toPx())
                        drawLine(ringColor, Offset(left + boxSize - tick, cy), Offset(left + boxSize, cy), 1.4.dp.toPx())
                        drawCircle(ringColor.copy(alpha = 0.75f), radius = 2.2.dp.toPx(), center = Offset(cx, cy))
                    }
                    if (showRightSun && canAdjustEv) {
                        FocusSunExposureColumn(
                            evIndex = evIndex,
                            evStep = evStep,
                            ringColor = ringColor,
                            onAdjustEvStep = onAdjustEvStep
                        )
                    }
                }
                if (isLocked) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .background(AmberPro, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = Color.Black, modifier = Modifier.size(10.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            "AE/AF LOCK",
                            color = Color.Black,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FocusSunExposureColumn(
    evIndex: Int,
    evStep: Float,
    ringColor: Color,
    onAdjustEvStep: (Int) -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .background(Color(0x99000000), RoundedCornerShape(10.dp))
            .border(0.6.dp, ringColor.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
            .padding(horizontal = 4.dp, vertical = 3.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        androidx.compose.material3.TextButton(
            onClick = { onAdjustEvStep(1) },
            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            modifier = Modifier.size(22.dp)
        ) {
            Text("+", color = AmberPro, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
        Text(
            text = if (evIndex == 0) "☀" else String.format(Locale.US, "%+.1f", evIndex * evStep),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontFeatureSettings = "tnum"
            ),
            color = ringColor,
            fontSize = 8.sp
        )
        androidx.compose.material3.TextButton(
            onClick = { onAdjustEvStep(-1) },
            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            modifier = Modifier.size(22.dp)
        ) {
            Text("−", color = AmberPro, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
    }
}
