package com.example.ui.camera

import android.net.Uri
import android.view.ViewGroup
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.rememberAsyncImagePainter
import com.example.camera.CameraViewModel
import com.example.core.OutputImageFormat
import com.example.data.local.preferences.LuminaAppSettings
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.CaptureMode
import com.example.domain.model.FlashModeOption
import com.example.domain.model.GridOverlayType
import com.example.domain.model.ZoomType
import com.example.filters.FilterLibrary
import com.example.permissions.rememberCameraPermissionState
import com.example.ui.theme.AmberPro
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PanelGlass
import com.example.ui.theme.SapphireBlue
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun CameraScreen(
    cameraViewModel: CameraViewModel,
    appSettings: LuminaAppSettings,
    onOpenGallery: () -> Unit,
    onOpenEditor: (Uri?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by cameraViewModel.uiState.collectAsStateWithLifecycle()
    val permissions = rememberCameraPermissionState(context)

    if (!permissions.hasCameraPermission) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(ObsidianBlack)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Default.CameraAlt,
                    contentDescription = null,
                    tint = ElectricViolet,
                    modifier = Modifier.size(64.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    "Acceso a la cámara requerido",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Lumina AI Camera Pro necesita permiso de cámara para activar el visor en tiempo real, los controles PRO y la captura de fotografías y vídeo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f)
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = permissions.requestCameraPermission,
                    modifier = Modifier.testTag("grant_camera_permission_button")
                ) {
                    Text("Permitir Cámara")
                }
            }
        }
        return
    }

    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var bindTrigger by remember { mutableIntStateOf(0) }
    var containerW by remember { mutableFloatStateOf(1f) }
    var containerH by remember { mutableFloatStateOf(1f) }
    var showResolutionMenu by remember { mutableStateOf(false) }

    LaunchedEffect(bindTrigger, lifecycleOwner, previewViewRef) {
        val pv = previewViewRef ?: return@LaunchedEffect
        cameraViewModel.bindToLifecycle(lifecycleOwner, pv) {
            bindTrigger++
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .onSizeChanged {
                containerW = it.width.toFloat().coerceAtLeast(1f)
                containerH = it.height.toFloat().coerceAtLeast(1f)
            }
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
                            cameraViewModel.tapToFocus(pv, offset.x, offset.y, containerW, containerH, lock = false)
                        }
                    },
                    onLongPress = { offset ->
                        previewViewRef?.let { pv ->
                            cameraViewModel.tapToFocus(pv, offset.x, offset.y, containerW, containerH, lock = true)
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
                            cameraViewModel.selectMode(modes[nextIdx])
                        }
                    }
                )
            }

        Box(modifier = previewModifier.clip(RoundedCornerShape(4.dp))) {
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

            // Live Filter color tint feedback overlay when a quick filter is active
            uiState.activeFilter?.let { filter ->
                val tintColor = when {
                    filter.isMonochrome -> Color.Gray.copy(alpha = 0.25f * uiState.activeFilterIntensity)
                    filter.temperature > 0.1f -> Color(0xFFFFA726).copy(alpha = 0.12f * uiState.activeFilterIntensity)
                    filter.temperature < -0.1f -> Color(0xFF38BDF8).copy(alpha = 0.14f * uiState.activeFilterIntensity)
                    else -> ElectricViolet.copy(alpha = 0.08f * uiState.activeFilterIntensity)
                }
                Box(modifier = Modifier.fillMaxSize().background(tintColor))
            }

            CompositionGridOverlay(gridType = uiState.gridOverlay)
            FocusReticleOverlay(
                focusPointNormalized = uiState.focusPointNormalized,
                isLocked = uiState.focusLocked,
                containerWidthPx = containerW,
                containerHeightPx = containerH
            )
        }

        // Electronic Horizon Level
        if (appSettings.horizonLevelEnabled) {
            ElectronicHorizonLevel(
                rollDegrees = uiState.telemetry.horizonRollDegrees,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Top Control Bar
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
                    .background(PanelGlass, RoundedCornerShape(18.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { cameraViewModel.cycleFlashMode() },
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
                        tint = if (uiState.flashMode == FlashModeOption.OFF) Color.White else AmberPro
                    )
                }

                IconButton(
                    onClick = { cameraViewModel.cycleTimer() },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("timer_button")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Timer,
                            contentDescription = "Temporizador ${uiState.timerOption.label}",
                            tint = if (uiState.timerOption.seconds > 0) SapphireBlue else Color.White
                        )
                        if (uiState.timerOption.seconds > 0) {
                            Text(uiState.timerOption.label, style = MaterialTheme.typography.labelSmall, color = SapphireBlue, fontSize = 10.sp)
                        }
                    }
                }

                // Aspect ratio cycle pill
                val ratios = AspectRatioOption.entries
                Text(
                    text = uiState.aspectRatio.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            val next = ratios[(ratios.indexOf(uiState.aspectRatio) + 1) % ratios.size]
                            cameraViewModel.setAspectRatio(next)
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("aspect_ratio_button")
                )

                // Resolution & Format badge dropdown
                Box {
                    val resText = uiState.selectedResolution?.let {
                        val mp = (it.width * it.height) / 1_000_000f
                        String.format(Locale.US, "%.0fMP %s", mp.coerceAtLeast(1f), uiState.outputFormat.extension.uppercase())
                    } ?: uiState.outputFormat.extension.uppercase()

                    Text(
                        text = resText,
                        style = MaterialTheme.typography.labelSmall,
                        color = SapphireBlue,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showResolutionMenu = true }
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                            .testTag("resolution_format_button")
                    )

                    DropdownMenu(expanded = showResolutionMenu, onDismissRequest = { showResolutionMenu = false }) {
                        uiState.capabilities.supportedJpegSizes.forEach { sz ->
                            val mp = (sz.width * sz.height) / 1_000_000f
                            DropdownMenuItem(
                                text = { Text("${sz.width}×${sz.height} (${String.format(Locale.US, "%.1f MP", mp)})") },
                                onClick = {
                                    cameraViewModel.setOutputResolution(sz)
                                    showResolutionMenu = false
                                }
                            )
                        }
                        OutputImageFormat.entries.forEach { fmt ->
                            val allowed = when (fmt) {
                                OutputImageFormat.DNG, OutputImageFormat.RAW_PLUS_JPEG -> uiState.capabilities.supportsRawDng
                                else -> true
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(if (allowed) "Formato: ${fmt.label}" else "${fmt.label} (No soportado por sensor)")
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

                // Grid & Tools menu
                Box {
                    IconButton(
                        onClick = { cameraViewModel.toggleGridMenu() },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("grid_menu_button")
                    ) {
                        Icon(Icons.Default.GridOn, contentDescription = "Rejilla", tint = Color.White)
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
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Secondary Telemetry Strip: Storage + Histogram + Video REC badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .background(PanelGlass, RoundedCornerShape(10.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Libre: ${uiState.storageStatus.formattedFree}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 10.sp
                        )
                        uiState.deviceProfile?.let { dev ->
                            if (dev.isThermalThrottled) {
                                Text(
                                    text = " • Temp ${dev.thermalSeverityLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberPro,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }

                    if (uiState.isRecordingVideo) {
                        val secs = uiState.recordingDurationMs / 1000L
                        val mm = secs / 60
                        val ss = secs % 60
                        Row(
                            modifier = Modifier
                                .background(CrimsonAlert, RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.size(8.dp).background(Color.White, CircleShape))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = String.format(Locale.US, "REC %02d:%02d", mm, ss),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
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
            Box(modifier = Modifier.align(Alignment.Center)) {
                Text(
                    text = "${uiState.countdownRemainingSec}",
                    style = MaterialTheme.typography.displaySmall.copy(fontSize = 72.sp),
                    color = Color.White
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
                        if (uiState.errorBanner != null) CrimsonAlert.copy(alpha = 0.9f) else PanelGlass,
                        RoundedCornerShape(14.dp)
                    )
                    .clickable { cameraViewModel.clearBanners() }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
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
                        colors = listOf(Color.Transparent, ObsidianBlack.copy(alpha = 0.88f), ObsidianBlack)
                    )
                )
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Contextual Mode Panels (PRO, Night, Portrait, Video, Quick Filters)
            AnimatedVisibility(visible = uiState.showProDrawer || uiState.mode == CaptureMode.PRO) {
                ProManualControlDeck(
                    pro = uiState.proSettings,
                    caps = uiState.capabilities,
                    telemetry = uiState.telemetry,
                    onUpdatePro = cameraViewModel::updateProSettings,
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

            // Lens & Zoom Bar (Optical vs Digital vs AI SuperRes)
            Row(
                modifier = Modifier
                    .background(PanelGlass, RoundedCornerShape(20.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val backLenses = uiState.availableLenses.filter { !it.isFront }
                backLenses.forEach { lens ->
                    val selected = uiState.selectedLens?.cameraId == lens.cameraId && abs(uiState.zoomRatio - 1f) < 0.15f
                    Text(
                        text = lens.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) AmberPro else Color.White.copy(alpha = 0.8f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) Color.White.copy(alpha = 0.12f) else Color.Transparent)
                            .clickable { cameraViewModel.selectLens(lens) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                if (uiState.capabilities.maxZoomRatio >= 2f) {
                    val z2Selected = abs(uiState.zoomRatio - 2f) < 0.2f
                    Text(
                        text = "2x",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (z2Selected) AmberPro else Color.White.copy(alpha = 0.8f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { cameraViewModel.setZoom(2f) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                if (uiState.capabilities.maxZoomRatio >= 4f) {
                    val z5Selected = uiState.zoomRatio >= 3.5f
                    Text(
                        text = "${uiState.capabilities.maxZoomRatio.roundToInt().coerceAtMost(5)}x IA",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (z5Selected) SapphireBlue else Color.White.copy(alpha = 0.8f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { cameraViewModel.setZoom(uiState.capabilities.maxZoomRatio.coerceAtMost(5f), aiSuperRes = true) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                val zoomTypeLabel = when (uiState.zoomType) {
                    ZoomType.OPTICAL -> "Óptico"
                    ZoomType.DIGITAL -> "Digital"
                    ZoomType.AI_SUPER_RES -> "IA"
                }
                Text(
                    text = String.format(Locale.US, "%.1fx %s", uiState.zoomRatio, zoomTypeLabel),
                    style = MaterialTheme.typography.labelSmall,
                    color = SapphireBlue,
                    fontSize = 10.sp
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Mode Selector Carousel
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(CaptureMode.entries, key = { it.name }) { mode ->
                    val selected = uiState.mode == mode
                    Text(
                        text = mode.shortLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) AmberPro else Color.White.copy(alpha = 0.72f),
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) Color.White.copy(alpha = 0.1f) else Color.Transparent)
                            .clickable { cameraViewModel.selectMode(mode) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("mode_${mode.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Main Shutter Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Gallery Thumbnail / Editor Quick Jump
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .border(1.5.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                        .clickable { onOpenGallery() }
                        .testTag("camera_gallery_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (uiState.lastCapturedUri != null) {
                        Image(
                            painter = rememberAsyncImagePainter(uiState.lastCapturedUri),
                            contentDescription = "Última captura",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = "Galería", tint = Color.White)
                    }
                }

                // Quick Filters toggle
                IconButton(
                    onClick = { cameraViewModel.toggleQuickFilters() },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("quick_filters_button")
                ) {
                    Icon(
                        Icons.Default.FilterVintage,
                        contentDescription = "Filtros rápidos",
                        tint = if (uiState.activeFilter != null || uiState.showQuickFilters) ElectricViolet else Color.White
                    )
                }

                // Big Accessible Shutter Button (Supports Tap + Long-Press Burst + Video Recording morph)
                val isVideo = uiState.mode == CaptureMode.VIDEO
                val shutterColor by animateColorAsState(
                    targetValue = when {
                        isVideo && uiState.isRecordingVideo -> CrimsonAlert
                        isVideo -> CrimsonAlert
                        uiState.mode == CaptureMode.NIGHT -> SapphireBlue
                        else -> Color.White
                    },
                    label = "shutterColor"
                )
                val innerRadius by animateDpAsState(
                    targetValue = if (isVideo && uiState.isRecordingVideo) 8.dp else 32.dp,
                    label = "shutterShape"
                )
                val innerSize by animateDpAsState(
                    targetValue = if (isVideo && uiState.isRecordingVideo) 30.dp else 62.dp,
                    label = "shutterSize"
                )

                Box(
                    modifier = Modifier
                        .size(78.dp)
                        .border(3.5.dp, Color.White, CircleShape)
                        .padding(5.dp)
                        .pointerInput(uiState.mode, appSettings) {
                            detectTapGestures(
                                onTap = { cameraViewModel.onShutterPressed(appSettings) },
                                onLongPress = {
                                    if (!isVideo) cameraViewModel.startBurstHold(appSettings)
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
                    Box(
                        modifier = Modifier
                            .size(innerSize)
                            .background(shutterColor, RoundedCornerShape(innerRadius))
                    )
                }

                // Video Pause/Resume OR Pro Controls Toggle
                if (isVideo && uiState.isRecordingVideo) {
                    IconButton(
                        onClick = { cameraViewModel.togglePauseVideo() },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("pause_video_button")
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
                            if (uiState.lastCapturedUri != null) {
                                onOpenEditor(uiState.lastCapturedUri)
                            } else {
                                cameraViewModel.toggleProDrawer()
                            }
                        },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("camera_pro_or_edit_button")
                    ) {
                        Icon(
                            if (uiState.lastCapturedUri != null) Icons.Default.AutoAwesome else Icons.Default.Tune,
                            contentDescription = "Editar / Pro",
                            tint = if (uiState.showProDrawer) SapphireBlue else Color.White
                        )
                    }
                }

                // Switch Front / Back Camera
                IconButton(
                    onClick = { cameraViewModel.switchFrontBack() },
                    modifier = Modifier
                        .size(50.dp)
                        .background(Color.White.copy(alpha = 0.12f), CircleShape)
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
            .background(PanelGlass, RoundedCornerShape(16.dp))
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = activeFilterId == null,
                onClick = { onSelect(null, intensity) },
                label = { Text("Original", fontSize = 11.sp) }
            )
            FilterLibrary.builtInFilters.take(18).forEach { filter ->
                FilterChip(
                    selected = activeFilterId == filter.id,
                    onClick = { onSelect(filter, intensity) },
                    label = { Text(filter.name, fontSize = 11.sp) }
                )
            }
        }
        if (activeFilterId != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Intensidad ${(intensity * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Slider(
                    value = intensity,
                    onValueChange = { v ->
                        val f = FilterLibrary.builtInFilters.find { it.id == activeFilterId }
                        onSelect(f, v)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
