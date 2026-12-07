package com.example.ui.settings

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.HdrOn
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppCheckDiagnostics
import com.example.core.AppCheckProviderStatus
import com.example.core.MemoryOptimizer
import com.example.core.OutputImageFormat
import com.example.domain.model.PerformanceProfile
import com.example.domain.model.PhotoQualityPreset
import com.example.domain.model.ProManualSettings
import com.example.domain.model.UserCameraProfile
import com.example.domain.model.VideoCodecOption
import com.example.domain.model.VideoQualityOption
import com.example.domain.model.VolumeButtonAction
import com.example.gallery.GalleryAndSettingsViewModel
import com.example.ui.common.IosSegmentedControl
import com.example.ui.common.IosSettingsDivider
import com.example.ui.common.IosSettingsIconBadge
import com.example.ui.common.IosSettingsSection
import com.example.ui.common.IosSwitchRow
import com.example.ui.common.ProHardwarePill
import com.example.ui.common.ProScoreGaugeBar
import com.example.ui.common.ProStudioButton
import com.example.ui.common.ProTactileSlider
import com.example.ui.common.ProTelemetryPill
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.AmberPro
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.BezelHairline
import com.example.ui.theme.CinemaRecRed
import com.example.ui.theme.EmeraldFocus
import com.example.ui.theme.IosBlue
import com.example.ui.theme.IosGreen
import com.example.ui.theme.IosIndigo
import com.example.ui.theme.IosOrange
import com.example.ui.theme.IosRed
import com.example.ui.theme.IosYellow
import com.example.ui.theme.JetBrainsMonoFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    viewModel: GalleryAndSettingsViewModel,
    currentModeName: String,
    currentAspectName: String,
    currentFilterId: String?,
    currentProSettings: ProManualSettings = ProManualSettings(),
    onApplyProfile: (UserCameraProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val storage by viewModel.storageStatus.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val aiHistory by viewModel.aiHistory.collectAsStateWithLifecycle()
    val tempMsg by viewModel.tempClearedMessage.collectAsStateWithLifecycle()
    val appCheckReport by viewModel.appCheckReport.collectAsStateWithLifecycle()
    val diagState by viewModel.diagnosticCheckState.collectAsStateWithLifecycle()
    val deviceProfile = remember { MemoryOptimizer.inspectDeviceProfile(context) }

    var newProfileName by remember { mutableStateOf("") }
    var showAiHistoryDialog by remember { mutableStateOf(false) }
    var showResetConfirmDialog by remember { mutableStateOf(false) }
    var selectedSection by remember { mutableStateOf(SettingsCategoryFilter.GENERAL) }

    var localJpegQuality by remember { mutableFloatStateOf(settings.jpegQuality.toFloat()) }
    var localExportQuality by remember { mutableFloatStateOf(settings.exportQuality.toFloat()) }
    var localCaptureSharpness by remember { mutableFloatStateOf(settings.captureSharpnessBoost) }
    var localBitrateMbps by remember { mutableFloatStateOf(settings.videoBitrateMbps.toFloat()) }
    LaunchedEffect(settings.jpegQuality) { localJpegQuality = settings.jpegQuality.toFloat() }
    LaunchedEffect(settings.exportQuality) { localExportQuality = settings.exportQuality.toFloat() }
    LaunchedEffect(settings.captureSharpnessBoost) { localCaptureSharpness = settings.captureSharpnessBoost }
    LaunchedEffect(settings.videoBitrateMbps) { localBitrateMbps = settings.videoBitrateMbps.toFloat() }
    LaunchedEffect(tempMsg) {
        if (tempMsg != null) {
            kotlinx.coroutines.delay(2800L)
            viewModel.dismissTempMessage()
        }
    }

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
        // Large iOS Settings Title + Scrollable 7-Category Selector
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Ajustes",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 2.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                SettingsCategoryFilter.entries.forEach { cat ->
                    ProHardwarePill(
                        label = cat.label,
                        selected = selectedSection == cat,
                        onClick = { selectedSection = cat },
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("settings_cat_${cat.name.lowercase()}")
                    )
                }
            }
        }

        // 0. General (Storage folders, Editor export defaults & Maintenance)
        if (selectedSection == SettingsCategoryFilter.GENERAL) {
            IosSettingsSection(
                header = "Carpetas de Guardado",
                footer = "Las capturas nuevas se guardan en las carpetas configuradas dentro de la galería del dispositivo."
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = settings.photoFolderName,
                            onValueChange = { txt -> viewModel.updateSettings { it.copy(photoFolderName = txt.ifBlank { "LuminaPro" }) } },
                            label = { Text("Carpeta Fotos") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = settings.videoFolderName,
                            onValueChange = { txt -> viewModel.updateSettings { it.copy(videoFolderName = txt.ifBlank { "LuminaProVideo" }) } },
                            label = { Text("Carpeta Vídeos") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            IosSettingsSection(header = "Exportación del Editor") {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Formato predeterminado al exportar", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(OutputImageFormat.JPEG, OutputImageFormat.PNG, OutputImageFormat.WEBP, OutputImageFormat.HEIF).forEach { fmt ->
                            ProHardwarePill(
                                label = fmt.label,
                                selected = settings.exportFormat == fmt,
                                onClick = { viewModel.updateSettings { it.copy(exportFormat = fmt) } },
                                accentColor = IosBlue
                            )
                        }
                    }
                    ProTactileSlider(
                        label = "Calidad de exportación",
                        value = localExportQuality,
                        valueRange = 70f..100f,
                        neutralValue = 95f,
                        valueFormatter = { "${it.roundToInt()}%" },
                        accentColor = IosBlue,
                        onDarkCanvas = false,
                        onValueChange = { localExportQuality = it },
                        onValueChangeFinished = {
                            val q = localExportQuality.roundToInt()
                            viewModel.updateSettings { it.copy(exportQuality = q) }
                        }
                    )
                }
            }

            IosSettingsSection(header = "Mantenimiento y Restablecimiento") {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ProStudioButton(
                        text = "Limpiar archivos temporales y caché",
                        icon = Icons.Default.CleaningServices,
                        isPrimary = true,
                        onClick = { viewModel.cleanTempStorage() },
                        modifier = Modifier.fillMaxWidth().testTag("settings_clean_cache_button")
                    )
                    ProStudioButton(
                        text = "Restablecer todos los ajustes",
                        icon = Icons.Default.RestartAlt,
                        isDanger = true,
                        onClick = { showResetConfirmDialog = true },
                        modifier = Modifier.fillMaxWidth().testTag("settings_reset_all_button")
                    )
                }
            }
        }

        // 1. Camera settings
        if (selectedSection == SettingsCategoryFilter.CAMERA) {
            IosSettingsSection(
                header = "Formato y Calidad de Foto",
                footer = "El formato RAW + JPEG conserva copia maestra sin pérdidas junto al JPEG ligero."
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Formato de salida predeterminado", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutputImageFormat.entries.forEach { fmt ->
                            ProHardwarePill(
                                label = fmt.label,
                                selected = settings.outputFormat == fmt,
                                onClick = { viewModel.updateSettings { it.copy(outputFormat = fmt) } },
                                accentColor = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Text("Compresión rápida (Alta vs. Baja)", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PhotoQualityPreset.entries.forEach { preset ->
                            val selected = kotlin.math.abs(settings.jpegQuality - preset.jpegQuality) <= 4
                            ProHardwarePill(
                                label = "${preset.label} (${preset.jpegQuality}%)",
                                selected = selected,
                                onClick = {
                                    localJpegQuality = preset.jpegQuality.toFloat()
                                    viewModel.updateSettings { it.copy(jpegQuality = preset.jpegQuality) }
                                },
                                accentColor = IosYellow
                            )
                        }
                    }
                    ProTactileSlider(
                        label = "Calidad JPEG / WebP",
                        value = localJpegQuality,
                        valueRange = 55f..100f,
                        neutralValue = 95f,
                        valueFormatter = { "${it.roundToInt()}%" },
                        accentColor = IosBlue,
                        onDarkCanvas = false,
                        onValueChange = { localJpegQuality = it },
                        onValueChangeFinished = {
                            val q = localJpegQuality.roundToInt()
                            viewModel.updateSettings { it.copy(jpegQuality = q) }
                        }
                    )
                    ProTactileSlider(
                        label = "Refuerzo de nitidez óptica",
                        value = localCaptureSharpness,
                        valueRange = 0f..0.8f,
                        neutralValue = 0.2f,
                        valueFormatter = { "${(it * 100).roundToInt()}%" },
                        accentColor = IosBlue,
                        onDarkCanvas = false,
                        onValueChange = { localCaptureSharpness = it },
                        onValueChangeFinished = {
                            val v = localCaptureSharpness
                            viewModel.updateSettings { it.copy(captureSharpnessBoost = v) }
                        }
                    )
                }
            }

            IosSettingsSection(
                header = "Disparo, Ráfaga y Botones Físicos",
                footer = "Mantén pulsado el obturador para capturar ráfaga hasta el límite seleccionado."
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Acción de botones de volumen", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
                    IosSegmentedControl(
                        options = VolumeButtonAction.entries.map { it.label },
                        selectedIndex = VolumeButtonAction.entries.indexOf(settings.volumeButtonAction),
                        onSelect = { idx ->
                            val action = VolumeButtonAction.entries[idx]
                            viewModel.updateSettings { it.copy(volumeButtonAction = action) }
                        }
                    )
                    Text("Límite máximo de fotos en ráfaga", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
                    IosSegmentedControl(
                        options = listOf("5 fotos", "8 fotos", "15 fotos", "24 fotos"),
                        selectedIndex = listOf(5, 8, 15, 24).indexOf(settings.burstMaxShots).coerceAtLeast(1),
                        onSelect = { idx ->
                            val count = listOf(5, 8, 15, 24)[idx]
                            viewModel.updateSettings { it.copy(burstMaxShots = count) }
                        }
                    )
                }
                IosSettingsDivider()
                IosSwitchRow(
                    icon = Icons.Default.History,
                    iconBgColor = IosBlue,
                    title = "Conservar último modo al abrir",
                    subtitle = "Recuerda Foto, Vídeo, Retrato o Pro entre sesiones",
                    checked = settings.preserveLastCameraMode,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(preserveLastCameraMode = v) } }
                )
                IosSettingsDivider()
                IosSwitchRow(
                    icon = Icons.Default.HdrOn,
                    iconBgColor = IosOrange,
                    title = "HDR Inteligente automático",
                    checked = settings.hdrAuto,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(hdrAuto = v) } }
                )
                IosSettingsDivider()
                IosSwitchRow(
                    icon = Icons.Default.WaterDrop,
                    iconBgColor = IosIndigo,
                    title = "Reducción de ruido al capturar",
                    checked = settings.captureDenoiseEnabled,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(captureDenoiseEnabled = v) } }
                )
                IosSettingsDivider()
                IosSwitchRow(
                    icon = Icons.Default.VolumeUp,
                    iconBgColor = IosGreen,
                    title = "Sonido de obturador",
                    checked = settings.shutterSoundEnabled,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(shutterSoundEnabled = v) } }
                )
            }

            IosSettingsSection(header = "Composición y Marca de Agua") {
                IosSwitchRow(
                    icon = Icons.Default.ScreenRotation,
                    iconBgColor = IosGreen,
                    title = "Nivel de horizonte electrónico",
                    checked = settings.horizonLevelEnabled,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(horizonLevelEnabled = v) } }
                )
                IosSettingsDivider()
                IosSwitchRow(
                    icon = Icons.Default.Flip,
                    iconBgColor = IosBlue,
                    title = "Conservar selfie en espejo",
                    checked = settings.mirrorFrontCamera,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(mirrorFrontCamera = v) } }
                )
                IosSettingsDivider()
                IosSwitchRow(
                    icon = Icons.Default.CameraAlt,
                    iconBgColor = IosOrange,
                    title = "Marca de agua en fotografías",
                    checked = settings.watermarkEnabled,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(watermarkEnabled = v) } }
                )
                if (settings.watermarkEnabled) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                        OutlinedTextField(
                            value = settings.watermarkText,
                            onValueChange = { txt -> viewModel.updateSettings { it.copy(watermarkText = txt) } },
                            label = { Text("Texto personalizado de marca") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    IosSettingsDivider()
                    IosSwitchRow(
                        icon = Icons.Default.Tune,
                        iconBgColor = IosIndigo,
                        title = "Incluir focal, f/ e ISO en marca",
                        checked = settings.telemetryWatermark,
                        onCheckedChange = { v -> viewModel.updateSettings { it.copy(telemetryWatermark = v) } }
                    )
                }
                IosSettingsDivider()
                IosSwitchRow(
                    icon = Icons.Default.DateRange,
                    iconBgColor = IosRed,
                    title = "Estampar fecha y hora",
                    checked = settings.dateStampEnabled,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(dateStampEnabled = v) } }
                )
            }

            // Custom Camera Profiles
            IosSettingsSection(
                header = "Perfiles de Cámara Personalizados (${profiles.size})",
                footer = "Guarda el modo, formato y ajustes manuales actuales para cargarlos con un toque."
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        listOf("Profesional", "Retrato", "Paisaje", "Nocturno", "Cinematográfico", "Natural").forEach { presetName ->
                            ProHardwarePill(
                                label = "+ $presetName",
                                selected = false,
                                onClick = {
                                    viewModel.saveCustomProfile(
                                        presetName,
                                        currentModeName,
                                        currentAspectName,
                                        settings.outputFormat.name,
                                        currentFilterId,
                                        currentProSettings
                                    )
                                },
                                accentColor = IosBlue
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newProfileName,
                            onValueChange = { newProfileName = it },
                            label = { Text("Nombre perfil propio") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        ProStudioButton(
                            text = "Guardar",
                            isPrimary = true,
                            enabled = newProfileName.isNotBlank(),
                            onClick = {
                                if (newProfileName.isNotBlank()) {
                                    viewModel.saveCustomProfile(
                                        newProfileName.trim(),
                                        currentModeName,
                                        currentAspectName,
                                        settings.outputFormat.name,
                                        currentFilterId,
                                        currentProSettings
                                    )
                                    newProfileName = ""
                                }
                            }
                        )
                    }
                    profiles.forEach { profile ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                .border(0.6.dp, BezelHairline, RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(profile.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                                Text(
                                    "${profile.modeName} • ${profile.outputFormatName}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = IosBlue,
                                    fontSize = 10.sp
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                ProStudioButton(text = "Aplicar", isPrimary = true, onClick = { onApplyProfile(profile) })
                                ProStudioButton(text = "Borrar", isDanger = true, onClick = { viewModel.deleteProfile(profile.id) })
                            }
                        }
                    }
                }
            }
        }

        // 2. Video settings
        if (selectedSection == SettingsCategoryFilter.VIDEO) {
            IosSettingsSection(
                header = "Grabación de Vídeo Cine",
                footer = "El límite automático detiene la grabación limpiamente al alcanzar el tiempo elegido."
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Resolución predeterminada", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VideoQualityOption.entries.forEach { q ->
                            ProHardwarePill(
                                label = "${q.label} (${q.suggestedBitrateMbps}M)",
                                selected = settings.videoQuality == q,
                                onClick = {
                                    localBitrateMbps = q.suggestedBitrateMbps.toFloat()
                                    viewModel.updateSettings {
                                        it.copy(videoQuality = q, videoBitrateMbps = q.suggestedBitrateMbps)
                                    }
                                },
                                accentColor = CinemaRecRed
                            )
                        }
                    }
                    Text("Cuadros por segundo (FPS)", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
                    IosSegmentedControl(
                        options = listOf("24 fps Cine", "30 fps Estándar", "60 fps Fluido"),
                        selectedIndex = listOf(24, 30, 60).indexOf(settings.videoFps).coerceAtLeast(1),
                        onSelect = { idx ->
                            val fps = listOf(24, 30, 60)[idx]
                            viewModel.updateSettings { it.copy(videoFps = fps) }
                        }
                    )
                    Text("Códec de vídeo preferido", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
                    IosSegmentedControl(
                        options = VideoCodecOption.entries.map { it.label },
                        selectedIndex = VideoCodecOption.entries.indexOf(settings.videoCodec),
                        onSelect = { idx ->
                            val codec = VideoCodecOption.entries[idx]
                            viewModel.updateSettings { it.copy(videoCodec = codec) }
                        }
                    )
                    ProTactileSlider(
                        label = "Bitrate de grabación",
                        value = localBitrateMbps,
                        valueRange = 4f..60f,
                        neutralValue = 24f,
                        valueFormatter = { "${it.roundToInt()} Mbps" },
                        accentColor = CinemaRecRed,
                        onDarkCanvas = false,
                        onValueChange = { localBitrateMbps = it },
                        onValueChangeFinished = {
                            val b = localBitrateMbps.roundToInt()
                            viewModel.updateSettings { it.copy(videoBitrateMbps = b) }
                        }
                    )
                    Text("Duración máxima automática por clip", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
                    val clipLimits = listOf(0 to "Sin límite", 15 to "15s", 30 to "30s", 60 to "60s", 180 to "3 min")
                    IosSegmentedControl(
                        options = clipLimits.map { it.second },
                        selectedIndex = clipLimits.indexOfFirst { it.first == settings.videoMaxClipSeconds }.coerceAtLeast(0),
                        onSelect = { idx ->
                            val secs = clipLimits[idx].first
                            viewModel.updateSettings { it.copy(videoMaxClipSeconds = secs) }
                        }
                    )
                }
                IosSettingsDivider()
                IosSwitchRow(
                    icon = Icons.Default.Videocam,
                    iconBgColor = CinemaRecRed,
                    title = "Estabilización óptica / electrónica",
                    checked = settings.videoStabilization,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(videoStabilization = v) } }
                )
                IosSettingsDivider()
                IosSwitchRow(
                    icon = Icons.Default.Mic,
                    iconBgColor = IosGreen,
                    title = "Grabar audio por defecto",
                    checked = settings.videoAudioEnabled,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(videoAudioEnabled = v) } }
                )
                IosSettingsDivider()
                IosSwitchRow(
                    icon = Icons.Default.GridOn,
                    iconBgColor = IosBlue,
                    title = "Mostrar rejilla y nivel al grabar",
                    checked = settings.videoGridWhileRecording,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(videoGridWhileRecording = v) } }
                )
            }
        }

        // 3. Interface & Performance settings
        if (selectedSection == SettingsCategoryFilter.INTERFACE) {
            IosSettingsSection(
                header = "Apariencia e Interfaz iOS",
                footer = "Oro Óptico y Azul Pro ofrecen el máximo contraste estilo cámara profesional."
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Aspecto del sistema", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
                    IosSegmentedControl(
                        options = AppThemeMode.entries.map { it.label },
                        selectedIndex = AppThemeMode.entries.indexOf(settings.themeMode),
                        onSelect = { idx ->
                            val mode = AppThemeMode.entries[idx]
                            viewModel.updateSettings { it.copy(themeMode = mode) }
                        }
                    )
                    Text("Paleta de acento óptico", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AccentPreset.entries.forEach { preset ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .background(preset.primary, CircleShape)
                                        .border(1.dp, preset.secondary, CircleShape)
                                )
                                ProHardwarePill(
                                    label = preset.label,
                                    selected = settings.accentPreset == preset,
                                    onClick = { viewModel.updateSettings { it.copy(accentPreset = preset) } },
                                    accentColor = preset.primary
                                )
                            }
                        }
                    }
                    // Live Palette Preview Chip Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                            .border(0.6.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Vista rápida · ${settings.accentPreset.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(14.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                            Box(modifier = Modifier.size(14.dp).background(MaterialTheme.colorScheme.secondary, CircleShape))
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .background(MaterialTheme.colorScheme.tertiary, CircleShape)
                            )
                        }
                    }
                    Text("Perfil de rendimiento adaptativo", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
                    IosSegmentedControl(
                        options = PerformanceProfile.entries.map { it.label },
                        selectedIndex = PerformanceProfile.entries.indexOf(settings.performanceProfile),
                        onSelect = { idx ->
                            val prof = PerformanceProfile.entries[idx]
                            viewModel.updateSettings { it.copy(performanceProfile = prof) }
                        },
                        testTags = PerformanceProfile.entries.map { "settings_perf_${it.name.lowercase()}" }
                    )
                }
                IosSettingsDivider()
                IosSwitchRow(
                    icon = Icons.Default.Palette,
                    iconBgColor = IosIndigo,
                    title = "Superficies Liquid Glass",
                    subtitle = if (deviceProfile.isLowRamDevice) "Desactivado automáticamente en RAM baja" else "Paneles translúcidos y bordes especulares iOS 26",
                    checked = settings.liquidGlassEnabled,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(liquidGlassEnabled = v) } }
                )
                IosSettingsDivider()
                IosSwitchRow(
                    icon = Icons.Default.Vibration,
                    iconBgColor = IosBlue,
                    title = "Respuesta háptica al pulsar",
                    subtitle = "Vibración sutil estilo Taptic Engine en botones y visor",
                    checked = settings.hapticFeedbackEnabled,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(hapticFeedbackEnabled = v) } }
                )
                IosSettingsDivider()
                IosSwitchRow(
                    icon = Icons.Default.ShowChart,
                    iconBgColor = IosOrange,
                    title = "Mostrar histograma en visor al iniciar",
                    checked = settings.histogramDefaultVisible,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(histogramDefaultVisible = v) } }
                )
                IosSettingsDivider()
                IosSwitchRow(
                    icon = Icons.Default.CenterFocusStrong,
                    iconBgColor = IosIndigo,
                    title = "Guías ópticas en esquinas del visor",
                    checked = settings.viewfinderCornerGuides,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(viewfinderCornerGuides = v) } }
                )
                IosSettingsDivider()
                IosSwitchRow(
                    icon = Icons.Default.Palette,
                    iconBgColor = IosGreen,
                    title = "Vista minimalista del visor",
                    subtitle = "Oculta telemetría superior y histograma automático",
                    checked = settings.minimalistUi,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(minimalistUi = v) } }
                )
                IosSettingsDivider()
                IosSwitchRow(
                    icon = Icons.Default.Tune,
                    iconBgColor = IosBlue,
                    title = "Paneles PRO avanzados",
                    checked = settings.advancedProPanels,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(advancedProPanels = v) } }
                )
            }

        }

        // 4. Artificial Intelligence
        if (selectedSection == SettingsCategoryFilter.AI) {
            IosSettingsSection(
                header = "Motor de Inteligencia Artificial",
                footer = "Las herramientas locales funcionan sin conexión; Gemini IA se ejecuta bajo demanda cuando solicitas procesamiento en la nube."
            ) {
                IosSwitchRow(
                    icon = Icons.Default.AutoAwesome,
                    iconBgColor = IosOrange,
                    title = "Auto-mejora tonal IA al capturar",
                    checked = settings.aiAutoEnhanceOnCapture,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(aiAutoEnhanceOnCapture = v) } }
                )
                IosSettingsDivider()
                IosSwitchRow(
                    icon = Icons.Default.Memory,
                    iconBgColor = IosBlue,
                    title = "Priorizar procesamiento local",
                    subtitle = "Usa primero motores locales antes de enviar a Gemini",
                    checked = settings.aiPreferLocalWhenPossible,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(aiPreferLocalWhenPossible = v) } }
                )
            }
        }

        // 5. Privacy & Data Control
        if (selectedSection == SettingsCategoryFilter.PRIVACY) {
            IosSettingsSection(
                header = "Privacidad y Control en la Nube",
                footer = "Las solicitudes remotas a Gemini se protegen con Firebase App Check y nunca sobrescriben tus originales locales."
            ) {
                IosSwitchRow(
                    icon = Icons.Default.CloudUpload,
                    iconBgColor = IosIndigo,
                    title = "Confirmar antes de enviar fotos a Gemini",
                    checked = settings.aiConfirmBeforeCloudUpload,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(aiConfirmBeforeCloudUpload = v) } }
                )
                IosSettingsDivider()
                IosSwitchRow(
                    icon = Icons.Default.Wifi,
                    iconBgColor = IosGreen,
                    title = "Solo Wi-Fi para IA remota",
                    checked = settings.aiWifiOnly,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(aiWifiOnly = v) } }
                )
                IosSettingsDivider()
                IosSwitchRow(
                    icon = Icons.Default.PhotoLibrary,
                    iconBgColor = IosBlue,
                    title = "Conservar siempre originales",
                    checked = settings.aiPreserveOriginals,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(aiPreserveOriginals = v) } }
                )
                IosSettingsDivider()
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(14.dp)
                ) {
                    ProStudioButton(
                        text = "Ver Historial IA (${aiHistory.size})",
                        icon = Icons.Default.Security,
                        enabled = aiHistory.isNotEmpty(),
                        onClick = { showAiHistoryDialog = true },
                        modifier = Modifier.weight(1f)
                    )
                    ProStudioButton(
                        text = "Limpiar",
                        icon = Icons.Default.Delete,
                        isDanger = true,
                        enabled = aiHistory.isNotEmpty(),
                        onClick = { viewModel.clearAiHistory() }
                    )
                }
            }
        }

        // 6. Diagnostics (Hardware telemetry, Storage, App Check & Live Gemini Connectivity Test)
        if (selectedSection == SettingsCategoryFilter.DIAGNOSTICS) {
            IosSettingsSection(
                header = "Hardware y Almacenamiento",
                footer = "ABIs soportadas: ${Build.SUPPORTED_ABIS.joinToString(", ")}"
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            IosSettingsIconBadge(icon = Icons.Default.Memory, backgroundColor = IosBlue)
                            Text("Estado del Dispositivo", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                        }
                        ProTelemetryPill(label = "ABI", value = deviceProfile.cpuAbi.uppercase(), accentColor = IosBlue)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ProTelemetryPill(label = "RAM", value = "${deviceProfile.totalRamMb} MB", dotColor = IosGreen, accentColor = Color.White)
                        ProTelemetryPill(label = "VISOR", value = "${deviceProfile.recommendedPreviewMaxDim}px", accentColor = IosBlue)
                        if (deviceProfile.batteryPercent >= 0) {
                            ProTelemetryPill(
                                label = "BAT",
                                value = "${deviceProfile.batteryPercent}%",
                                dotColor = if (deviceProfile.batteryPercent <= 15) IosRed else IosGreen,
                                accentColor = Color.White
                            )
                        }
                        ProTelemetryPill(
                            label = "TEMP",
                            value = deviceProfile.thermalSeverityLabel,
                            dotColor = if (deviceProfile.isThermalThrottled) IosRed else IosGreen,
                            accentColor = if (deviceProfile.isThermalThrottled) IosRed else IosGreen
                        )
                        val effPerf = MemoryOptimizer.resolveEffectivePerformanceProfile(settings.performanceProfile, deviceProfile)
                        ProTelemetryPill(
                            label = "PERFIL",
                            value = effPerf.label.uppercase(),
                            accentColor = IosYellow
                        )
                    }
                    val storageFraction = if (storage.totalBytes > 0L) {
                        (storage.freeBytes.toFloat() / storage.totalBytes.toFloat()).coerceIn(0f, 1f)
                    } else 0.5f
                    ProScoreGaugeBar(
                        label = "Espacio libre (~${storage.estimatedPhotosRemaining} fotos est.)",
                        scoreText = storage.formattedFree,
                        fraction = storageFraction,
                        accentColor = IosBlue
                    )
                }
            }

            IosSettingsSection(
                header = "Firebase App Check y Gemini",
                footer = "En compilaciones Debug sin token registrado en Firebase Console, Gemini remoto puede devolver HTTP 403 mientras el motor local sigue operativo."
            ) {
                val appCheckDot = when (appCheckReport.status) {
                    AppCheckProviderStatus.DEBUG_HARNESS_TOKEN, AppCheckProviderStatus.RELEASE_RECAPTCHA -> EmeraldFocus
                    AppCheckProviderStatus.DEBUG_LOCAL_SECRET -> AmberPro
                    else -> CinemaRecRed
                }
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Proveedor App Check", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                        ProTelemetryPill(
                            label = "",
                            value = appCheckReport.status.label,
                            dotColor = appCheckDot,
                            accentColor = appCheckDot
                        )
                    }
                    if (appCheckReport.detailMessage.isNotBlank()) {
                        Text(
                            appCheckReport.detailMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ProTelemetryPill(label = "CAMERA2 RAW", value = "POR SENSOR", accentColor = IosBlue)
                        ProTelemetryPill(label = "IA LOCAL", value = "OPERATIVA", dotColor = IosGreen, accentColor = IosGreen)
                    }
                    ProStudioButton(
                        text = if (diagState.isRunning) "Probando conexión Gemini..." else "Probar conexión Gemini",
                        icon = Icons.Default.Security,
                        isPrimary = true,
                        enabled = !diagState.isRunning,
                        onClick = { viewModel.runFullGeminiAndAppCheckDiagnostic() },
                        modifier = Modifier.fillMaxWidth().testTag("settings_test_gemini_button")
                    )
                    diagState.lastVerification?.let { res ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Token local: ${if (res.localTokenIssued) "Emitido" else "Error"} · ${res.localMessage}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (res.localTokenIssued) IosGreen else CinemaRecRed
                            )
                            val serverStateText = when (res.serverVerified) {
                                true -> "Aceptado"
                                false -> "Rechazado"
                                null -> "Sin verificar / Sin red"
                            }
                            val serverColor = when (res.serverVerified) {
                                true -> IosGreen
                                false -> CinemaRecRed
                                null -> AmberPro
                            }
                            Text(
                                text = "Servidor Gemini: $serverStateText · ${res.serverMessage}",
                                style = MaterialTheme.typography.labelSmall,
                                color = serverColor
                            )
                        }
                    }
                    if (appCheckReport.status != AppCheckProviderStatus.RELEASE_RECAPTCHA &&
                        diagState.lastVerification?.serverVerified != true
                    ) {
                        Text(
                            text = AppCheckDiagnostics.DEBUG_REGISTRATION_GUIDE,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        }

        AnimatedVisibility(
            visible = tempMsg != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 12.dp, start = 20.dp, end = 20.dp)
                .clickable { viewModel.dismissTempMessage() }
        ) {
            ProTelemetryPill(
                label = "AJUSTES",
                value = tempMsg.orEmpty(),
                dotColor = IosGreen,
                accentColor = Color.White
            )
        }
    }

    if (showResetConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showResetConfirmDialog = false },
            title = { Text("Restablecer ajustes") },
            text = { Text("Se restaurarán todas las preferencias de cámara, vídeo, visor, apariencia e IA a sus valores predeterminados. Tus fotos, vídeos y perfiles guardados no se eliminarán.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.resetAllSettings()
                    showResetConfirmDialog = false
                }) { Text("Restablecer", color = IosRed) }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirmDialog = false }) { Text("Cancelar") }
            }
        )
    }

    if (showAiHistoryDialog) {
        val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }
        AlertDialog(
            onDismissRequest = { showAiHistoryDialog = false },
            title = { Text("Historial de Operaciones IA") },
            text = {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(aiHistory, key = { it.id }) { entry ->
                        Column {
                            Text(
                                "${entry.toolName} (${if (entry.isRemoteGemini) "Gemini" else "Local"}) • ${fmt.format(Date(entry.createdAtMillis))}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = IosBlue
                            )
                            Text(entry.resultSummary, style = MaterialTheme.typography.bodySmall)
                            if (entry.promptText.isNotBlank()) {
                                Text(entry.promptText, style = MaterialTheme.typography.labelSmall, maxLines = 2)
                            }
                            HorizontalDivider(modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAiHistoryDialog = false }) { Text("Cerrar") }
            }
        )
    }
}

private enum class SettingsCategoryFilter(val label: String) {
    GENERAL("General"),
    CAMERA("Cámara"),
    VIDEO("Vídeo"),
    INTERFACE("Interfaz"),
    AI("Inteligencia artificial"),
    PRIVACY("Privacidad"),
    DIAGNOSTICS("Diagnóstico")
}
