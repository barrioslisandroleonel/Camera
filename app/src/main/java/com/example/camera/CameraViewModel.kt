package com.example.camera

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Size
import androidx.camera.view.PreviewView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.example.capture.CameraController
import com.example.core.DeviceResourceProfile
import com.example.core.MemoryOptimizer
import com.example.core.OutputImageFormat
import com.example.core.StorageManager
import com.example.core.StorageStatus
import com.example.data.local.preferences.LuminaAppSettings
import com.example.data.local.preferences.LuminaPreferencesRepository
import com.example.data.repository.MediaRepository
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.CameraLensInfo
import com.example.domain.model.CaptureMode
import com.example.domain.model.FilterDefinition
import com.example.domain.model.FlashModeOption
import com.example.domain.model.GridOverlayType
import com.example.domain.model.HardwareCapabilities
import com.example.domain.model.LiveTelemetry
import com.example.domain.model.NightProfile
import com.example.domain.model.ProManualSettings
import com.example.domain.model.TimerOption
import com.example.domain.model.UserCameraProfile
import com.example.domain.model.VideoSettingsState
import com.example.domain.model.ZoomType
import com.example.filters.FilterLibrary
import com.example.image_processing.ComputationalProcessor
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

data class CameraUiState(
    val availableLenses: List<CameraLensInfo> = emptyList(),
    val selectedLens: CameraLensInfo? = null,
    val useFrontCamera: Boolean = false,
    val mode: CaptureMode = CaptureMode.SMART_AUTO,
    val flashMode: FlashModeOption = FlashModeOption.AUTO,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_4_3,
    val gridOverlay: GridOverlayType = GridOverlayType.RULE_OF_THIRDS,
    val timerOption: TimerOption = TimerOption.OFF,
    val countdownRemainingSec: Int = 0,
    val zoomRatio: Float = 1.0f,
    val zoomType: ZoomType = ZoomType.OPTICAL,
    val aiSuperResZoomEnabled: Boolean = false,
    val capabilities: HardwareCapabilities = HardwareCapabilities(),
    val selectedResolution: Size? = null,
    val outputFormat: OutputImageFormat = OutputImageFormat.JPEG,
    val proSettings: ProManualSettings = ProManualSettings(),
    val videoSettings: VideoSettingsState = VideoSettingsState(),
    val nightProfile: NightProfile = NightProfile.AUTO_NIGHT,
    val portraitBokehStrength: Float = 0.55f,
    val portraitFaceLight: Float = 0.25f,
    val portraitSkinSmooth: Float = 0.2f,
    val activeFilter: FilterDefinition? = null,
    val activeFilterIntensity: Float = 0.85f,
    val telemetry: LiveTelemetry = LiveTelemetry(),
    val storageStatus: StorageStatus = StorageStatus(0L, 0L, "--", 0),
    val deviceProfile: DeviceResourceProfile? = null,
    val isCapturing: Boolean = false,
    val captureProgressLabel: String? = null,
    val multiExposureFirstBitmap: Bitmap? = null,
    val panoramaStrips: List<Bitmap> = emptyList(),
    val isRecordingVideo: Boolean = false,
    val isVideoPaused: Boolean = false,
    val recordingDurationMs: Long = 0L,
    val audioAmplitude: Double = 0.0,
    val lastCapturedUri: Uri? = null,
    val statusBanner: String? = null,
    val errorBanner: String? = null,
    val showQuickFilters: Boolean = false,
    val showProDrawer: Boolean = false,
    val showGridAndToolsMenu: Boolean = false,
    val focusPointNormalized: Pair<Float, Float>? = null,
    val focusLocked: Boolean = false
)

