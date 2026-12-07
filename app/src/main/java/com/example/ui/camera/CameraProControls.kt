package com.example.ui.camera

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Exposure
import androidx.compose.material.icons.filled.Grain
import androidx.compose.material.icons.filled.Iso
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.ShutterSpeed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.camera_pro.ProCameraInteropHelper
import com.example.domain.model.CameraLensInfo
import com.example.domain.model.HardwareCapabilities
import com.example.domain.model.LiveTelemetry
import com.example.domain.model.MeteringMode
import com.example.domain.model.NightProfile
import com.example.domain.model.ProManualSettings
import com.example.domain.model.VideoQualityOption
import com.example.domain.model.VideoSettingsState
import com.example.domain.model.WhiteBalancePreset
import com.example.ui.common.ProHardwarePill
import com.example.ui.common.ProPrecisionStepper
import com.example.ui.common.ProScoreGaugeBar
import com.example.ui.common.ProTactileSlider
import com.example.ui.common.ProTelemetryPill
import com.example.ui.theme.AmberPro
import com.example.ui.theme.AnodizedButtonBg
import com.example.ui.theme.BezelHairline
import com.example.ui.theme.CinemaRecRed
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldFocus
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PanelGlassStrong
import com.example.ui.theme.SapphireBlue
import com.example.ui.theme.luminaGlassSurface
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class ProParameterTab(val label: String) {
    EXPOSURE("Exposición"),
    FOCUS("Enfoque"),
    COLOR("Color"),
    METERING("Medición"),
    OPTICS("Óptica")
}

