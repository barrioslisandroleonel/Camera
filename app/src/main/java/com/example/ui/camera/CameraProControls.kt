package com.example.ui.camera

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.camera_pro.ProCameraInteropHelper
import com.example.domain.model.HardwareCapabilities
import com.example.domain.model.LiveTelemetry
import com.example.domain.model.MeteringMode
import com.example.domain.model.NightProfile
import com.example.domain.model.ProManualSettings
import com.example.domain.model.VideoCodecOption
import com.example.domain.model.VideoQualityOption
import com.example.domain.model.VideoSettingsState
import com.example.domain.model.WhiteBalancePreset
import com.example.ui.theme.AmberPro
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldFocus
import com.example.ui.theme.PanelGlass
import com.example.ui.theme.SapphireBlue
import kotlin.math.roundToInt

private enum class ProParameterTab(val label: String) {
    ISO("ISO"),
    SHUTTER("OBTURACIÓN"),
    FOCUS("ENFOQUE"),
    WB("WB"),
    EV("EV"),
    ADVANCED("PRO+")
}

@Composable
fun ProManualControlDeck(
    pro: ProManualSettings,
    caps: HardwareCapabilities,
    telemetry: LiveTelemetry,
    onUpdatePro: ((ProManualSettings) -> ProManualSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableStateOf(ProParameterTab.ISO) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(PanelGlass, RoundedCornerShape(18.dp))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ProParameterTab.entries.forEach { tab ->
                val active = tab == selectedTab
                val summary = when (tab) {
                    ProParameterTab.ISO -> if (pro.autoIso) "ISO A" else "ISO ${pro.iso}"
                    ProParameterTab.SHUTTER -> if (pro.autoShutter) "S AUTO" else ProCameraInteropHelper.formatShutterSpeed(pro.shutterTimeNs)
                    ProParameterTab.FOCUS -> if (pro.autoFocus) "AF" else "MF"
                    ProParameterTab.WB -> if (pro.whiteBalancePreset == WhiteBalancePreset.CUSTOM) "${pro.kelvinTemp}K" else pro.whiteBalancePreset.label
                    ProParameterTab.EV -> String.format("EV %+.1f", pro.evIndex * caps.evStep)
                    ProParameterTab.ADVANCED -> "PRO+"
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .background(
                            if (active) ElectricViolet.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.06f),
                            RoundedCornerShape(10.dp)
                        )
                        .border(
                            1.dp,
                            if (active) ElectricViolet else Color.Transparent,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { selectedTab = tab }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("pro_tab_${tab.name.lowercase()}")
                ) {
                    Text(tab.label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.68f), fontSize = 9.sp)
                    Text(summary, style = MaterialTheme.typography.labelSmall, color = if (active) SapphireBlue else Color.White, fontSize = 11.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        when (selectedTab) {
            ProParameterTab.ISO -> {
                val range = caps.isoRange
                if (range == null || !caps.supportsManualSensor) {
                    Text(
                        "Este sensor solo expone ISO automático (recomendado: ISO ${telemetry.recommendedIso}).",
                        style = MaterialTheme.typography.bodySmall,
                        color = AmberPro
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Sugerencia luz: ISO ${telemetry.recommendedIso} • Rango real: ${range.lower}–${range.upper}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                        FilterChip(
                            selected = pro.autoIso,
                            onClick = { onUpdatePro { it.copy(autoIso = !it.autoIso) } },
                            label = { Text("Auto") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = ElectricViolet)
                        )
                    }
                    Slider(
                        value = pro.iso.toFloat().coerceIn(range.lower.toFloat(), range.upper.toFloat()),
                        onValueChange = { v -> onUpdatePro { it.copy(autoIso = false, iso = v.roundToInt()) } },
                        valueRange = range.lower.toFloat()..range.upper.toFloat(),
                        colors = SliderDefaults.colors(thumbColor = SapphireBlue, activeTrackColor = ElectricViolet)
                    )
                }
            }

            ProParameterTab.SHUTTER -> {
                val speeds = caps.supportedShutterSpeedsNs
                if (speeds.isEmpty() || !caps.supportsManualSensor) {
                    Text(
                        "Control manual de obturador no expuesto por el hardware de este dispositivo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AmberPro
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Velocidades reales del sensor (${speeds.first().first} .. ${speeds.last().first})",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                        FilterChip(
                            selected = pro.autoShutter,
                            onClick = { onUpdatePro { it.copy(autoShutter = !it.autoShutter) } },
                            label = { Text("Auto") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = ElectricViolet)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        speeds.forEach { (label, ns) ->
                            val selected = !pro.autoShutter && pro.shutterTimeNs == ns
                            FilterChip(
                                selected = selected,
                                onClick = { onUpdatePro { it.copy(autoShutter = false, shutterTimeNs = ns) } },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                    }
                }
            }

            ProParameterTab.FOCUS -> {
                if (!caps.supportsManualFocus) {
                    Text("Enfoque manual por distancia no disponible en este sensor; usa toque para enfocar.", style = MaterialTheme.typography.bodySmall, color = AmberPro)
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val distLabel = if (pro.focusDistance <= 0.05f) "Infinito (∞)" else String.format("%.2f m", 1f / pro.focusDistance)
                        Text("Distancia est.: $distLabel", style = MaterialTheme.typography.labelSmall, color = Color.White)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = pro.autoFocus,
                                onClick = { onUpdatePro { it.copy(autoFocus = !it.autoFocus) } },
                                label = { Text("AF") }
                            )
                            FilterChip(
                                selected = pro.focusPeakingEnabled,
                                onClick = { onUpdatePro { it.copy(focusPeakingEnabled = !it.focusPeakingEnabled) } },
                                label = { Text("Peaking") }
                            )
                        }
                    }
                    Slider(
                        value = pro.focusDistance.coerceIn(0f, caps.minFocusDistance),
                        onValueChange = { d -> onUpdatePro { it.copy(autoFocus = false, focusDistance = d) } },
                        valueRange = 0f..caps.minFocusDistance.coerceAtLeast(0.1f)
                    )
                }
            }

            ProParameterTab.WB -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WhiteBalancePreset.entries.forEach { preset ->
                        FilterChip(
                            selected = pro.whiteBalancePreset == preset,
                            onClick = { onUpdatePro { it.copy(whiteBalancePreset = preset) } },
                            label = { Text(preset.label, fontSize = 11.sp) }
                        )
                    }
                }
                if (pro.whiteBalancePreset == WhiteBalancePreset.CUSTOM) {
                    Text("Temperatura: ${pro.kelvinTemp}K • Matiz: ${pro.wbTint}", style = MaterialTheme.typography.labelSmall, color = Color.White)
                    Slider(
                        value = pro.kelvinTemp.toFloat(),
                        onValueChange = { k -> onUpdatePro { it.copy(kelvinTemp = k.roundToInt()) } },
                        valueRange = 2500f..8500f
                    )
                }
            }

            ProParameterTab.EV -> {
                val minEv = caps.evRange.lower
                val maxEv = caps.evRange.upper
                if (minEv >= maxEv) {
                    Text("Compensación EV no expuesta por este hardware.", style = MaterialTheme.typography.bodySmall, color = AmberPro)
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(String.format("Compensación EV: %+.2f", pro.evIndex * caps.evStep), style = MaterialTheme.typography.labelSmall, color = Color.White)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MeteringMode.entries.forEach { m ->
                                FilterChip(
                                    selected = pro.meteringMode == m,
                                    onClick = { onUpdatePro { it.copy(meteringMode = m) } },
                                    label = { Text(m.label, fontSize = 10.sp) }
                                )
                            }
                        }
                    }
                    Slider(
                        value = pro.evIndex.toFloat(),
                        onValueChange = { ev -> onUpdatePro { it.copy(evIndex = ev.roundToInt()) } },
                        valueRange = minEv.toFloat()..maxEv.toFloat()
                    )
                }
            }

            ProParameterTab.ADVANCED -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (caps.supportsAeLock) {
                        FilterChip(selected = pro.aeLocked, onClick = { onUpdatePro { it.copy(aeLocked = !it.aeLocked) } }, label = { Text("Bloqueo AE") })
                    }
                    if (caps.supportsAwbLock) {
                        FilterChip(selected = pro.awbLocked, onClick = { onUpdatePro { it.copy(awbLocked = !it.awbLocked) } }, label = { Text("Bloqueo WB") })
                    }
                    FilterChip(selected = pro.zebrasEnabled, onClick = { onUpdatePro { it.copy(zebrasEnabled = !it.zebrasEnabled) } }, label = { Text("Cebras") })
                    FilterChip(selected = pro.rgbHistogramEnabled, onClick = { onUpdatePro { it.copy(rgbHistogramEnabled = !it.rgbHistogramEnabled) } }, label = { Text("Hist. RGB") })
                    FilterChip(selected = pro.bracketingEnabled, onClick = { onUpdatePro { it.copy(bracketingEnabled = !it.bracketingEnabled, intervalometerEnabled = false) } }, label = { Text("Bracketing EV") })
                    FilterChip(selected = pro.intervalometerEnabled, onClick = { onUpdatePro { it.copy(intervalometerEnabled = !it.intervalometerEnabled, bracketingEnabled = false) } }, label = { Text("Intervalómetro") })
                }
                if (caps.availableApertures.size > 1) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Apertura variable:", style = MaterialTheme.typography.labelSmall, color = Color.White)
                        caps.availableApertures.forEach { ap ->
                            FilterChip(
                                selected = pro.selectedAperture == ap,
                                onClick = { onUpdatePro { it.copy(selectedAperture = ap) } },
                                label = { Text("f/$ap") }
                            )
                        }
                    }
                } else {
                    val fixedAp = caps.availableApertures.firstOrNull()
                    if (fixedAp != null) {
                        Text("Apertura física fija del lente: f/$fixedAp (RAW DNG: ${if (caps.supportsRawDng) "Compatible" else "No soportado"})", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                    }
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
            .background(PanelGlass, RoundedCornerShape(16.dp))
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (supportsHardwareNight) "Extensión Nocturna HW + Fusión" else "Fusión Computacional Nocturna",
                style = MaterialTheme.typography.labelSmall,
                color = SapphireBlue
            )
            Text(
                text = if (stabilityScore > 0.85f) "Estable (${(stabilityScore * 100).roundToInt()}%)" else "Mantén firme el teléfono",
                style = MaterialTheme.typography.labelSmall,
                color = if (stabilityScore > 0.85f) EmeraldFocus else AmberPro
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            NightProfile.entries.forEach { profile ->
                FilterChip(
                    selected = selectedProfile == profile,
                    onClick = { onSelectProfile(profile) },
                    label = { Text(profile.label, fontSize = 11.sp) }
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
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(PanelGlass, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Bokeh ${(bokeh * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.width(88.dp))
            Slider(value = bokeh, onValueChange = { onUpdate(it, faceLight, skinSmooth) }, modifier = Modifier.weight(1f))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Luz facial ${(faceLight * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.width(88.dp))
            Slider(value = faceLight, onValueChange = { onUpdate(bokeh, it, skinSmooth) }, modifier = Modifier.weight(1f))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Suavizado ${(skinSmooth * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.width(88.dp))
            Slider(value = skinSmooth, onValueChange = { onUpdate(bokeh, faceLight, it) }, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun VideoControlSubPanel(
    video: VideoSettingsState,
    caps: HardwareCapabilities,
    hasAudioPermission: Boolean,
    onRequestAudio: () -> Unit,
    onUpdateVideo: ((VideoSettingsState) -> VideoSettingsState, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(PanelGlass, RoundedCornerShape(16.dp))
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val qualities = caps.supportedVideoQualities.ifEmpty { listOf(VideoQualityOption.FHD, VideoQualityOption.HD) }
            qualities.forEach { q ->
                FilterChip(
                    selected = video.quality == q,
                    onClick = { onUpdateVideo({ it.copy(quality = q) }, true) },
                    label = { Text(q.label, fontSize = 11.sp) }
                )
            }
            val fpsList = caps.supportedHighSpeedFps.ifEmpty { listOf(24, 30) }
            fpsList.forEach { fps ->
                FilterChip(
                    selected = video.fps == fps && !video.isSlowMotion,
                    onClick = { onUpdateVideo({ it.copy(fps = fps, isSlowMotion = (fps == 120)) }, fps == 120 || video.isSlowMotion) },
                    label = { Text("${fps}fps", fontSize = 11.sp) }
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = video.stabilizationEnabled,
                onClick = { onUpdateVideo({ it.copy(stabilizationEnabled = !it.stabilizationEnabled) }, false) },
                enabled = caps.supportsVideoStabilization,
                label = { Text(if (caps.supportsVideoStabilization) "Estabilización" else "Estab. N/D", fontSize = 11.sp) }
            )
            FilterChip(
                selected = video.audioEnabled && hasAudioPermission,
                onClick = {
                    if (!hasAudioPermission) onRequestAudio()
                    else onUpdateVideo({ it.copy(audioEnabled = !it.audioEnabled) }, false)
                },
                label = { Text(if (video.audioEnabled && hasAudioPermission) "Mic: Activo" else "Activar Mic", fontSize = 11.sp) }
            )
            VideoCodecOption.entries.forEach { codec ->
                FilterChip(
                    selected = video.codec == codec,
                    onClick = { onUpdateVideo({ it.copy(codec = codec) }, false) },
                    label = { Text(codec.label, fontSize = 11.sp) }
                )
            }
        }
    }
}
