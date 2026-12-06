package com.example.ui.camera

import android.net.Uri
import android.view.ViewGroup
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.rememberAsyncImagePainter
import com.example.camera.CameraViewModel
import com.example.camera_pro.ProCameraInteropHelper
import com.example.core.OutputImageFormat
import com.example.data.local.preferences.LuminaAppSettings
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.CaptureMode
import com.example.domain.model.FlashModeOption
import com.example.domain.model.GridOverlayType
import com.example.domain.model.PhotoQualityPreset
import com.example.domain.model.VideoQualityOption
import com.example.domain.model.WhiteBalancePreset
import com.example.domain.model.ZoomType
import com.example.filters.FilterLibrary
import com.example.permissions.rememberCameraPermissionState
import com.example.ui.common.ProHardwarePill
import com.example.ui.common.ProStudioButton
import com.example.ui.common.ProTactileSlider
import com.example.ui.common.ProTelemetryPill
import com.example.ui.common.rememberVideoThumbnail
import com.example.ui.theme.AmberPro
import com.example.ui.theme.AnodizedButtonBg
import com.example.ui.theme.BezelBright
import com.example.ui.theme.BezelHairline
import com.example.ui.theme.CinemaRecRed
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.DeepInstrumentBlack
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldFocus
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalLuminaGlass
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PanelGlassStrong
import com.example.ui.theme.SapphireBlue
import com.example.ui.theme.luminaGlassSurface
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun CameraScreen(
    cameraViewModel: CameraViewModel,
    appSettings: LuminaAppSettings,
    onOpenGallery: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenEditor: (Uri?) -> Unit,
    onToggleSimpleMode: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val performHaptic: (HapticFeedbackType) -> Unit = { type ->
        if (appSettings.hapticFeedbackEnabled) haptic.performHapticFeedback(type)
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by cameraViewModel.uiState.collectAsStateWithLifecycle()
    val permissions = rememberCameraPermissionState(context)

    if (!permissions.hasCameraPermission) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(DeepInstrumentBlack)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .background(PanelGlassStrong, RoundedCornerShape(22.dp))
                    .border(0.9.dp, BezelHairline, RoundedCornerShape(22.dp))
                    .padding(24.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .background(ElectricViolet.copy(alpha = 0.16f), CircleShape)
                        .border(1.dp, ElectricViolet.copy(alpha = 0.5f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = null,
                        tint = ElectricViolet,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    "MOTOR ÓPTICO EN ESPERA",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily, letterSpacing = 1.2.sp),
                    color = SapphireBlue
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Acceso a la cámara requerido",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Lumina AI Camera Pro necesita acceso al sensor de cámara para habilitar el visor CameraX, los controles manuales Camera2 y la captura RAW / Vídeo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f)
                )
                Spacer(modifier = Modifier.height(22.dp))
                ProStudioButton(
                    text = "Activar Sensor de Cámara",
                    icon = Icons.Default.CameraAlt,
                    isPrimary = true,
                    onClick = permissions.requestCameraPermission,
                    modifier = Modifier.fillMaxWidth().testTag("grant_camera_permission_button")
                )
            }
        }
        return
    }

    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var bindTrigger by remember { mutableIntStateOf(0) }
    var previewW by remember { mutableFloatStateOf(1f) }
    var previewH by remember { mutableFloatStateOf(1f) }
    var showResolutionMenu by remember { mutableStateOf(false) }
    var selectedProTab by remember { mutableStateOf(ProParameterTab.EXPOSURE) }
    val glass = LocalLuminaGlass.current

    LaunchedEffect(bindTrigger, lifecycleOwner, previewViewRef) {
        val pv = previewViewRef ?: return@LaunchedEffect
        cameraViewModel.bindToLifecycle(lifecycleOwner, pv) {
            bindTrigger++
        }
    }

    LaunchedEffect(uiState.statusBanner) {
        if (uiState.statusBanner != null) {
            kotlinx.coroutines.delay(2600L)
            cameraViewModel.clearStatusBanner()
        }
    }

    LaunchedEffect(uiState.focusPointNormalized, uiState.focusLocked) {
        if (uiState.focusPointNormalized != null && !uiState.focusLocked) {
            kotlinx.coroutines.delay(3400L)
            cameraViewModel.clearFocusReticle()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DeepInstrumentBlack)
    ) {
        // Live CameraX PreviewView with Aspect Ratio framing & Mirror support
        val previewModifier = Modifier
            .align(Alignment.Center)
            .then(
                if (uiState.aspectRatio == AspectRatioOption.FULL) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(
                            when (uiState.aspectRatio) {
                                AspectRatioOption.RATIO_16_9 -> 9f / 16f
                                AspectRatioOption.RATIO_1_1 -> 1f
                                AspectRatioOption.CUSTOM -> 2f / 3f
                                else -> 3f / 4f
                            }
                        )
                }
            )
            .onSizeChanged {
                previewW = it.width.toFloat().coerceAtLeast(1f)
                previewH = it.height.toFloat().coerceAtLeast(1f)
            }
            .graphicsLayer {
                if (uiState.mode == CaptureMode.MIRROR || (uiState.useFrontCamera && appSettings.mirrorFrontCamera)) {
                    scaleX = -1f
                }
            }
            .pointerInput(uiState.capabilities.maxZoomRatio) {
                detectTransformGestures { _, _, zoom, _ ->
                    if (abs(zoom - 1f) > 0.01f) {
                        cameraViewModel.setZoom(uiState.zoomRatio * zoom)
                    }
                }
            }
            .pointerInput(previewViewRef) {
                detectTapGestures(
                    onTap = { offset ->
                        previewViewRef?.let { pv ->
                            performHaptic(HapticFeedbackType.TextHandleMove)
                            cameraViewModel.tapToFocus(pv, offset.x, offset.y, previewW, previewH, lock = false)
                        }
                    },
                    onLongPress = { offset ->
                        previewViewRef?.let { pv ->
                            performHaptic(HapticFeedbackType.LongPress)
                            cameraViewModel.tapToFocus(pv, offset.x, offset.y, previewW, previewH, lock = true)
                        }
                    }
                )
            }
            .pointerInput(uiState.mode) {
                var dragSum = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragSum = 0f },
                    onHorizontalDrag = { _, dragAmount -> dragSum += dragAmount },
                    onDragEnd = {
                        if (abs(dragSum) > 140f) {
                            val modes = CaptureMode.entries
                            val idx = modes.indexOf(uiState.mode)
                            val nextIdx = if (dragSum < 0) (idx + 1).coerceAtMost(modes.lastIndex) else (idx - 1).coerceAtLeast(0)
                            performHaptic(HapticFeedbackType.TextHandleMove)
                            cameraViewModel.selectMode(modes[nextIdx])
                        }
                    }
                )
            }

        Box(modifier = previewModifier.clip(RoundedCornerShape(6.dp))) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        previewViewRef = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Live Filter / Monochrome overlay
            val monoMode = uiState.mode == CaptureMode.MONOCHROME
            if (monoMode && uiState.activeFilter == null) {
                Box(modifier = Modifier.fillMaxSize().background(Color(0x38888888)))
                ProTelemetryPill(
                    label = "PERFIL",
                    value = "B&W MONOCROMO",
                    accentColor = Color.White,
                    modifier = Modifier.align(Alignment.BottomStart).padding(12.dp)
                )
            }
            uiState.activeFilter?.let { filter ->
                val tintColor = when {
                    filter.isMonochrome -> Color.Gray.copy(alpha = 0.25f * uiState.activeFilterIntensity)
                    filter.temperature > 0.1f -> Color(0xFFFFA726).copy(alpha = 0.12f * uiState.activeFilterIntensity)
                    filter.temperature < -0.1f -> Color(0xFF38BDF8).copy(alpha = 0.14f * uiState.activeFilterIntensity)
                    else -> ElectricViolet.copy(alpha = 0.08f * uiState.activeFilterIntensity)
                }
                Box(modifier = Modifier.fillMaxSize().background(tintColor))
            }

            if (!uiState.isRecordingVideo || appSettings.videoGridWhileRecording) {
                CompositionGridOverlay(gridType = uiState.gridOverlay)
            }
            if (uiState.proSettings.focusPeakingEnabled) {
                ViewfinderFocusPeakingOverlay(peakingGrid = uiState.telemetry.peakingGrid)
            }
            if (uiState.proSettings.zebrasEnabled) {
                ViewfinderZebraWarningOverlay(overexposedPercent = uiState.telemetry.overexposedPercent)
            }
            if (appSettings.viewfinderCornerGuides) {
                ViewfinderCornerFrameOverlay(
                    focusPeakingActive = uiState.proSettings.focusPeakingEnabled,
                    isRecording = uiState.isRecordingVideo
                )
            }
            FocusReticleOverlay(
                focusPointNormalized = uiState.focusPointNormalized,
                isLocked = uiState.focusLocked,
                containerWidthPx = previewW,
                containerHeightPx = previewH,
                evIndex = uiState.proSettings.evIndex,
                evStep = uiState.capabilities.evStep,
                canAdjustEv = uiState.capabilities.evRange.upper > uiState.capabilities.evRange.lower,
                onAdjustEvStep = { delta -> cameraViewModel.adjustEvStep(delta) }
            )
        }

        // Front Camera iOS Retina Fill-Flash pulse during capture
        if (uiState.useFrontCamera && uiState.flashMode == FlashModeOption.ON && uiState.isCapturing) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xD9FFF6E5))
            )
        }

        // Electronic Horizon Level
        if (appSettings.horizonLevelEnabled && (!uiState.isRecordingVideo || appSettings.videoGridWhileRecording)) {
            ElectronicHorizonLevel(
                rollDegrees = uiState.telemetry.horizonRollDegrees,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Top Instrument Control Bar & Optical Telemetry HUD
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .luminaGlassSurface(shape = RoundedCornerShape(18.dp), strong = true)
                    .padding(horizontal = 4.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        performHaptic(HapticFeedbackType.TextHandleMove)
                        cameraViewModel.cycleFlashMode()
                    },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("flash_button")
                ) {
                    Icon(
                        imageVector = when (uiState.flashMode) {
                            FlashModeOption.OFF -> Icons.Default.FlashOff
                            FlashModeOption.AUTO -> Icons.Default.FlashAuto
                            FlashModeOption.ON -> Icons.Default.FlashOn
                            FlashModeOption.TORCH -> Icons.Default.FlashlightOn
                        },
                        contentDescription = "Flash: ${uiState.flashMode.label}",
                        tint = if (uiState.flashMode == FlashModeOption.OFF) Color.White.copy(alpha = 0.85f) else AmberPro
                    )
                }

                IconButton(
                    onClick = {
                        performHaptic(HapticFeedbackType.TextHandleMove)
                        cameraViewModel.cycleTimer()
                    },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("timer_button")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Timer,
                            contentDescription = "Temporizador ${uiState.timerOption.label}",
                            tint = if (uiState.timerOption.seconds > 0) SapphireBlue else Color.White.copy(alpha = 0.85f)
                        )
                        if (uiState.timerOption.seconds > 0) {
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                uiState.timerOption.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = SapphireBlue,
                                fontSize = 10.sp
                            )
                        }
                    }
                }

                // Aspect ratio machined pill
                val ratios = AspectRatioOption.entries
                Text(
                    text = uiState.aspectRatio.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(AnodizedButtonBg.copy(alpha = 0.8f))
                        .border(0.7.dp, BezelHairline, RoundedCornerShape(8.dp))
                        .clickable {
                            performHaptic(HapticFeedbackType.TextHandleMove)
                            val next = ratios[(ratios.indexOf(uiState.aspectRatio) + 1) % ratios.size]
                            cameraViewModel.setAspectRatio(next)
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("aspect_ratio_button")
                )

                // Resolution & Output Format / Video Quality pill
                Box {
                    val isVideoMode = uiState.mode == CaptureMode.VIDEO
                    val resText = if (isVideoMode) {
                        if (uiState.videoSettings.isTimeLapse) {
                            "T-LAPSE • ${uiState.videoSettings.timeLapseIntervalSec}s"
                        } else {
                            "${uiState.videoSettings.quality.label.substringBefore(" ")} • ${uiState.videoSettings.fps}P"
                        }
                    } else {
                        uiState.selectedResolution?.let {
                            val mp = (it.width * it.height) / 1_000_000f
                            val mpLabel = if (mp >= 1f) String.format(Locale.US, "%.0fMP", mp) else "0.3MP"
                            "$mpLabel • ${appSettings.jpegQuality}% • ${uiState.outputFormat.extension.uppercase()}"
                        } ?: uiState.outputFormat.extension.uppercase()
                    }

                    val isRawFormat = !isVideoMode && (uiState.outputFormat == OutputImageFormat.DNG || uiState.outputFormat == OutputImageFormat.RAW_PLUS_JPEG)
                    Text(
                        text = resText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = when {
                            isVideoMode -> CinemaRecRed
                            isRawFormat -> AmberPro
                            else -> SapphireBlue
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                when {
                                    isVideoMode -> CinemaRecRed.copy(alpha = 0.16f)
                                    isRawFormat -> AmberPro.copy(alpha = 0.14f)
                                    else -> SapphireBlue.copy(alpha = 0.14f)
                                }
                            )
                            .border(
                                0.7.dp,
                                when {
                                    isVideoMode -> CinemaRecRed.copy(alpha = 0.55f)
                                    isRawFormat -> AmberPro.copy(alpha = 0.45f)
                                    else -> SapphireBlue.copy(alpha = 0.45f)
                                },
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { showResolutionMenu = true }
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                            .testTag("resolution_format_button")
                    )

                    DropdownMenu(expanded = showResolutionMenu, onDismissRequest = { showResolutionMenu = false }) {
                        if (isVideoMode) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "RESOLUCIÓN DE VÍDEO",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = CinemaRecRed
                                    )
                                },
                                enabled = false,
                                onClick = {}
                            )
                            val vQualities = uiState.capabilities.supportedVideoQualities.ifEmpty {
                                listOf(VideoQualityOption.UHD, VideoQualityOption.FHD, VideoQualityOption.HD, VideoQualityOption.SD)
                            }
                            vQualities.forEach { q ->
                                val selected = uiState.videoSettings.quality == q
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "${if (selected) "✓ " else ""}${q.label} (${q.width}×${q.height} · ${q.suggestedBitrateMbps}M)"
                                        )
                                    },
                                    onClick = {
                                        cameraViewModel.updateVideoSettings(
                                            { it.copy(quality = q, bitrateMbps = q.suggestedBitrateMbps, isTimeLapse = false) },
                                            rebind = true
                                        )
                                        showResolutionMenu = false
                                    }
                                )
                            }
                        } else {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "RESOLUCIÓN DE FOTO (MP)",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = SapphireBlue
                                    )
                                },
                                enabled = false,
                                onClick = {}
                            )
                            uiState.capabilities.supportedJpegSizes.forEachIndexed { idx, sz ->
                                val mp = (sz.width * sz.height) / 1_000_000f
                                val tier = when {
                                    idx == 0 -> "Máxima"
                                    mp >= 4f -> "Alta"
                                    mp >= 1.8f -> "Media"
                                    mp >= 0.8f -> "Ligera"
                                    else -> "Baja"
                                }
                                val selected = uiState.selectedResolution == sz
                                val mpTxt = if (mp >= 1f) String.format(Locale.US, "%.1f MP", mp) else "0.3 MP"
                                DropdownMenuItem(
                                    text = { Text("${if (selected) "✓ " else ""}$tier · ${sz.width}×${sz.height} ($mpTxt)") },
                                    onClick = {
                                        cameraViewModel.setOutputResolution(sz)
                                        showResolutionMenu = false
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "COMPRESIÓN JPEG / WEBP",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = AmberPro
                                    )
                                },
                                enabled = false,
                                onClick = {}
                            )
                            PhotoQualityPreset.entries.forEach { preset ->
                                val selected = kotlin.math.abs(appSettings.jpegQuality - preset.jpegQuality) <= 4
                                DropdownMenuItem(
                                    text = { Text("${if (selected) "✓ " else ""}Calidad ${preset.label} (${preset.jpegQuality}%)") },
                                    onClick = {
                                        cameraViewModel.setPhotoQualityPreset(preset)
                                        showResolutionMenu = false
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "FORMATO DE ARCHIVO",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = ElectricViolet
                                    )
                                },
                                enabled = false,
                                onClick = {}
                            )
                            OutputImageFormat.entries.forEach { fmt ->
                                val allowed = when (fmt) {
                                    OutputImageFormat.DNG, OutputImageFormat.RAW_PLUS_JPEG -> uiState.capabilities.supportsRawDng
                                    else -> true
                                }
                                val selected = uiState.outputFormat == fmt
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            when {
                                                !allowed -> "${fmt.label} (No soportado)"
                                                selected -> "✓ ${fmt.label}"
                                                else -> fmt.label
                                            }
                                        )
                                    },
                                    enabled = allowed,
                                    onClick = {
                                        cameraViewModel.setOutputFormat(fmt)
                                        showResolutionMenu = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Quick Simple / Pro UI toggle pill
                Text(
                    text = if (appSettings.minimalistUi) "SIMPLE" else "PRO",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (appSettings.minimalistUi) EmeraldFocus else AmberPro,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            (if (appSettings.minimalistUi) EmeraldFocus else AmberPro).copy(alpha = 0.14f)
                        )
                        .border(
                            0.7.dp,
                            (if (appSettings.minimalistUi) EmeraldFocus else AmberPro).copy(alpha = 0.5f),
                            RoundedCornerShape(8.dp)
                        )
                        .clickable {
                            performHaptic(HapticFeedbackType.TextHandleMove)
                            onToggleSimpleMode()
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("simple_pro_mode_pill")
                )

                // Grid Overlay menu
                Box {
                    IconButton(
                        onClick = { cameraViewModel.toggleGridMenu() },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("grid_menu_button")
                    ) {
                        Icon(
                            Icons.Default.GridOn,
                            contentDescription = "Rejilla",
                            tint = if (uiState.gridOverlay == GridOverlayType.NONE) Color.White.copy(alpha = 0.85f) else SapphireBlue
                        )
                    }
                    DropdownMenu(
                        expanded = uiState.showGridAndToolsMenu,
                        onDismissRequest = { cameraViewModel.toggleGridMenu() }
                    ) {
                        GridOverlayType.entries.forEach { grid ->
                            DropdownMenuItem(
                                text = { Text("Rejilla: ${grid.label}") },
                                onClick = {
                                    cameraViewModel.setGridOverlay(grid)
                                    cameraViewModel.toggleGridMenu()
                                }
                            )
                        }
                    }
                }

                IconButton(
                    onClick = {
                        performHaptic(HapticFeedbackType.TextHandleMove)
                        onOpenSettings()
                    },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("camera_settings_button")
                ) {
                    Icon(
                        Icons.Default.Settings,
                        contentDescription = "Ajustes",
                        tint = Color.White.copy(alpha = 0.88f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Quick Interactive Pro Exposure Telemetry Strip (tap any badge to jump directly to that control)
            if (!appSettings.minimalistUi && appSettings.advancedProPanels) {
                val pro = uiState.proSettings
                val isoText = if (pro.autoIso) "A(${uiState.telemetry.recommendedIso})" else "${pro.iso}"
                val shutterText = if (pro.autoShutter) "AUTO" else ProCameraInteropHelper.formatShutterSpeed(pro.shutterTimeNs)
                val evText = String.format(Locale.US, "%+.1f", pro.evIndex * uiState.capabilities.evStep)
                val wbText = if (pro.whiteBalancePreset == WhiteBalancePreset.CUSTOM) "${pro.kelvinTemp}K" else pro.whiteBalancePreset.label.uppercase()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ProTelemetryPill(
                        label = "ISO",
                        value = isoText,
                        accentColor = if (pro.autoIso) Color.White else AmberPro,
                        onClick = {
                            selectedProTab = ProParameterTab.EXPOSURE
                            if (!uiState.showProDrawer && uiState.mode != CaptureMode.PRO) cameraViewModel.toggleProDrawer()
                        }
                    )
                    ProTelemetryPill(
                        label = "S",
                        value = shutterText,
                        accentColor = if (pro.autoShutter) Color.White else AmberPro,
                        onClick = {
                            selectedProTab = ProParameterTab.EXPOSURE
                            if (!uiState.showProDrawer && uiState.mode != CaptureMode.PRO) cameraViewModel.toggleProDrawer()
                        }
                    )
                    ProTelemetryPill(
                        label = "EV",
                        value = evText,
                        accentColor = if (pro.evIndex == 0) Color.White else AmberPro,
                        onClick = {
                            selectedProTab = ProParameterTab.EXPOSURE
                            if (!uiState.showProDrawer && uiState.mode != CaptureMode.PRO) cameraViewModel.toggleProDrawer()
                        }
                    )
                    ProTelemetryPill(
                        label = "WB",
                        value = wbText,
                        accentColor = if (pro.whiteBalancePreset == WhiteBalancePreset.AUTO) Color.White else AmberPro,
                        onClick = {
                            selectedProTab = ProParameterTab.COLOR
                            if (!uiState.showProDrawer && uiState.mode != CaptureMode.PRO) cameraViewModel.toggleProDrawer()
                        }
                    )
                    uiState.selectedLens?.let { lens ->
                        ProTelemetryPill(
                            label = "ÓPTICA",
                            value = String.format(Locale.US, "%.0fmm f/%.1f", lens.focalLengthMm, lens.aperture),
                            accentColor = SapphireBlue,
                            onClick = {
                                selectedProTab = ProParameterTab.OPTICS
                                if (!uiState.showProDrawer && uiState.mode != CaptureMode.PRO) cameraViewModel.toggleProDrawer()
                            }
                        )
                    }
                    if (pro.focusMagnifyEnabled) {
                        ProTelemetryPill(
                            label = "LUPA",
                            value = "2.0x MF",
                            dotColor = ElectricViolet,
                            accentColor = ElectricViolet
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            // Secondary Telemetry Strip: Storage + REC tally / Audio VU + Live Histogram
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .background(PanelGlassStrong, RoundedCornerShape(10.dp))
                            .border(0.75.dp, BezelHairline, RoundedCornerShape(10.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "MEM ${uiState.storageStatus.formattedFree}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontFeatureSettings = "tnum"
                            ),
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 9.sp
                        )
                        uiState.deviceProfile?.let { dev ->
                            if (dev.batteryPercent >= 0) {
                                Text(
                                    text = " • BAT ${dev.batteryPercent}%",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = if (dev.batteryPercent <= 15) CrimsonAlert else EmeraldFocus,
                                    fontSize = 9.sp
                                )
                            }
                            if (dev.isThermalThrottled) {
                                Text(
                                    text = " • TEMP ${dev.thermalSeverityLabel}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = AmberPro,
                                    fontSize = 9.sp
                                )
                            }
                        }
                    }

                    if (uiState.isRecordingVideo) {
                        val secs = uiState.recordingDurationMs / 1000L
                        val mm = secs / 60
                        val ss = secs % 60
                        val badgePrefix = if (uiState.videoSettings.isTimeLapse) "T-LAPSE" else "REC"
                        Row(
                            modifier = Modifier
                                .background(
                                    if (uiState.videoSettings.isTimeLapse) AmberPro else CinemaRecRed,
                                    RoundedCornerShape(10.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(if (uiState.videoSettings.isTimeLapse) Color.Black else Color.White, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = String.format(Locale.US, "%s %02d:%02d", badgePrefix, mm, ss),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontFeatureSettings = "tnum",
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (uiState.videoSettings.isTimeLapse) Color.Black else Color.White
                            )
                        }
                        if (!uiState.videoSettings.isTimeLapse) {
                            LiveAudioVuMeter(
                                amplitude = uiState.audioAmplitude,
                                audioEnabled = uiState.videoSettings.audioEnabled && permissions.hasAudioPermission
                            )
                        }
                    }
                }

                if (!appSettings.minimalistUi && (uiState.mode == CaptureMode.PRO || uiState.proSettings.histogramEnabled)) {
                    LiveHistogramCard(
                        telemetry = uiState.telemetry,
                        showRgb = uiState.proSettings.rgbHistogramEnabled,
                        showZebraAlerts = uiState.proSettings.zebrasEnabled,
                        showFocusScore = uiState.mode == CaptureMode.PRO
                    )
                }
            }
        }

        // Timer Countdown Big Overlay
        if (uiState.countdownRemainingSec > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(120.dp)
                    .background(PanelGlassStrong, CircleShape)
                    .border(2.dp, AmberPro, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${uiState.countdownRemainingSec}",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 64.sp,
                        fontFamily = JetBrainsMonoFamily,
                        fontFeatureSettings = "tnum"
                    ),
                    color = AmberPro
                )
            }
        }

        // Capture Progress / Status Banner
        val bannerText = uiState.captureProgressLabel ?: uiState.errorBanner ?: uiState.statusBanner
        AnimatedVisibility(
            visible = bannerText != null,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .background(
                        if (uiState.errorBanner != null) CrimsonAlert.copy(alpha = 0.92f) else PanelGlassStrong,
                        RoundedCornerShape(14.dp)
                    )
                    .border(
                        0.8.dp,
                        if (uiState.errorBanner != null) Color.White.copy(alpha = 0.35f) else BezelHairline,
                        RoundedCornerShape(14.dp)
                    )
                    .clickable { cameraViewModel.clearBanners() }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (uiState.isCapturing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = SapphireBlue)
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(bannerText.orEmpty(), style = MaterialTheme.typography.bodySmall, color = Color.White)
            }
        }

        // Bottom Interactive Deck
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, ObsidianBlack.copy(alpha = 0.92f), DeepInstrumentBlack)
                    )
                )
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Contextual Mode Panels
            AnimatedVisibility(visible = uiState.showProDrawer || uiState.mode == CaptureMode.PRO) {
                ProManualControlDeck(
                    pro = uiState.proSettings,
                    caps = uiState.capabilities,
                    telemetry = uiState.telemetry,
                    selectedTab = selectedProTab,
                    onSelectTab = { selectedProTab = it },
                    onUpdatePro = cameraViewModel::updateProSettings,
                    onResetAuto = cameraViewModel::resetProSettingsToAuto,
                    availableLenses = uiState.availableLenses,
                    selectedLens = uiState.selectedLens,
                    zoomRatio = uiState.zoomRatio,
                    onSelectLens = cameraViewModel::selectLens,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            AnimatedVisibility(visible = uiState.showSceneDrawer) {
                SceneAndCreativeModesDrawer(
                    activeMode = uiState.mode,
                    onSelectMode = cameraViewModel::selectMode,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            AnimatedVisibility(visible = uiState.mode == CaptureMode.NIGHT || uiState.mode == CaptureMode.NIGHT_TRIPOD) {
                NightModeSubPanel(
                    selectedProfile = uiState.nightProfile,
                    stabilityScore = uiState.telemetry.stabilityScore,
                    supportsHardwareNight = uiState.capabilities.supportsNightExtension,
                    onSelectProfile = cameraViewModel::selectNightProfile,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            AnimatedVisibility(visible = uiState.mode == CaptureMode.PORTRAIT || uiState.mode == CaptureMode.PRO_SELFIE) {
                PortraitControlSubPanel(
                    bokeh = uiState.portraitBokehStrength,
                    faceLight = uiState.portraitFaceLight,
                    skinSmooth = uiState.portraitSkinSmooth,
                    onUpdate = cameraViewModel::updatePortraitParams,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            AnimatedVisibility(visible = uiState.mode == CaptureMode.VIDEO) {
                VideoControlSubPanel(
                    video = uiState.videoSettings,
                    caps = uiState.capabilities,
                    hasAudioPermission = permissions.hasAudioPermission,
                    audioAmplitude = uiState.audioAmplitude,
                    isRecording = uiState.isRecordingVideo,
                    onRequestAudio = permissions.requestAudioPermission,
                    onUpdateVideo = cameraViewModel::updateVideoSettings,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            AnimatedVisibility(visible = uiState.showQuickFilters) {
                QuickFilterStrip(
                    activeFilterId = uiState.activeFilter?.id,
                    intensity = uiState.activeFilterIntensity,
                    onSelect = cameraViewModel::selectQuickFilter,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            // Authentic iOS Camera Circular Lens & Optical Zoom Selector Bar
            Row(
                modifier = Modifier
                    .background(Color(0x99000000), CircleShape)
                    .border(0.6.dp, BezelHairline, CircleShape)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val backLenses = uiState.availableLenses.filter { !it.isFront }
                backLenses.forEach { lens ->
                    val selected = uiState.selectedLens?.cameraId == lens.cameraId && abs(uiState.zoomRatio - 1f) < 0.15f
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (selected) Color(0xCC1C1C1E) else Color(0x661C1C1E))
                            .border(
                                if (selected) 1.dp else 0.dp,
                                if (selected) AmberPro else Color.Transparent,
                                CircleShape
                            )
                            .clickable {
                                performHaptic(HapticFeedbackType.TextHandleMove)
                                cameraViewModel.selectLens(lens)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = lens.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontFeatureSettings = "tnum",
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (selected) AmberPro else Color.White.copy(alpha = 0.9f),
                            fontSize = 10.sp
                        )
                    }
                }
                if (uiState.capabilities.maxZoomRatio >= 2f) {
                    val z2Selected = abs(uiState.zoomRatio - 2f) < 0.2f
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (z2Selected) Color(0xCC1C1C1E) else Color(0x661C1C1E))
                            .border(
                                if (z2Selected) 1.dp else 0.dp,
                                if (z2Selected) AmberPro else Color.Transparent,
                                CircleShape
                            )
                            .clickable {
                                performHaptic(HapticFeedbackType.TextHandleMove)
                                cameraViewModel.setZoom(2f)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (z2Selected) "2×" else "2",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = if (z2Selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (z2Selected) AmberPro else Color.White.copy(alpha = 0.9f),
                            fontSize = 10.sp
                        )
                    }
                }
                if (uiState.capabilities.maxZoomRatio >= 4f) {
                    val z5Selected = uiState.zoomRatio >= 3.5f
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (z5Selected) Color(0xCC1C1C1E) else Color(0x661C1C1E))
                            .border(
                                if (z5Selected) 1.dp else 0.dp,
                                if (z5Selected) AmberPro else Color.Transparent,
                                CircleShape
                            )
                            .clickable {
                                performHaptic(HapticFeedbackType.TextHandleMove)
                                cameraViewModel.setZoom(uiState.capabilities.maxZoomRatio.coerceAtMost(5f), aiSuperRes = true)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${uiState.capabilities.maxZoomRatio.roundToInt().coerceAtMost(5)}×",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = if (z5Selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (z5Selected) AmberPro else Color.White.copy(alpha = 0.9f),
                            fontSize = 10.sp
                        )
                    }
                }
                val zoomTypeLabel = when (uiState.zoomType) {
                    ZoomType.OPTICAL -> "OPT"
                    ZoomType.DIGITAL -> "DIG"
                    ZoomType.AI_SUPER_RES -> "SR"
                }
                Text(
                    text = String.format(Locale.US, "%.1f× %s", uiState.zoomRatio, zoomTypeLabel),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontFeatureSettings = "tnum"
                    ),
                    color = AmberPro.copy(alpha = 0.9f),
                    fontSize = 10.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = abs(uiState.zoomRatio - 1f) > 0.08f) {
                            performHaptic(HapticFeedbackType.TextHandleMove)
                            cameraViewModel.setZoom(1f, aiSuperRes = false)
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            val defaultBarModes = remember(uiState.capabilities.supportsRawDng) {
                buildSet {
                    add(CaptureMode.VIDEO)
                    add(CaptureMode.SMART_AUTO)
                    add(CaptureMode.PORTRAIT)
                    add(CaptureMode.NIGHT)
                    add(CaptureMode.PRO)
                    if (uiState.capabilities.supportsRawDng) add(CaptureMode.RAW)
                    add(CaptureMode.HDR)
                    add(CaptureMode.PANORAMA)
                }
            }
            val primaryModes = remember(uiState.mode, uiState.capabilities.supportsRawDng) {
                val base = mutableListOf(
                    CaptureMode.VIDEO,
                    CaptureMode.SMART_AUTO,
                    CaptureMode.PORTRAIT,
                    CaptureMode.NIGHT,
                    CaptureMode.PRO
                )
                if (uiState.capabilities.supportsRawDng) base.add(CaptureMode.RAW)
                base.add(CaptureMode.HDR)
                base.add(CaptureMode.PANORAMA)
                if (uiState.mode !in base) base.add(2, uiState.mode)
                base.toList()
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                items(primaryModes, key = { it.name }) { mode ->
                    val selected = uiState.mode == mode
                    val tag = if (uiState.showSceneDrawer && mode !in defaultBarModes) {
                        "active_extra_mode"
                    } else {
                        "mode_${mode.name.lowercase()}"
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) AmberPro.copy(alpha = 0.14f) else Color.Transparent)
                            .clickable {
                                performHaptic(HapticFeedbackType.TextHandleMove)
                                cameraViewModel.selectMode(mode)
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .testTag(tag)
                    ) {
                        Text(
                            text = mode.shortLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                letterSpacing = 0.7.sp
                            ),
                            color = if (selected) AmberPro else Color.White.copy(alpha = 0.68f),
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 11.sp
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .width(if (selected) 16.dp else 0.dp)
                                .height(2.dp)
                                .background(AmberPro, CircleShape)
                        )
                    }
                }
                item(key = "more_scenes_pill") {
                    val drawerOpen = uiState.showSceneDrawer
                    Text(
                        text = if (drawerOpen) "ESCENAS ▴" else "MÁS ESCENAS ▾",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = if (drawerOpen) SapphireBlue else Color.White.copy(alpha = 0.85f),
                        fontSize = 10.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (drawerOpen) SapphireBlue.copy(alpha = 0.2f) else AnodizedButtonBg.copy(alpha = 0.7f))
                            .border(0.75.dp, if (drawerOpen) SapphireBlue else BezelHairline, RoundedCornerShape(10.dp))
                            .clickable {
                                performHaptic(HapticFeedbackType.TextHandleMove)
                                cameraViewModel.toggleSceneDrawer()
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("camera_scenes_drawer_button")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Main Pro Shutter Deck
            val isVideo = uiState.mode == CaptureMode.VIDEO
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Gallery Thumbnail + Quick Edit shortcut
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(AnodizedButtonBg)
                            .border(1.2.dp, if (uiState.lastCapturedUri != null) Color.White.copy(alpha = 0.72f) else BezelBright, RoundedCornerShape(12.dp))
                            .clickable {
                                performHaptic(HapticFeedbackType.TextHandleMove)
                                onOpenGallery()
                            }
                            .testTag("camera_gallery_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        val capturedUri = uiState.lastCapturedUri
                        if (capturedUri != null && uiState.lastCapturedIsVideo) {
                            val videoThumb = rememberVideoThumbnail(capturedUri.toString(), maxDim = 256)
                            if (videoThumb != null) {
                                Image(
                                    bitmap = videoThumb.asImageBitmap(),
                                    contentDescription = "Último vídeo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(Icons.Default.Videocam, contentDescription = "Último vídeo", tint = Color.White)
                            }
                            Icon(
                                Icons.Default.Videocam,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(3.dp)
                                    .size(14.dp)
                                    .background(PanelGlassStrong, RoundedCornerShape(4.dp))
                                    .padding(1.5.dp)
                            )
                        } else if (capturedUri != null) {
                            Image(
                                painter = rememberAsyncImagePainter(capturedUri),
                                contentDescription = "Última captura",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = "Galería", tint = Color.White)
                        }
                    }
                    if (uiState.lastCapturedUri != null && !uiState.lastCapturedIsVideo && !(isVideo && uiState.isRecordingVideo)) {
                        IconButton(
                            onClick = { onOpenEditor(uiState.lastCapturedUri) },
                            modifier = Modifier
                                .size(38.dp)
                                .background(ElectricViolet.copy(alpha = 0.24f), CircleShape)
                                .border(0.9.dp, ElectricViolet.copy(alpha = 0.7f), CircleShape)
                                .testTag("camera_quick_edit_button")
                        ) {
                            Icon(
                                Icons.Default.AutoAwesome,
                                contentDescription = "Editar última foto",
                                tint = ElectricViolet,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Quick LUT Filters anodized circle
                IconButton(
                    onClick = {
                        performHaptic(HapticFeedbackType.TextHandleMove)
                        cameraViewModel.toggleQuickFilters()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            if (uiState.activeFilter != null || uiState.showQuickFilters) ElectricViolet.copy(alpha = 0.24f) else AnodizedButtonBg,
                            CircleShape
                        )
                        .border(
                            0.85.dp,
                            if (uiState.activeFilter != null || uiState.showQuickFilters) ElectricViolet else BezelHairline,
                            CircleShape
                        )
                        .testTag("quick_filters_button")
                ) {
                    Icon(
                        Icons.Default.FilterVintage,
                        contentDescription = "Filtros rápidos",
                        tint = if (uiState.activeFilter != null || uiState.showQuickFilters) ElectricViolet else Color.White
                    )
                }

                // Leica / Cinema Knurled Concentric Mechanical Shutter Button
                val shutterColor by animateColorAsState(
                    targetValue = when {
                        isVideo -> CinemaRecRed
                        uiState.mode == CaptureMode.NIGHT || uiState.mode == CaptureMode.NIGHT_TRIPOD -> SapphireBlue
                        uiState.mode == CaptureMode.PRO || uiState.mode == CaptureMode.RAW -> AmberPro
                        else -> Color.White
                    },
                    animationSpec = tween(durationMillis = glass.animDurationMs(220)),
                    label = "shutterColor"
                )
                val innerRadius by animateDpAsState(
                    targetValue = if (isVideo && uiState.isRecordingVideo) 9.dp else 32.dp,
                    animationSpec = tween(durationMillis = glass.animDurationMs(180)),
                    label = "shutterShape"
                )
                val innerSize by animateDpAsState(
                    targetValue = if (isVideo && uiState.isRecordingVideo) 30.dp else 58.dp,
                    animationSpec = tween(durationMillis = glass.animDurationMs(180)),
                    label = "shutterSize"
                )

                Box(
                    modifier = Modifier
                        .size(82.dp)
                        .pointerInput(uiState.mode, appSettings) {
                            detectTapGestures(
                                onTap = {
                                    performHaptic(HapticFeedbackType.LongPress)
                                    cameraViewModel.onShutterPressed(appSettings)
                                },
                                onLongPress = {
                                    if (!isVideo) {
                                        performHaptic(HapticFeedbackType.LongPress)
                                        cameraViewModel.startBurstHold(appSettings)
                                    }
                                },
                                onPress = {
                                    tryAwaitRelease()
                                    cameraViewModel.stopBurstHold()
                                }
                            )
                        }
                        .testTag("shutter_button"),
                    contentAlignment = Alignment.Center
                ) {
                    // Machined outer knurled ring on Canvas
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val radius = size.minDimension / 2f - 3.dp.toPx()
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        drawCircle(
                            color = Color.White.copy(alpha = 0.88f),
                            radius = radius,
                            center = Offset(cx, cy),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.4.dp.toPx())
                        )
                        // Subtle machined radial notches around outer bezel
                        val notches = 24
                        for (i in 0 until notches) {
                            val angle = (2.0 * PI * i / notches)
                            val rIn = radius - 3.5.dp.toPx()
                            val rOut = radius
                            drawLine(
                                color = Color.White.copy(alpha = 0.42f),
                                start = Offset(cx + (rIn * cos(angle)).toFloat(), cy + (rIn * sin(angle)).toFloat()),
                                end = Offset(cx + (rOut * cos(angle)).toFloat(), cy + (rOut * sin(angle)).toFloat()),
                                strokeWidth = 1.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(innerSize)
                            .background(shutterColor, RoundedCornerShape(innerRadius))
                            .border(1.dp, Color.Black.copy(alpha = 0.25f), RoundedCornerShape(innerRadius))
                    )
                }

                // Video Pause/Resume OR Always-accessible Pro Controls Dial Toggle
                if (isVideo && uiState.isRecordingVideo) {
                    IconButton(
                        onClick = {
                            performHaptic(HapticFeedbackType.TextHandleMove)
                            cameraViewModel.togglePauseVideo()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .background(AmberPro.copy(alpha = 0.2f), CircleShape)
                            .border(0.9.dp, AmberPro, CircleShape)
                            .testTag("pause_video_button")
                    ) {
                        Icon(
                            if (uiState.isVideoPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = "Pausar/Reanudar vídeo",
                            tint = AmberPro
                        )
                    }
                } else {
                    IconButton(
                        onClick = {
                            performHaptic(HapticFeedbackType.TextHandleMove)
                            cameraViewModel.toggleProDrawer()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .background(
                                if (uiState.showProDrawer) SapphireBlue.copy(alpha = 0.22f) else AnodizedButtonBg,
                                CircleShape
                            )
                            .border(
                                0.85.dp,
                                if (uiState.showProDrawer) SapphireBlue else BezelHairline,
                                CircleShape
                            )
                            .testTag("camera_pro_or_edit_button")
                    ) {
                        Icon(
                            Icons.Default.Tune,
                            contentDescription = "Controles manuales PRO",
                            tint = if (uiState.showProDrawer) SapphireBlue else Color.White
                        )
                    }
                }

                // Switch Front / Back Camera anodized button
                IconButton(
                    onClick = {
                        performHaptic(HapticFeedbackType.TextHandleMove)
                        cameraViewModel.switchFrontBack()
                    },
                    modifier = Modifier
                        .size(50.dp)
                        .background(AnodizedButtonBg, CircleShape)
                        .border(0.9.dp, BezelHairline, CircleShape)
                        .testTag("switch_camera_button")
                ) {
                    Icon(Icons.Default.Cameraswitch, contentDescription = "Cambiar cámara frontal/trasera", tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun QuickFilterStrip(
    activeFilterId: String?,
    intensity: Float,
    onSelect: (com.example.domain.model.FilterDefinition?, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(PanelGlassStrong, RoundedCornerShape(16.dp))
            .border(0.8.dp, BezelHairline, RoundedCornerShape(16.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "LUT Y PERFILES DE COLOR EN VIVO",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
            color = Color.White.copy(alpha = 0.72f),
            fontSize = 9.sp
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            ProHardwarePill(
                label = "Original",
                selected = activeFilterId == null,
                onClick = { onSelect(null, intensity) },
                accentColor = SapphireBlue,
                onDarkCanvas = true
            )
            FilterLibrary.builtInFilters.take(18).forEach { filter ->
                val badge = if (filter.isMonochrome) "B&W" else if (filter.temperature > 0.1f) "CAL" else if (filter.temperature < -0.1f) "FRÍO" else null
                ProHardwarePill(
                    label = filter.name,
                    badgeText = badge,
                    selected = activeFilterId == filter.id,
                    onClick = { onSelect(filter, intensity) },
                    accentColor = ElectricViolet,
                    onDarkCanvas = true
                )
            }
        }
        if (activeFilterId != null) {
            ProTactileSlider(
                label = "Intensidad LUT",
                value = intensity,
                valueRange = 0f..1f,
                neutralValue = 0.85f,
                valueFormatter = { "${(it * 100).roundToInt()}%" },
                accentColor = ElectricViolet,
                onValueChange = { v ->
                    val f = FilterLibrary.builtInFilters.find { it.id == activeFilterId }
                    onSelect(f, v)
                }
            )
        }
    }
}

@Composable
private fun SceneAndCreativeModesDrawer(
    activeMode: CaptureMode,
    onSelectMode: (CaptureMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val smartScenes = listOf(
        CaptureMode.LANDSCAPE,
        CaptureMode.MACRO,
        CaptureMode.FOOD,
        CaptureMode.PETS,
        CaptureMode.SPORTS,
        CaptureMode.DOCUMENT,
        CaptureMode.PRODUCT,
        CaptureMode.PRO_SELFIE
    )
    val computationalModes = listOf(
        CaptureMode.MONOCHROME,
        CaptureMode.BURST,
        CaptureMode.MULTI_EXPOSURE,
        CaptureMode.LONG_EXPOSURE,
        CaptureMode.NIGHT_TRIPOD,
        CaptureMode.MIRROR
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(PanelGlassStrong, RoundedCornerShape(16.dp))
            .border(0.8.dp, BezelHairline, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "ESCENAS INTELIGENTES",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
            color = SapphireBlue,
            fontSize = 9.sp
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            smartScenes.forEach { m ->
                ProHardwarePill(
                    label = m.shortLabel,
                    selected = activeMode == m,
                    onClick = { onSelectMode(m) },
                    accentColor = SapphireBlue,
                    onDarkCanvas = true,
                    modifier = Modifier.testTag("mode_${m.name.lowercase()}")
                )
            }
        }
        Text(
            text = "COMPUTACIONAL Y LARGA EXPOSICIÓN",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
            color = ElectricViolet,
            fontSize = 9.sp
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            computationalModes.forEach { m ->
                ProHardwarePill(
                    label = m.shortLabel,
                    selected = activeMode == m,
                    onClick = { onSelectMode(m) },
                    accentColor = ElectricViolet,
                    onDarkCanvas = true,
                    modifier = Modifier.testTag("mode_${m.name.lowercase()}")
                )
            }
        }
    }
}