@Composable
fun ProManualControlDeck(
    pro: ProManualSettings,
    caps: HardwareCapabilities,
    telemetry: LiveTelemetry,
    selectedTab: ProParameterTab,
    onSelectTab: (ProParameterTab) -> Unit,
    onUpdatePro: ((ProManualSettings) -> ProManualSettings) -> Unit,
    onResetAuto: () -> Unit = {},
    availableLenses: List<CameraLensInfo> = emptyList(),
    selectedLens: CameraLensInfo? = null,
    zoomRatio: Float = 1f,
    onSelectLens: (CameraLensInfo) -> Unit = {},
    onClose: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val hasAnyOverride = !pro.autoIso || !pro.autoShutter || !pro.autoFocus ||
        pro.whiteBalancePreset != WhiteBalancePreset.AUTO || pro.evIndex != 0 ||
        pro.aeLocked || pro.awbLocked || pro.focusMagnifyEnabled
    Column(
        modifier = modifier
            .fillMaxWidth()
            .luminaGlassSurface(shape = RoundedCornerShape(22.dp), strong = true)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        // iOS Sheet Drag Handle + Quick Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(onClose) {
                    var dragY = 0f
                    detectVerticalDragGestures(
                        onDragStart = { dragY = 0f },
                        onVerticalDrag = { _, delta -> dragY += delta },
                        onDragEnd = {
                            if (dragY > 45f) onClose()
                        }
                    )
                }
                .padding(bottom = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.28f))
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Controles Pro",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (hasAnyOverride) {
                        Text(
                            text = "Auto",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = EmeraldFocus,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(EmeraldFocus.copy(alpha = 0.16f))
                                .clickable { onResetAuto() }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(28.dp)
                            .background(Color.White.copy(alpha = 0.10f), CircleShape)
                            .testTag("pro_drawer_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "Cerrar controles Pro",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 5-Category iOS Pill Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ProParameterTab.entries.forEach { tab ->
                val active = tab == selectedTab
                val isManualModified = when (tab) {
                    ProParameterTab.EXPOSURE -> !pro.autoIso || !pro.autoShutter || pro.evIndex != 0
                    ProParameterTab.FOCUS -> !pro.autoFocus || pro.focusPeakingEnabled || pro.focusMagnifyEnabled
                    ProParameterTab.COLOR -> pro.whiteBalancePreset != WhiteBalancePreset.AUTO || pro.wbTint != 0
                    ProParameterTab.METERING -> pro.aeLocked || pro.awbLocked || pro.histogramEnabled || pro.zebrasEnabled || pro.bracketingEnabled || pro.intervalometerEnabled || pro.meteringMode != MeteringMode.MATRIX
                    ProParameterTab.OPTICS -> pro.selectedAperture != null || abs(zoomRatio - 1f) > 0.1f
                }
                val summary = when (tab) {
                    ProParameterTab.EXPOSURE -> when {
                        !pro.autoIso -> "ISO ${pro.iso}"
                        !pro.autoShutter -> ProCameraInteropHelper.formatShutterSpeed(pro.shutterTimeNs)
                        pro.evIndex != 0 -> String.format(Locale.US, "%+.1f EV", pro.evIndex * caps.evStep)
                        else -> "Auto"
                    }
                    ProParameterTab.FOCUS -> if (pro.autoFocus) "AF" else "Manual"
                    ProParameterTab.COLOR -> if (pro.whiteBalancePreset == WhiteBalancePreset.CUSTOM) "${pro.kelvinTemp}K" else pro.whiteBalancePreset.label
                    ProParameterTab.METERING -> if (pro.bracketingEnabled) "Bracketing" else if (pro.intervalometerEnabled) "Intervalo" else pro.meteringMode.label
                    ProParameterTab.OPTICS -> selectedLens?.label ?: String.format(Locale.US, "%.1f×", zoomRatio)
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (active) SapphireBlue.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.07f)
                        )
                        .border(
                            width = if (active) 0.9.dp else 0.55.dp,
                            color = when {
                                active -> SapphireBlue.copy(alpha = 0.85f)
                                isManualModified -> AmberPro.copy(alpha = 0.55f)
                                else -> Color.White.copy(alpha = 0.12f)
                            },
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable { onSelectTab(tab) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("pro_tab_${tab.name.lowercase()}")
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = if (active) Color.White else Color.White.copy(alpha = 0.68f),
                        fontSize = 10.sp
                    )
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = when {
                            active -> SapphireBlue
                            isManualModified -> AmberPro
                            else -> Color.White.copy(alpha = 0.9f)
                        },
                        fontSize = 11.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        when (selectedTab) {
            ProParameterTab.EXPOSURE -> {
                val range = caps.isoRange
                if (range == null || !caps.supportsManualSensor) {
                    Text(
                        "Sensor en modo automático • Sugerencia luz actual: ISO ${telemetry.recommendedIso}",
                        style = MaterialTheme.typography.bodySmall,
                        color = AmberPro
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ProTelemetryPill(
                            label = "SUGERIDO",
                            value = "ISO ${telemetry.recommendedIso}",
                            dotColor = EmeraldFocus,
                            accentColor = Color.White
                        )
                        ProHardwarePill(
                            label = if (pro.autoIso) "ISO AUTO" else "ISO MANUAL",
                            selected = !pro.autoIso,
                            onClick = { onUpdatePro { it.copy(autoIso = !it.autoIso) } },
                            icon = Icons.Default.Iso,
                            accentColor = AmberPro,
                            onDarkCanvas = true
                        )
                        ProHardwarePill(
                            label = if (pro.autoShutter) "OBT. AUTO" else "OBT. MANUAL",
                            selected = !pro.autoShutter,
                            onClick = { onUpdatePro { it.copy(autoShutter = !it.autoShutter) } },
                            icon = Icons.Default.ShutterSpeed,
                            accentColor = AmberPro,
                            onDarkCanvas = true
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    ProTactileSlider(
                        label = "Sensibilidad ISO (${range.lower}–${range.upper})",
                        value = pro.iso.toFloat().coerceIn(range.lower.toFloat(), range.upper.toFloat()),
                        valueRange = range.lower.toFloat()..range.upper.toFloat(),
                        neutralValue = null,
                        valueFormatter = { "ISO ${it.roundToInt()}" },
                        accentColor = if (pro.autoIso) SapphireBlue else AmberPro,
                        onValueChange = { v -> onUpdatePro { it.copy(autoIso = false, iso = v.roundToInt()) } }
                    )
                    val speeds = caps.supportedShutterSpeedsNs
                    if (speeds.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            speeds.forEach { (label, ns) ->
                                val selected = !pro.autoShutter && pro.shutterTimeNs == ns
                                ProHardwarePill(
                                    label = label,
                                    selected = selected,
                                    onClick = { onUpdatePro { it.copy(autoShutter = false, shutterTimeNs = ns) } },
                                    accentColor = AmberPro,
                                    onDarkCanvas = true
                                )
                            }
                        }
                    }
                }
                val minEv = caps.evRange.lower
                val maxEv = caps.evRange.upper
                if (minEv < maxEv) {
                    Spacer(modifier = Modifier.height(4.dp))
                    ProTactileSlider(
                        label = "Compensación de Exposición (EV)",
                        value = pro.evIndex.toFloat(),
                        valueRange = minEv.toFloat()..maxEv.toFloat(),
                        neutralValue = 0f,
                        valueFormatter = { String.format(Locale.US, "%+.2f EV", it * caps.evStep) },
                        accentColor = AmberPro,
                        onValueChange = { ev -> onUpdatePro { it.copy(evIndex = ev.roundToInt()) } }
                    )
                }
            }

            ProParameterTab.FOCUS -> {
                if (!caps.supportsManualFocus) {
                    Text("Enfoque manual por distancia no disponible en este sensor; usa toque en el visor para enfocar.", style = MaterialTheme.typography.bodySmall, color = AmberPro)
                } else {
                    val distLabel = if (pro.focusDistance <= 0.05f) "Infinito (∞)" else String.format(Locale.US, "%.2f m", 1f / pro.focusDistance)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ProHardwarePill(
                                label = if (pro.autoFocus) "AF-S/C" else "MANUAL MF",
                                selected = !pro.autoFocus,
                                onClick = { onUpdatePro { it.copy(autoFocus = !it.autoFocus) } },
                                icon = Icons.Default.CenterFocusStrong,
                                accentColor = AmberPro,
                                onDarkCanvas = true
                            )
                            ProHardwarePill(
                                label = "PEAKING",
                                selected = pro.focusPeakingEnabled,
                                onClick = { onUpdatePro { it.copy(focusPeakingEnabled = !it.focusPeakingEnabled) } },
                                accentColor = SapphireBlue,
                                onDarkCanvas = true
                            )
                            ProHardwarePill(
                                label = "LUPA 2x",
                                selected = pro.focusMagnifyEnabled,
                                onClick = { onUpdatePro { it.copy(focusMagnifyEnabled = !it.focusMagnifyEnabled) } },
                                accentColor = ElectricViolet,
                                onDarkCanvas = true
                            )
                        }
                        ProTelemetryPill(label = "DIST", value = distLabel, accentColor = SapphireBlue)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    ProTactileSlider(
                        label = "Plano Focal (∞  ↔  Macro)",
                        value = pro.focusDistance.coerceIn(0f, caps.minFocusDistance.coerceAtLeast(0.1f)),
                        valueRange = 0f..caps.minFocusDistance.coerceAtLeast(0.1f),
                        neutralValue = 0f,
                        valueFormatter = { d -> if (d <= 0.05f) "∞" else String.format(Locale.US, "%.2fm", 1f / d) },
                        accentColor = SapphireBlue,
                        onValueChange = { d -> onUpdatePro { it.copy(autoFocus = false, focusDistance = d) } }
                    )
                }
            }

            ProParameterTab.COLOR -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WhiteBalancePreset.entries.forEach { preset ->
                        ProHardwarePill(
                            label = preset.label,
                            selected = pro.whiteBalancePreset == preset,
                            onClick = { onUpdatePro { it.copy(whiteBalancePreset = preset) } },
                            icon = if (preset == WhiteBalancePreset.DAYLIGHT || preset == WhiteBalancePreset.AUTO) Icons.Default.WbSunny else null,
                            accentColor = AmberPro,
                            onDarkCanvas = true
                        )
                    }
                }
                if (pro.whiteBalancePreset == WhiteBalancePreset.CUSTOM) {
                    Spacer(modifier = Modifier.height(6.dp))
                    ProTactileSlider(
                        label = "Temperatura Kelvin",
                        value = pro.kelvinTemp.toFloat(),
                        valueRange = 2500f..8500f,
                        neutralValue = 5500f,
                        valueFormatter = { "${it.roundToInt()}K" },
                        accentColor = AmberPro,
                        trackGradient = listOf(Color(0xFF60A5FA), Color(0xFFF8FAFC), Color(0xFFF59E0B), Color(0xFFEA580C)),
                        onValueChange = { k -> onUpdatePro { it.copy(kelvinTemp = k.roundToInt()) } }
                    )
                    ProTactileSlider(
                        label = "Matiz WB (Verde ↔ Magenta)",
                        value = pro.wbTint.toFloat(),
                        valueRange = -50f..50f,
                        neutralValue = 0f,
                        valueFormatter = { "${it.roundToInt()}" },
                        accentColor = ElectricViolet,
                        trackGradient = listOf(Color(0xFF10B981), Color(0xFFF8FAFC), Color(0xFFEC4899)),
                        onValueChange = { t -> onUpdatePro { it.copy(wbTint = t.roundToInt()) } }
                    )
                } else {
                    Spacer(modifier = Modifier.height(6.dp))
                    ProTactileSlider(
                        label = "Ajuste Matiz WB (Verde ↔ Magenta)",
                        value = pro.wbTint.toFloat(),
                        valueRange = -50f..50f,
                        neutralValue = 0f,
                        valueFormatter = { "${it.roundToInt()}" },
                        accentColor = ElectricViolet,
                        trackGradient = listOf(Color(0xFF10B981), Color(0xFFF8FAFC), Color(0xFFEC4899)),
                        onValueChange = { t ->
                            onUpdatePro { it.copy(whiteBalancePreset = WhiteBalancePreset.CUSTOM, wbTint = t.roundToInt()) }
                        }
                    )
                }
            }

            ProParameterTab.METERING -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Medición AE:", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp)
                    MeteringMode.entries.forEach { m ->
                        ProHardwarePill(
                            label = m.label,
                            selected = pro.meteringMode == m,
                            onClick = { onUpdatePro { it.copy(meteringMode = m) } },
                            accentColor = SapphireBlue,
                            onDarkCanvas = true
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    if (caps.supportsAeLock) {
                        ProHardwarePill(
                            label = "AE LOCK",
                            selected = pro.aeLocked,
                            onClick = { onUpdatePro { it.copy(aeLocked = !it.aeLocked) } },
                            icon = Icons.Default.Lock,
                            accentColor = AmberPro,
                            onDarkCanvas = true
                        )
                    }
                    if (caps.supportsAwbLock) {
                        ProHardwarePill(
                            label = "WB LOCK",
                            selected = pro.awbLocked,
                            onClick = { onUpdatePro { it.copy(awbLocked = !it.awbLocked) } },
                            icon = Icons.Default.Lock,
                            accentColor = AmberPro,
                            onDarkCanvas = true
                        )
                    }
                    ProHardwarePill(
                        label = "Histograma",
                        selected = pro.histogramEnabled,
                        onClick = { onUpdatePro { it.copy(histogramEnabled = !it.histogramEnabled) } },
                        accentColor = EmeraldFocus,
                        onDarkCanvas = true
                    )
                    ProHardwarePill(
                        label = "Hist. RGB",
                        selected = pro.rgbHistogramEnabled,
                        onClick = { onUpdatePro { it.copy(histogramEnabled = true, rgbHistogramEnabled = !it.rgbHistogramEnabled) } },
                        accentColor = SapphireBlue,
                        onDarkCanvas = true
                    )
                    ProHardwarePill(
                        label = "Cebras",
                        selected = pro.zebrasEnabled,
                        onClick = { onUpdatePro { it.copy(zebrasEnabled = !it.zebrasEnabled) } },
                        accentColor = CinemaRecRed,
                        onDarkCanvas = true
                    )
                    ProHardwarePill(
                        label = "Bracketing EV",
                        selected = pro.bracketingEnabled,
                        onClick = { onUpdatePro { it.copy(bracketingEnabled = !it.bracketingEnabled, intervalometerEnabled = false) } },
                        icon = Icons.Default.Exposure,
                        accentColor = ElectricViolet,
                        onDarkCanvas = true
                    )
                    ProHardwarePill(
                        label = "Intervalómetro",
                        selected = pro.intervalometerEnabled,
                        onClick = { onUpdatePro { it.copy(intervalometerEnabled = !it.intervalometerEnabled, bracketingEnabled = false) } },
                        icon = Icons.Default.Tune,
                        accentColor = EmeraldFocus,
                        onDarkCanvas = true
                    )
                }

                if (pro.bracketingEnabled) {
                    Spacer(modifier = Modifier.height(8.dp))
                    ProPrecisionStepper(
                        label = "Paso Bracketing (3 tomas)",
                        valueText = "±${pro.bracketingStepEv} pasos EV",
                        onDecrement = { onUpdatePro { it.copy(bracketingStepEv = (it.bracketingStepEv - 1).coerceAtLeast(1)) } },
                        onIncrement = { onUpdatePro { it.copy(bracketingStepEv = (it.bracketingStepEv + 1).coerceAtMost(4)) } },
                        canDecrement = pro.bracketingStepEv > 1,
                        canIncrement = pro.bracketingStepEv < 4,
                        accentColor = ElectricViolet
                    )
                }

                if (pro.intervalometerEnabled) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ProPrecisionStepper(
                            label = "Tomas",
                            valueText = "${pro.intervalShotCount}x",
                            onDecrement = { onUpdatePro { it.copy(intervalShotCount = (it.intervalShotCount - 1).coerceAtLeast(2)) } },
                            onIncrement = { onUpdatePro { it.copy(intervalShotCount = (it.intervalShotCount + 1).coerceAtMost(10)) } },
                            canDecrement = pro.intervalShotCount > 2,
                            canIncrement = pro.intervalShotCount < 10,
                            accentColor = EmeraldFocus
                        )
                        ProPrecisionStepper(
                            label = "Intervalo",
                            valueText = "${pro.intervalSeconds}s",
                            onDecrement = { onUpdatePro { it.copy(intervalSeconds = (it.intervalSeconds - 1).coerceAtLeast(1)) } },
                            onIncrement = { onUpdatePro { it.copy(intervalSeconds = (it.intervalSeconds + 1).coerceAtMost(15)) } },
                            canDecrement = pro.intervalSeconds > 1,
                            canIncrement = pro.intervalSeconds < 15,
                            accentColor = SapphireBlue
                        )
                    }
                }
            }

            ProParameterTab.OPTICS -> {
                if (availableLenses.isNotEmpty()) {
                    Text(
                        "Lentes físicas disponibles",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availableLenses.forEach { lens ->
                            val isSel = selectedLens?.cameraId == lens.cameraId
                            ProHardwarePill(
                                label = "${lens.label} (${lens.focalLengthMm.roundToInt()}mm)",
                                badgeText = "f/${lens.aperture}",
                                selected = isSel,
                                onClick = { onSelectLens(lens) },
                                accentColor = SapphireBlue,
                                onDarkCanvas = true
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                if (caps.availableApertures.size > 1) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Diafragma físico:", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                        caps.availableApertures.forEach { ap ->
                            ProHardwarePill(
                                label = "f/$ap",
                                selected = pro.selectedAperture == ap,
                                onClick = { onUpdatePro { it.copy(selectedAperture = ap) } },
                                accentColor = AmberPro,
                                onDarkCanvas = true
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    caps.availableApertures.firstOrNull()?.let { fixedAp ->
                        ProTelemetryPill(label = "DIAFRAGMA", value = "f/$fixedAp", accentColor = Color.White)
                    }
                    ProTelemetryPill(
                        label = "ZOOM",
                        value = String.format(Locale.US, "%.1f× (máx %.1f×)", zoomRatio, caps.maxZoomRatio),
                        accentColor = SapphireBlue
                    )
                    ProTelemetryPill(
                        label = "RAW DNG",
                        value = if (caps.supportsRawDng) "DISPONIBLE" else "NO SOPORTADO",
                        accentColor = if (caps.supportsRawDng) EmeraldFocus else AmberPro
                    )
                }
            }
        }
    }
}

@Composable
fun NightModeSubPanel(
    selectedProfile: NightProfile,
    stabilityScore: Float,
    supportsHardwareNight: Boolean,
    onSelectProfile: (NightProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .luminaGlassSurface(shape = RoundedCornerShape(20.dp), strong = true)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ProTelemetryPill(
                label = if (supportsHardwareNight) "HW NIGHT" else "FUSIÓN MULTI-FRAME",
                value = "${selectedProfile.frameCount} TOMAS",
                dotColor = SapphireBlue,
                accentColor = SapphireBlue
            )
            ProTelemetryPill(
                label = "PULSO",
                value = if (stabilityScore > 0.85f) "ESTABLE ${(stabilityScore * 100).roundToInt()}%" else "SUJETA FIRME",
                dotColor = if (stabilityScore > 0.85f) EmeraldFocus else AmberPro,
                accentColor = if (stabilityScore > 0.85f) EmeraldFocus else AmberPro
            )
        }
        ProScoreGaugeBar(
            label = "Estabilidad giroscopio",
            scoreText = "${(stabilityScore * 100).roundToInt()}%",
            fraction = stabilityScore,
            accentColor = if (stabilityScore > 0.85f) EmeraldFocus else AmberPro
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            NightProfile.entries.forEach { profile ->
                ProHardwarePill(
                    label = profile.label,
                    badgeText = "${profile.frameCount}F",
                    selected = selectedProfile == profile,
                    onClick = { onSelectProfile(profile) },
                    icon = Icons.Default.NightsStay,
                    accentColor = SapphireBlue,
                    onDarkCanvas = true
                )
            }
        }
    }
}

