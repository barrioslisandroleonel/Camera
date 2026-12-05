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
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.GridOverlayType
import com.example.domain.model.LiveTelemetry
import com.example.ui.theme.AmberPro
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldFocus
import com.example.ui.theme.PanelGlass
import com.example.ui.theme.SapphireBlue
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun CompositionGridOverlay(
    gridType: GridOverlayType,
    modifier: Modifier = Modifier
) {
    if (gridType == GridOverlayType.NONE) return
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val lineColor = Color.White.copy(alpha = 0.28f)
        val stroke = 1.dp.toPx()

        when (gridType) {
            GridOverlayType.RULE_OF_THIRDS -> {
                drawLine(lineColor, Offset(w / 3f, 0f), Offset(w / 3f, h), stroke)
                drawLine(lineColor, Offset(2f * w / 3f, 0f), Offset(2f * w / 3f, h), stroke)
                drawLine(lineColor, Offset(0f, h / 3f), Offset(w, h / 3f), stroke)
                drawLine(lineColor, Offset(0f, 2f * h / 3f), Offset(w, 2f * h / 3f), stroke)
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
    val color = if (isLevel) EmeraldFocus else Color.White.copy(alpha = 0.72f)

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(width = 140.dp, height = 28.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            // Center reference ticks
            drawLine(Color.White.copy(alpha = 0.4f), Offset(cx - 56.dp.toPx(), cy), Offset(cx - 38.dp.toPx(), cy), 1.5.dp.toPx())
            drawLine(Color.White.copy(alpha = 0.4f), Offset(cx + 38.dp.toPx(), cy), Offset(cx + 56.dp.toPx(), cy), 1.5.dp.toPx())

            rotate(degrees = -animRoll, pivot = Offset(cx, cy)) {
                drawLine(
                    color = color,
                    start = Offset(cx - 34.dp.toPx(), cy),
                    end = Offset(cx + 34.dp.toPx(), cy),
                    strokeWidth = if (isLevel) 2.5.dp.toPx() else 1.8.dp.toPx()
                )
            }
        }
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
            .background(PanelGlass, RoundedCornerShape(12.dp))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .width(146.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (showRgb) "RGB HIST" else "LUMA",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 10.sp
            )
            if (showFocusScore) {
                val sharpPct = (telemetry.focusSharpnessScore * 100).roundToInt()
                Text(
                    text = if (sharpPct > 45) "FOCO OK" else "FOCO $sharpPct%",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (sharpPct > 45) EmeraldFocus else AmberPro,
                    fontSize = 9.sp
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
        ) {
            val w = size.width
            val h = size.height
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
                        color = Color.White.copy(alpha = 0.78f),
                        topLeft = Offset(idx * stepW, h - barH),
                        size = androidx.compose.ui.geometry.Size((stepW - 1f).coerceAtLeast(1f), barH)
                    )
                }
            }
        }
        if (showZebraAlerts && (telemetry.overexposedPercent > 0.08f || telemetry.underexposedPercent > 0.25f)) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = "Alerta de exposición",
                    tint = if (telemetry.overexposedPercent > 0.08f) CrimsonAlert else AmberPro,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (telemetry.overexposedPercent > 0.08f) "Altas luces quemadas" else "Sombras muy oscuras",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (telemetry.overexposedPercent > 0.08f) CrimsonAlert else AmberPro,
                    fontSize = 9.sp
                )
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawChannelPath(
    bins: FloatArray,
    color: Color,
    w: Float,
    h: Float
) {
    if (bins.isEmpty()) return
    val path = Path()
    val stepW = w / (bins.size - 1).coerceAtLeast(1)
    path.moveTo(0f, h)
    bins.forEachIndexed { idx, v ->
        path.lineTo(idx * stepW, h - v.coerceIn(0f, 1f) * h)
    }
    path.lineTo(w, h)
    drawPath(path = path, color = color, style = Stroke(width = 1.4.dp.toPx()))
}

@Composable
fun FocusReticleOverlay(
    focusPointNormalized: Pair<Float, Float>?,
    isLocked: Boolean,
    containerWidthPx: Float,
    containerHeightPx: Float
) {
    AnimatedVisibility(
        visible = focusPointNormalized != null,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        focusPointNormalized?.let { (nx, ny) ->
            val xPx = (nx * containerWidthPx).roundToInt() - 36
            val yPx = (ny * containerHeightPx).roundToInt() - 36
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.offset { IntOffset(xPx, yPx) }
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .border(
                            width = 1.8.dp,
                            color = if (isLocked) AmberPro else SapphireBlue,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(if (isLocked) AmberPro else SapphireBlue, CircleShape)
                    )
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
                        Text("AE/AF", color = Color.Black, fontSize = 9.sp, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