class CameraViewModel(
    application: Application,
    private val preferencesRepo: LuminaPreferencesRepository,
    private val mediaRepo: MediaRepository
) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val controller = CameraController(appContext)
    private val horizonMonitor = SensorHorizonMonitor(appContext)

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null
    private var burstJob: Job? = null
    private var bindJob: Job? = null
    private var rebindCallback: (() -> Unit)? = null

    init {
        refreshSystemStats()
        viewModelScope.launch {
            val lenses = HardwareCapabilityInspector.discoverAvailableLenses(appContext)
            val backMain = lenses.firstOrNull { !it.isFront && abs(it.zoomEquivalent - 1f) < 0.2f }
                ?: lenses.firstOrNull { !it.isFront }
            _uiState.update { it.copy(availableLenses = lenses, selectedLens = backMain) }
        }
        viewModelScope.launch {
            horizonMonitor.observeHorizon().collect { h ->
                _uiState.update { state ->
                    state.copy(
                        telemetry = state.telemetry.copy(
                            horizonRollDegrees = h.rollDegrees,
                            horizonPitchDegrees = h.pitchDegrees,
                            stabilityScore = h.stabilityScore
                        )
                    )
                }
            }
        }
        viewModelScope.launch {
            preferencesRepo.settingsFlow.collect { prefs ->
                _uiState.update { state ->
                    state.copy(
                        aspectRatio = prefs.aspectRatio,
                        gridOverlay = prefs.gridOverlay,
                        outputFormat = prefs.outputFormat,
                        videoSettings = state.videoSettings.copy(
                            quality = prefs.videoQuality,
                            fps = prefs.videoFps,
                            bitrateMbps = prefs.videoBitrateMbps,
                            codec = prefs.videoCodec,
                            stabilizationEnabled = prefs.videoStabilization,
                            audioEnabled = prefs.videoAudioEnabled
                        )
                    )
                }
            }
        }
    }

    fun refreshSystemStats() {
        val storage = StorageManager.queryAvailableStorage(appContext)
        val profile = MemoryOptimizer.inspectDeviceProfile(appContext)
        _uiState.update { it.copy(storageStatus = storage, deviceProfile = profile) }
    }

    fun bindToLifecycle(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        onRebindNeeded: () -> Unit
    ) {
        rebindCallback = onRebindNeeded
        val state = _uiState.value
        bindJob?.cancel()
        bindJob = viewModelScope.launch {
            try {
                val caps = controller.bindCamera(
                    lifecycleOwner = lifecycleOwner,
                    previewView = previewView,
                    selectedLens = state.selectedLens,
                    useFrontCamera = state.useFrontCamera,
                    mode = state.mode,
                    aspectRatio = state.aspectRatio,
                    selectedResolution = state.selectedResolution,
                    flashMode = state.flashMode,
                    proSettings = state.proSettings,
                    videoSettings = state.videoSettings,
                    onTelemetry = { t ->
                        _uiState.update { cur ->
                            cur.copy(
                                telemetry = t.copy(
                                    horizonRollDegrees = cur.telemetry.horizonRollDegrees,
                                    horizonPitchDegrees = cur.telemetry.horizonPitchDegrees,
                                    stabilityScore = cur.telemetry.stabilityScore
                                )
                            )
                        }
                    }
                )
                _uiState.update {
                    it.copy(
                        capabilities = caps,
                        selectedResolution = it.selectedResolution ?: caps.supportedJpegSizes.firstOrNull(),
                        errorBanner = null
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(errorBanner = e.localizedMessage ?: "No se pudo inicializar la cámara.")
                }
            }
        }
    }

    fun switchFrontBack() {
        val state = _uiState.value
        val nextFront = !state.useFrontCamera
        val nextLens = state.availableLenses.firstOrNull { it.isFront == nextFront && abs(it.zoomEquivalent - 1f) < 0.25f }
            ?: state.availableLenses.firstOrNull { it.isFront == nextFront }
        _uiState.update {
            it.copy(
                useFrontCamera = nextFront,
                selectedLens = nextLens,
                zoomRatio = 1f,
                zoomType = ZoomType.OPTICAL
            )
        }
        rebindCallback?.invoke()
    }

    fun selectLens(lens: CameraLensInfo) {
        _uiState.update {
            it.copy(
                selectedLens = lens,
                useFrontCamera = lens.isFront,
                zoomRatio = 1f,
                zoomType = ZoomType.OPTICAL
            )
        }
        rebindCallback?.invoke()
    }

    fun selectMode(mode: CaptureMode) {
        val current = _uiState.value.mode
        if (current == mode) return
        val nextFront = if (mode == CaptureMode.PRO_SELFIE || mode == CaptureMode.MIRROR) true else _uiState.value.useFrontCamera
        val nextLens = if (nextFront != _uiState.value.useFrontCamera) {
            _uiState.value.availableLenses.firstOrNull { it.isFront == nextFront }
        } else _uiState.value.selectedLens

        _uiState.update {
            it.copy(
                mode = mode,
                useFrontCamera = nextFront,
                selectedLens = nextLens,
                showProDrawer = (mode == CaptureMode.PRO),
                multiExposureFirstBitmap = null,
                panoramaStrips = emptyList(),
                statusBanner = mode.description
            )
        }
        rebindCallback?.invoke()
    }

    fun cycleFlashMode() {
        val order = FlashModeOption.entries
        val next = order[(order.indexOf(_uiState.value.flashMode) + 1) % order.size]
        _uiState.update { it.copy(flashMode = next) }
        controller.updateFlashMode(next)
    }

    fun setAspectRatio(ratio: AspectRatioOption) {
        _uiState.update { it.copy(aspectRatio = ratio) }
        viewModelScope.launch {
            preferencesRepo.updateSettings { it.copy(aspectRatio = ratio) }
        }
        rebindCallback?.invoke()
    }

    fun setGridOverlay(grid: GridOverlayType) {
        _uiState.update { it.copy(gridOverlay = grid) }
        viewModelScope.launch {
            preferencesRepo.updateSettings { it.copy(gridOverlay = grid) }
        }
    }

    fun cycleTimer() {
        val order = TimerOption.entries
        val next = order[(order.indexOf(_uiState.value.timerOption) + 1) % order.size]
        _uiState.update { it.copy(timerOption = next) }
    }

    fun setZoom(ratio: Float, aiSuperRes: Boolean = _uiState.value.aiSuperResZoomEnabled) {
        val caps = _uiState.value.capabilities
        val clamped = ratio.coerceIn(caps.minZoomRatio, caps.maxZoomRatio.coerceAtLeast(1f))
        controller.applyZoomRatio(clamped)
        val zType = when {
            aiSuperRes && clamped > 2.0f -> ZoomType.AI_SUPER_RES
            abs(clamped - 1.0f) < 0.06f -> ZoomType.OPTICAL
            else -> ZoomType.DIGITAL
        }
        _uiState.update { it.copy(zoomRatio = clamped, zoomType = zType, aiSuperResZoomEnabled = aiSuperRes) }
    }

    fun tapToFocus(previewView: PreviewView, x: Float, y: Float, viewW: Float, viewH: Float, lock: Boolean) {
        controller.tapToFocus(previewView, x, y, lock)
        _uiState.update {
            it.copy(
                focusPointNormalized = (x / viewW.coerceAtLeast(1f)) to (y / viewH.coerceAtLeast(1f)),
                focusLocked = lock,
                proSettings = it.proSettings.copy(afLocked = lock, aeLocked = lock)
            )
        }
    }

    fun updateProSettings(transform: (ProManualSettings) -> ProManualSettings) {
        val updated = transform(_uiState.value.proSettings)
        _uiState.update { it.copy(proSettings = updated) }
        controller.updateLiveProControls(_uiState.value.mode, updated, _uiState.value.capabilities, _uiState.value.videoSettings.stabilizationEnabled)
    }

    fun updateVideoSettings(transform: (VideoSettingsState) -> VideoSettingsState, rebind: Boolean = false) {
        val updated = transform(_uiState.value.videoSettings)
        _uiState.update { it.copy(videoSettings = updated) }
        if (rebind) rebindCallback?.invoke()
    }

    fun selectNightProfile(profile: NightProfile) {
        _uiState.update { it.copy(nightProfile = profile) }
    }

    fun updatePortraitParams(bokeh: Float, faceLight: Float, skinSmooth: Float) {
        _uiState.update {
            it.copy(portraitBokehStrength = bokeh, portraitFaceLight = faceLight, portraitSkinSmooth = skinSmooth)
        }
    }

    fun selectQuickFilter(filter: FilterDefinition?, intensity: Float = _uiState.value.activeFilterIntensity) {
        _uiState.update { it.copy(activeFilter = filter, activeFilterIntensity = intensity) }
    }

    fun toggleQuickFilters() = _uiState.update { it.copy(showQuickFilters = !it.showQuickFilters, showProDrawer = false) }
    fun toggleProDrawer() = _uiState.update { it.copy(showProDrawer = !it.showProDrawer, showQuickFilters = false) }
    fun toggleGridMenu() = _uiState.update { it.copy(showGridAndToolsMenu = !it.showGridAndToolsMenu) }
    fun clearBanners() = _uiState.update { it.copy(statusBanner = null, errorBanner = null) }

    fun setOutputResolution(size: Size) {
        _uiState.update { it.copy(selectedResolution = size) }
        rebindCallback?.invoke()
    }

    fun setOutputFormat(format: OutputImageFormat) {
        _uiState.update { it.copy(outputFormat = format) }
        viewModelScope.launch { preferencesRepo.updateSettings { it.copy(outputFormat = format) } }
    }

    fun applyUserProfile(profile: UserCameraProfile) {
        val mode = runCatching { CaptureMode.valueOf(profile.modeName) }.getOrDefault(CaptureMode.SMART_AUTO)
        val ratio = runCatching { AspectRatioOption.valueOf(profile.aspectRatioName) }.getOrDefault(AspectRatioOption.RATIO_4_3)
        val fmt = runCatching { OutputImageFormat.valueOf(profile.outputFormatName) }.getOrDefault(OutputImageFormat.JPEG)
        val filter = profile.activeFilterId?.let { id -> FilterLibrary.builtInFilters.find { it.id == id } }
        _uiState.update {
            it.copy(
                mode = mode,
                aspectRatio = ratio,
                outputFormat = fmt,
                activeFilter = filter,
                statusBanner = "Perfil aplicado: ${profile.name}"
            )
        }
        rebindCallback?.invoke()
    }

    fun onShutterPressed(appSettings: LuminaAppSettings) {
        val state = _uiState.value
        if (state.mode == CaptureMode.VIDEO) {
            toggleVideoRecording(appSettings)
            return
        }
        if (state.isCapturing) return

        val delaySec = state.timerOption.seconds
        if (delaySec > 0 && state.countdownRemainingSec == 0) {
            timerJob?.cancel()
            timerJob = viewModelScope.launch {
                for (sec in delaySec downTo 1) {
                    _uiState.update { it.copy(countdownRemainingSec = sec) }
                    delay(1000L)
                }
                _uiState.update { it.copy(countdownRemainingSec = 0) }
                executePhotoCapture(appSettings)
            }
        } else {
            executePhotoCapture(appSettings)
        }
    }

    fun startBurstHold(appSettings: LuminaAppSettings) {
        if (_uiState.value.mode == CaptureMode.VIDEO || _uiState.value.isCapturing) return
        burstJob?.cancel()
        burstJob = viewModelScope.launch {
            var count = 0
            while (count < 8) {
                count++
                _uiState.update { it.copy(isCapturing = true, captureProgressLabel = "Ráfaga $count/8") }
                try {
                    val bmp = controller.captureBitmap(appSettings.shutterSoundEnabled)
                    saveProcessedBitmap(bmp, appSettings, "BURST_$count")
                    bmp.recycle()
                } catch (_: Exception) {
                    break
                }
                delay(180L)
            }
            _uiState.update { it.copy(isCapturing = false, captureProgressLabel = null, statusBanner = "Ráfaga guardada ($count fotos)") }
            refreshSystemStats()
        }
    }

    fun stopBurstHold() {
        burstJob?.cancel()
        _uiState.update { it.copy(isCapturing = false, captureProgressLabel = null) }
    }

    private fun executePhotoCapture(appSettings: LuminaAppSettings) {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isCapturing = true, captureProgressLabel = "Capturando...") }
            try {
                when {
                    // Bracketing EV (-EV, 0, +EV)
                    state.mode == CaptureMode.PRO && state.proSettings.bracketingEnabled -> {
                        val step = state.proSettings.bracketingStepEv
                        val evs = listOf(-step, 0, step)
                        evs.forEachIndexed { idx, ev ->
                            _uiState.update { it.copy(captureProgressLabel = "Bracketing ${idx + 1}/3") }
                            val b = controller.captureBitmap(appSettings.shutterSoundEnabled, evOverride = ev)
                            saveProcessedBitmap(b, appSettings, "BRK_${idx + 1}")
                            b.recycle()
                        }
                        controller.updateLiveProControls(state.mode, state.proSettings, state.capabilities, state.videoSettings.stabilizationEnabled)
                        _uiState.update { it.copy(statusBanner = "Bracketing 3 exposiciones guardado") }
                    }

                    // Intervalometer
                    state.mode == CaptureMode.PRO && state.proSettings.intervalometerEnabled -> {
                        val shots = state.proSettings.intervalShotCount.coerceIn(2, 10)
                        for (i in 1..shots) {
                            _uiState.update { it.copy(captureProgressLabel = "Intervalómetro $i/$shots") }
                            val b = controller.captureBitmap(appSettings.shutterSoundEnabled)
                            saveProcessedBitmap(b, appSettings, "INT_$i")
                            b.recycle()
                            if (i < shots) delay(state.proSettings.intervalSeconds * 1000L)
                        }
                        _uiState.update { it.copy(statusBanner = "Secuencia de intervalómetro ($shots) guardada") }
                    }

                    // Night multi-frame stacking (respecting low-RAM devices)
                    state.mode == CaptureMode.NIGHT || state.mode == CaptureMode.NIGHT_TRIPOD -> {
                        val maxFrames = if (state.deviceProfile?.isLowRamDevice == true) 2 else state.nightProfile.frameCount.coerceAtMost(5)
                        val frames = mutableListOf<Bitmap>()
                        for (i in 1..maxFrames) {
                            _uiState.update { it.copy(captureProgressLabel = "Noche: captura $i/$maxFrames") }
                            frames.add(controller.captureBitmap(i == 1 && appSettings.shutterSoundEnabled))
                        }
                        _uiState.update { it.copy(captureProgressLabel = "Alineando y reduciendo ruido...") }
                        val stacked = ComputationalProcessor.stackNightFrames(frames, state.nightProfile)
                        frames.forEach { it.recycle() }
                        saveProcessedBitmap(stacked, appSettings, "NIGHT")
                        stacked.recycle()
                        _uiState.update { it.copy(statusBanner = "Foto nocturna fusionada ($maxFrames fotogramas)") }
                    }

                    // Multiple Exposure 2-shot blend
                    state.mode == CaptureMode.MULTI_EXPOSURE -> {
                        val shot = controller.captureBitmap(appSettings.shutterSoundEnabled)
                        val first = state.multiExposureFirstBitmap
                        if (first == null) {
                            _uiState.update {
                                it.copy(
                                    multiExposureFirstBitmap = shot,
                                    statusBanner = "1ª exposición capturada. Dispara la 2ª toma para fusionar."
                                )
                            }
                        } else {
                            _uiState.update { it.copy(captureProgressLabel = "Fusionando exposiciones...") }
                            val blended = ComputationalProcessor.blendMultipleExposure(first, shot)
                            first.recycle()
                            shot.recycle()
                            saveProcessedBitmap(blended, appSettings, "MULTI")
                            blended.recycle()
                            _uiState.update {
                                it.copy(
                                    multiExposureFirstBitmap = null,
                                    statusBanner = "Exposición múltiple guardada"
                                )
                            }
                        }
                    }

                    // Panorama 3-strip capture
                    state.mode == CaptureMode.PANORAMA -> {
                        val shot = controller.captureBitmap(appSettings.shutterSoundEnabled)
                        val currentStrips = state.panoramaStrips + shot
                        if (currentStrips.size < 3) {
                            _uiState.update {
                                it.copy(
                                    panoramaStrips = currentStrips,
                                    statusBanner = "Panorámica ${currentStrips.size}/3: gira suavemente a la derecha y dispara"
                                )
                            }
                        } else {
                            _uiState.update { it.copy(captureProgressLabel = "Uniendo panorámica...") }
                            val stitched = ComputationalProcessor.stitchHorizontalPanorama(currentStrips)
                            currentStrips.forEach { it.recycle() }
                            saveProcessedBitmap(stitched, appSettings, "PANO")
                            stitched.recycle()
                            _uiState.update {
                                it.copy(
                                    panoramaStrips = emptyList(),
                                    statusBanner = "Panorámica 3 tomas guardada"
                                )
                            }
                        }
                    }

                    // Long exposure frame averaging
                    state.mode == CaptureMode.LONG_EXPOSURE -> {
                        val frames = mutableListOf<Bitmap>()
                        val count = if (state.deviceProfile?.isLowRamDevice == true) 3 else 5
                        for (i in 1..count) {
                            _uiState.update { it.copy(captureProgressLabel = "Larga exp. $i/$count") }
                            frames.add(controller.captureBitmap(i == 1 && appSettings.shutterSoundEnabled))
                            delay(250L)
                        }
                        val merged = ComputationalProcessor.stackNightFrames(frames, NightProfile.TRIPOD_NIGHT)
                        frames.forEach { it.recycle() }
                        saveProcessedBitmap(merged, appSettings, "LONG")
                        merged.recycle()
                        _uiState.update { it.copy(statusBanner = "Larga exposición guardada") }
                    }

                    // Standard & computational single-frame modes
                    else -> {
                        val rawBmp = controller.captureBitmap(appSettings.shutterSoundEnabled)
                        _uiState.update { it.copy(captureProgressLabel = "Procesando imagen...") }
                        var processed = ComputationalProcessor.processCapturedBitmap(
                            source = rawBmp,
                            mode = state.mode,
                            sharpnessBoost = appSettings.captureSharpnessBoost,
                            denoiseEnabled = appSettings.captureDenoiseEnabled,
                            bokehStrength = state.portraitBokehStrength,
                            faceLightStrength = state.portraitFaceLight,
                            skinSmoothStrength = state.portraitSkinSmooth,
                            watermarkText = if (appSettings.watermarkEnabled) appSettings.watermarkText else null,
                            dateStamp = appSettings.dateStampEnabled
                        )
                        rawBmp.recycle()

                        // Apply live quick filter non-destructively while keeping original
                        val originalUri = StorageManager.saveBitmapNonDestructiveOriginal(appContext, processed)
                        if (state.activeFilter != null) {
                            val filtered = com.example.editor.PhotoEditorEngine.renderEditedBitmap(
                                source = processed,
                                adjustments = com.example.domain.model.EditorAdjustments(
                                    activeFilterId = state.activeFilter.id,
                                    activeFilterIntensity = state.activeFilterIntensity
                                ),
                                availableFilters = FilterLibrary.builtInFilters
                            )
                            processed.recycle()
                            processed = filtered
                        }
                        saveProcessedBitmap(processed, appSettings, "LUM", originalUri)
                        processed.recycle()
                        _uiState.update { it.copy(statusBanner = "Foto guardada (${state.outputFormat.label})") }
                    }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorBanner = e.localizedMessage ?: "Error en captura") }
            } finally {
                _uiState.update { it.copy(isCapturing = false, captureProgressLabel = null) }
                refreshSystemStats()
            }
        }
    }

    private suspend fun saveProcessedBitmap(
        bitmap: Bitmap,
        appSettings: LuminaAppSettings,
        prefix: String,
        originalUriOverride: Uri? = null
    ) {
        val maxDim = _uiState.value.deviceProfile?.recommendedExportMaxDim ?: 4096
        val bounded = MemoryOptimizer.scaleToMaxDimension(bitmap.copy(Bitmap.Config.ARGB_8888, false), maxDim)
        val result = StorageManager.saveBitmapToGalleryAndLocal(
            context = appContext,
            bitmap = bounded,
            format = _uiState.value.outputFormat,
            quality = appSettings.jpegQuality,
            folderName = appSettings.photoFolderName,
            filePrefix = prefix
        )
        val w = bounded.width
        val h = bounded.height
        if (bounded !== bitmap) bounded.recycle()

        result.onSuccess { (uri, bytes) ->
            mediaRepo.recordCapturedMedia(
                uri = uri,
                originalUri = originalUriOverride ?: uri,
                displayName = uri.lastPathSegment ?: "${prefix}_${System.currentTimeMillis()}",
                mimeType = _uiState.value.outputFormat.mimeType,
                isVideo = false,
                isRaw = _uiState.value.outputFormat == OutputImageFormat.DNG || _uiState.value.outputFormat == OutputImageFormat.RAW_PLUS_JPEG,
                albumName = appSettings.photoFolderName,
                captureMode = _uiState.value.mode.shortLabel,
                sizeBytes = bytes,
                width = w,
                height = h
            )
            _uiState.update { it.copy(lastCapturedUri = uri) }
        }.onFailure { err ->
            _uiState.update { it.copy(errorBanner = err.localizedMessage ?: "No se pudo guardar la foto") }
        }
    }

    fun toggleVideoRecording(appSettings: LuminaAppSettings) {
        val state = _uiState.value
        if (state.isRecordingVideo) {
            controller.stopVideoRecording()
            return
        }
        controller.startVideoRecording(
            audioEnabled = state.videoSettings.audioEnabled,
            folderName = appSettings.videoFolderName,
            onStarted = {
                _uiState.update { it.copy(isRecordingVideo = true, isVideoPaused = false, recordingDurationMs = 0L) }
            },
            onDurationTick = { ms, amp ->
                _uiState.update { it.copy(recordingDurationMs = ms, audioAmplitude = amp) }
            },
            onFinalized = { _, file, err ->
                _uiState.update { it.copy(isRecordingVideo = false, isVideoPaused = false) }
                if (err != null) {
                    _uiState.update { it.copy(errorBanner = err) }
                } else if (file != null && file.exists()) {
                    viewModelScope.launch {
                        val exportedUri = StorageManager.copyFileToMediaStore(
                            appContext, file, "video/mp4", appSettings.videoFolderName
                        ) ?: Uri.fromFile(file)
                        mediaRepo.recordCapturedMedia(
                            uri = exportedUri,
                            displayName = file.name,
                            mimeType = "video/mp4",
                            isVideo = true,
                            albumName = appSettings.videoFolderName,
                            captureMode = if (state.videoSettings.isSlowMotion) "SLOWMO" else "VIDEO",
                            sizeBytes = file.length(),
                            durationMs = state.recordingDurationMs
                        )
                        _uiState.update { it.copy(lastCapturedUri = exportedUri, statusBanner = "Vídeo guardado en galería") }
                        refreshSystemStats()
                    }
                }
            }
        )
    }

    fun togglePauseVideo() {
        val paused = _uiState.value.isVideoPaused
        if (paused) {
            controller.resumeVideoRecording()
        } else {
            controller.pauseVideoRecording()
        }
        _uiState.update { it.copy(isVideoPaused = !paused) }
    }

    override fun onCleared() {
        super.onCleared()
        _uiState.value.multiExposureFirstBitmap?.recycle()
        _uiState.value.panoramaStrips.forEach { it.recycle() }
        controller.release()
    }
}