@Composable
fun PortraitControlSubPanel(
    bokeh: Float,
    faceLight: Float,
    skinSmooth: Float,
    onUpdate: (Float, Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val simulatedFStop = 16f - (bokeh.coerceIn(0f, 1f) * 14.6f)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .luminaGlassSurface(shape = RoundedCornerShape(20.dp), strong = true)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Retrato",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White
            )
            ProTelemetryPill(
                label = "DIAFRAGMA",
                value = String.format(Locale.US, "f/%.1f", simulatedFStop),
                accentColor = AmberPro
            )
        }
        ProTactileSlider(
            label = "Profundidad Bokeh",
            value = bokeh,
            valueRange = 0f..1f,
            neutralValue = 0.55f,
            valueFormatter = { "f/${String.format(Locale.US, "%.1f", 16f - it * 14.6f)}" },
            accentColor = AmberPro,
            onValueChange = { onUpdate(it, faceLight, skinSmooth) }
        )
        ProTactileSlider(
            label = "Iluminación Facial Studio",
            value = faceLight,
            valueRange = 0f..1f,
            neutralValue = 0f,
            valueFormatter = { "${(it * 100).roundToInt()}%" },
            accentColor = SapphireBlue,
            onValueChange = { onUpdate(bokeh, it, skinSmooth) }
        )
        ProTactileSlider(
            label = "Suavizado Natural de Piel",
            value = skinSmooth,
            valueRange = 0f..1f,
            neutralValue = 0f,
            valueFormatter = { "${(it * 100).roundToInt()}%" },
            accentColor = ElectricViolet,
            onValueChange = { onUpdate(bokeh, faceLight, it) }
        )
    }
}

