package com.example.ui.settings

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.MemoryOptimizer
import com.example.core.OutputImageFormat
import com.example.domain.model.UserCameraProfile
import com.example.gallery.GalleryAndSettingsViewModel
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.SapphireBlue
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    viewModel: GalleryAndSettingsViewModel,
    currentModeName: String,
    currentAspectName: String,
    currentFilterId: String?,
    onApplyProfile: (UserCameraProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val storage by viewModel.storageStatus.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val aiHistory by viewModel.aiHistory.collectAsStateWithLifecycle()
    val tempMsg by viewModel.tempClearedMessage.collectAsStateWithLifecycle()
    val deviceProfile = remember { MemoryOptimizer.inspectDeviceProfile(context) }

    var newProfileName by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Ajustes de Lumina Pro", style = MaterialTheme.typography.headlineSmall)

        // 1. Photography settings
        SettingsSectionCard("1. Configuración de Fotografía") {
            Text("Formato de salida predeterminado", style = MaterialTheme.typography.labelSmall)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutputImageFormat.entries.forEach { fmt ->
                    FilterChip(
                        selected = settings.outputFormat == fmt,
                        onClick = { viewModel.updateSettings { it.copy(outputFormat = fmt) } },
                        label = { Text(fmt.label, fontSize = 11.sp) }
                    )
                }
            }
            Text("Calidad JPEG/WebP: ${settings.jpegQuality}%", style = MaterialTheme.typography.labelSmall)
            Slider(
                value = settings.jpegQuality.toFloat(),
                onValueChange = { q -> viewModel.updateSettings { it.copy(jpegQuality = q.roundToInt()) } },
                valueRange = 60f..100f
            )
            SettingsToggle("HDR Automático", settings.hdrAuto) { v -> viewModel.updateSettings { it.copy(hdrAuto = v) } }
            SettingsToggle("Reducción de ruido al capturar", settings.captureDenoiseEnabled) { v -> viewModel.updateSettings { it.copy(captureDenoiseEnabled = v) } }
            SettingsToggle("Nivel electrónico en visor", settings.horizonLevelEnabled) { v -> viewModel.updateSettings { it.copy(horizonLevelEnabled = v) } }
            SettingsToggle("Espejo en cámara frontal", settings.mirrorFrontCamera) { v -> viewModel.updateSettings { it.copy(mirrorFrontCamera = v) } }
            SettingsToggle("Marca de agua", settings.watermarkEnabled) { v -> viewModel.updateSettings { it.copy(watermarkEnabled = v) } }
            SettingsToggle("Estampar fecha en foto", settings.dateStampEnabled) { v -> viewModel.updateSettings { it.copy(dateStampEnabled = v) } }
            SettingsToggle("Sonido del obturador", settings.shutterSoundEnabled) { v -> viewModel.updateSettings { it.copy(shutterSoundEnabled = v) } }
        }

        // 2. Video settings
        SettingsSectionCard("2. Configuración de Vídeo") {
            Text("Bitrate de grabación: ${settings.videoBitrateMbps} Mbps", style = MaterialTheme.typography.labelSmall)
            Slider(
                value = settings.videoBitrateMbps.toFloat(),
                onValueChange = { b -> viewModel.updateSettings { it.copy(videoBitrateMbps = b.roundToInt()) } },
                valueRange = 8f..60f
            )
            SettingsToggle("Estabilización de vídeo", settings.videoStabilization) { v -> viewModel.updateSettings { it.copy(videoStabilization = v) } }
            SettingsToggle("Grabar audio por defecto", settings.videoAudioEnabled) { v -> viewModel.updateSettings { it.copy(videoAudioEnabled = v) } }
        }

        // 3. Visual & Theme
        SettingsSectionCard("3. Configuración Visual") {
            Text("Tema de interfaz", style = MaterialTheme.typography.labelSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AppThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { viewModel.updateSettings { it.copy(themeMode = mode) } },
                        label = { Text(mode.label, fontSize = 11.sp) }
                    )
                }
            }
            Text("Acento de color", style = MaterialTheme.typography.labelSmall)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AccentPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = settings.accentPreset == preset,
                        onClick = { viewModel.updateSettings { it.copy(accentPreset = preset) } },
                        label = { Text(preset.label, fontSize = 11.sp) }
                    )
                }
            }
            SettingsToggle("Vista minimalista del visor", settings.minimalistUi) { v -> viewModel.updateSettings { it.copy(minimalistUi = v) } }
            SettingsToggle("Paneles PRO avanzados", settings.advancedProPanels) { v -> viewModel.updateSettings { it.copy(advancedProPanels = v) } }
        }

        // 4. AI & Privacy
        SettingsSectionCard("4. Inteligencia Artificial y Privacidad") {
            SettingsToggle("Confirmar antes de enviar fotos a Gemini", settings.aiConfirmBeforeCloudUpload) { v ->
                viewModel.updateSettings { it.copy(aiConfirmBeforeCloudUpload = v) }
            }
            SettingsToggle("Solo Wi-Fi para IA remota", settings.aiWifiOnly) { v ->
                viewModel.updateSettings { it.copy(aiWifiOnly = v) }
            }
            SettingsToggle("Priorizar procesamiento local cuando exista", settings.aiPreferLocalWhenPossible) { v ->
                viewModel.updateSettings { it.copy(aiPreferLocalWhenPossible = v) }
            }
            SettingsToggle("Conservar siempre originales", settings.aiPreserveOriginals) { v ->
                viewModel.updateSettings { it.copy(aiPreserveOriginals = v) }
            }
            Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Operaciones registradas: ${aiHistory.size}", style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { viewModel.clearAiHistory() }) {
                    Text("Borrar historial IA", fontSize = 11.sp)
                }
            }
        }

        // 5. Storage & 32/64-bit Hardware Diagnostics
        SettingsSectionCard("5. Almacenamiento y Rendimiento") {
            Text("Espacio libre: ${storage.formattedFree} (~${storage.estimatedPhotosRemaining} fotos)", style = MaterialTheme.typography.bodySmall, color = SapphireBlue)
            Text(
                "Arquitectura activa: ${deviceProfile.cpuAbi} (ABIs: ${Build.SUPPORTED_ABIS.joinToString(", ")})",
                style = MaterialTheme.typography.labelSmall
            )
            Text(
                "RAM total: ${deviceProfile.totalRamMb} MB • Previsualización máx.: ${deviceProfile.recommendedPreviewMaxDim}px • Estado térmico: ${deviceProfile.thermalSeverityLabel}",
                style = MaterialTheme.typography.labelSmall
            )
            tempMsg?.let { msg ->
                Text(msg, style = MaterialTheme.typography.labelSmall, color = ElectricViolet)
            }
            Button(
                onClick = { viewModel.cleanTempStorage() },
                modifier = Modifier.testTag("settings_clean_cache_button")
            ) {
                Text("Limpiar archivos temporales")
            }
        }

        // 6. Custom Profiles
        SettingsSectionCard("6. Perfiles Personalizados") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                listOf("Profesional", "Retrato", "Paisaje", "Nocturno", "Redes sociales", "Natural", "Cinematográfico").forEach { presetName ->
                    OutlinedButton(onClick = {
                        viewModel.saveCustomProfile(presetName, currentModeName, currentAspectName, settings.outputFormat.name, currentFilterId)
                    }) {
                        Text("+ $presetName", fontSize = 11.sp)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newProfileName,
                    onValueChange = { newProfileName = it },
                    label = { Text("Nombre perfil propio") },
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (newProfileName.isNotBlank()) {
                            viewModel.saveCustomProfile(newProfileName.trim(), currentModeName, currentAspectName, settings.outputFormat.name, currentFilterId)
                            newProfileName = ""
                        }
                    }
                ) { Text("Guardar") }
            }
            profiles.forEach { profile ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(profile.name, style = MaterialTheme.typography.bodyMedium)
                        Text("${profile.modeName} • ${profile.outputFormatName}", style = MaterialTheme.typography.labelSmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { onApplyProfile(profile) }) { Text("Aplicar", fontSize = 11.sp) }
                        OutlinedButton(onClick = { viewModel.deleteProfile(profile.id) }) { Text("Borrar", fontSize = 11.sp) }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = ElectricViolet)
            content()
        }
    }
}

@Composable
private fun SettingsToggle(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