@Composable
fun VideoControlSubPanel(
    video: VideoSettingsState,
    caps: HardwareCapabilities,
    hasAudioPermission: Boolean,
    audioAmplitude: Double,
    isRecording: Boolean,
    onRequestAudio: () -> Unit,
    onUpdateVideo: ((VideoSettingsState) -> VideoSettingsState, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .luminaGlassSurface(shape = RoundedCornerShape(20.dp), strong = true)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (video.isTimeLapse) {
                    "Time-Lapse · ${video.timeLapseIntervalSec}s"
                } else {
                    "${video.quality.label} · ${video.fps} fps · ${video.bitrateMbps} Mbps"
                },
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (isRecording) CinemaRecRed else Color.White
            )
            LiveAudioVuMeter(
                amplitude = audioAmplitude,
                audioEnabled = !video.isTimeLapse && video.audioEnabled && hasAudioPermission
            )
        }
        Text(
            text = "Resolución y frecuencia",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.72f),
            fontSize = 11.sp
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val qualities = caps.supportedVideoQualities.ifEmpty {
                listOf(VideoQualityOption.UHD, VideoQualityOption.FHD, VideoQualityOption.HD, VideoQualityOption.SD)
            }
            qualities.forEach { q ->
                ProHardwarePill(
                    label = q.label,
                    badgeText = "${q.suggestedBitrateMbps}M",
                    selected = video.quality == q && !video.isTimeLapse,
                    onClick = {
                        onUpdateVideo(
                            { it.copy(quality = q, bitrateMbps = q.suggestedBitrateMbps, isTimeLapse = false) },
                            true
                        )
                    },
                    icon = Icons.Default.Videocam,
                    accentColor = CinemaRecRed,
                    onDarkCanvas = true
                )
            }
            val fpsList = caps.supportedHighSpeedFps.ifEmpty { listOf(24, 30) }
            fpsList.forEach { fps ->
                ProHardwarePill(
                    label = if (fps == 120) "120fps SLOW" else "${fps}fps",
                    selected = !video.isTimeLapse && video.fps == fps && (!video.isSlowMotion || fps == 120),
                    onClick = { onUpdateVideo({ it.copy(fps = fps, isSlowMotion = (fps == 120), isTimeLapse = false) }, true) },
                    accentColor = AmberPro,
                    onDarkCanvas = true
                )
            }
            ProHardwarePill(
                label = "Time-Lapse",
                selected = video.isTimeLapse,
                onClick = { onUpdateVideo({ it.copy(isTimeLapse = !it.isTimeLapse, isSlowMotion = false) }, true) },
                accentColor = SapphireBlue,
                onDarkCanvas = true
            )
        }
        if (video.isTimeLapse) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Intervalo:", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.72f), fontSize = 10.sp)
                listOf(1, 2, 5, 10).forEach { sec ->
                    ProHardwarePill(
                        label = "${sec}s",
                        selected = video.timeLapseIntervalSec == sec,
                        onClick = { onUpdateVideo({ it.copy(timeLapseIntervalSec = sec) }, false) },
                        accentColor = AmberPro,
                        onDarkCanvas = true
                    )
                }
            }
        }
        Text(
            text = "Bitrate, estabilización y audio",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.72f),
            fontSize = 11.sp
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ProHardwarePill(
                label = if (caps.supportsVideoStabilization) "EIS/OIS Estab." else "Estab. N/D",
                selected = video.stabilizationEnabled,
                onClick = { onUpdateVideo({ it.copy(stabilizationEnabled = !it.stabilizationEnabled) }, true) },
                enabled = caps.supportsVideoStabilization,
                icon = Icons.Default.Grain,
                accentColor = SapphireBlue,
                onDarkCanvas = true
            )
            ProHardwarePill(
                label = if (video.audioEnabled && hasAudioPermission) "Mic: Activo" else "Activar Mic",
                selected = video.audioEnabled && hasAudioPermission,
                onClick = {
                    if (!hasAudioPermission) onRequestAudio()
                    else onUpdateVideo({ it.copy(audioEnabled = !it.audioEnabled) }, false)
                },
                icon = if (video.audioEnabled && hasAudioPermission) Icons.Default.Mic else Icons.Default.MicOff,
                accentColor = EmeraldFocus,
                onDarkCanvas = true
            )
            val compatibleBitrates = when (video.quality) {
                VideoQualityOption.SD -> listOf(2 to "2M Eco", 4 to "4M Baja", 8 to "8M Alta")
                VideoQualityOption.HD -> listOf(4 to "4M Baja", 10 to "10M Estándar", 16 to "16M Alta")
                VideoQualityOption.FHD -> listOf(10 to "10M Estándar", 24 to "24M Alta", 35 to "35M Pro")
                VideoQualityOption.UHD -> listOf(24 to "24M Ligera", 45 to "45M Estándar", 65 to "65M Máx")
            }
            compatibleBitrates.forEach { (mbps, lbl) ->
                ProHardwarePill(
                    label = lbl,
                    selected = video.bitrateMbps == mbps,
                    onClick = { onUpdateVideo({ it.copy(bitrateMbps = mbps) }, true) },
                    accentColor = AmberPro,
                    onDarkCanvas = true
                )
            }
            ProTelemetryPill(
                label = "CONTENEDOR",
                value = "MP4 HW",
                accentColor = SapphireBlue
            )
        }
    }
}
