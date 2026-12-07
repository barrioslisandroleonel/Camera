package com.example.camera

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Size
import androidx.camera.view.PreviewView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.example.ai_deblur.LocalAiImageEngines
import com.example.capture.CameraController
import com.example.core.DeviceResourceProfile
import com.example.core.ExifWriteMetadata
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
import com.example.domain.model.PerformanceProfile
import com.example.domain.model.PhotoQualityPreset
import com.example.domain.model.ProManualSettings
import com.example.domain.model.TimerOption
import com.example.domain.model.UserCameraProfile
import com.example.domain.model.VideoQualityOption
import com.example.domain.model.VideoSettingsState
import com.example.domain.model.VolumeButtonAction
import com.example.domain.model.WhiteBalancePreset
import com.example.domain.model.ZoomType
import com.example.filters.FilterLibrary
import com.example.image_processing.ComputationalProcessor
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class CameraPreviewState {
    LOADING,
    READY,
    ERROR
}

data class CameraUiState(
    val previewState: CameraPreviewState = CameraPreviewState.LOADING,
    val previewErrorMessage: String? = null,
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
    val effectivePerformanceProfile: PerformanceProfile = PerformanceProfile.BALANCED,
    val isCapturing: Boolean = false,
    val captureProgressLabel: String? = null,
    val multiExposureFirstBitmap: Bitmap? = null,
    val panoramaStrips: List<Bitmap> = emptyList(),
    val isRecordingVideo: Boolean = false,
    val isVideoPaused: Boolean = false,
    val recordingDurationMs: Long = 0L,
    val audioAmplitude: Double = 0.0,
    val lastCapturedUri: Uri? = null,
    val lastCapturedIsVideo: Boolean = false,
    val statusBanner: String? = null,
    val errorBanner: String? = null,
    val showQuickFilters: Boolean = false,
    val showProDrawer: Boolean = false,
    val showSceneDrawer: Boolean = false,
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
    private var timeLapseJob: Job? = null
    private var bindJob: Job? = null
    private var rebindCallback: (() -> Unit)? = null
    private var persistedResolutionIndex: Int = 0
    private var hasAppliedInitialPrefs = false
    private var hasBoundOnce = false
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val proSettingsAdapter = moshi.adapter(ProManualSettings::class.java)

    init {
        refreshSystemStats()
        viewModelScope.launch {
            val lenses = HardwareCapabilityInspector.discoverAvailableLenses(appContext)
            val backMain = lenses.firstOrNull { !it.isFront && abs(it.zoomEquivalent - 1f) < 0.2f }
                ?: lenses.firstOrNull { !it.isFront }
            val hadLens = _uiState.value.selectedLens != null
            _uiState.update { cur ->
                cur.copy(
                    availableLenses = lenses,
                    selectedLens = cur.selectedLens ?: backMain
                )
            }
            if (!hadLens && backMain != null && hasBoundOnce) {
                rebindCallback?.invoke()
            }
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
                persistedResolutionIndex = prefs.selectedResolutionIndex
                val firstLoad = !hasAppliedInitialPrefs
                hasAppliedInitialPrefs = true
                val prevState = _uiState.value
                var shouldRebindOnInit = false
                _uiState.update { state ->
                    val restoredMode = if (firstLoad && prefs.preserveLastCameraMode) {
                        runCatching { CaptureMode.valueOf(prefs.lastSavedCameraMode) }.getOrNull() ?: state.mode
                    } else state.mode
                    val resolvedFront = if (firstLoad && (restoredMode == CaptureMode.PRO_SELFIE || restoredMode == CaptureMode.MIRROR)) {
                        true
                    } else state.useFrontCamera
                    val nextVideo = state.videoSettings.copy(
                        quality = prefs.videoQuality,
                        fps = prefs.videoFps,
                        bitrateMbps = prefs.videoBitrateMbps,
                        codec = prefs.videoCodec,
                        stabilizationEnabled = prefs.videoStabilization,
                        audioEnabled = prefs.videoAudioEnabled
                    )
                    if (hasBoundOnce) {
                        shouldRebindOnInit = (firstLoad && (restoredMode != prevState.mode || resolvedFront != prevState.useFrontCamera)) ||
                            prefs.aspectRatio != prevState.aspectRatio ||
                            nextVideo.quality != prevState.videoSettings.quality ||
                            nextVideo.fps != prevState.videoSettings.fps ||
                            nextVideo.bitrateMbps != prevState.videoSettings.bitrateMbps ||
                            nextVideo.codec != prevState.videoSettings.codec ||
                            nextVideo.stabilizationEnabled != prevState.videoSettings.stabilizationEnabled
                    }
                    val resolvedPerf = MemoryOptimizer.resolveEffectivePerformanceProfile(
                        prefs.performanceProfile,
                        prevState.deviceProfile ?: MemoryOptimizer.inspectDeviceProfile(appContext)
                    )
                    state.copy(
                        mode = restoredMode,
                        useFrontCamera = resolvedFront,
                        showProDrawer = if (firstLoad) (restoredMode == CaptureMode.PRO) else state.showProDrawer,
                        aspectRatio = prefs.aspectRatio,
                        gridOverlay = prefs.gridOverlay,
                        outputFormat = prefs.outputFormat,
                        effectivePerformanceProfile = resolvedPerf,
                        proSettings = if (firstLoad) state.proSettings.copy(histogramEnabled = prefs.histogramDefaultVisible) else state.proSettings,
                        videoSettings = nextVideo
                    )
                }
                if (shouldRebindOnInit) {
                    rebindCallback?.invoke()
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
        hasBoundOnce = true
        val state = _uiState.value
        bindJob?.cancel()
        _uiState.update { it.copy(previewState = CameraPreviewState.LOADING, previewErrorMessage = null) }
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
                    val chosenRes = it.selectedResolution
                        ?: caps.supportedJpegSizes.getOrNull(persistedResolutionIndex)
                        ?: caps.supportedJpegSizes.firstOrNull()
                    val clampedQuality = if (caps.supportedVideoQualities.isNotEmpty() && it.videoSettings.quality !in caps.supportedVideoQualities) {
                        caps.supportedVideoQualities.first()
                    } else it.videoSettings.quality
                    val clampedFps = if (caps.supportedHighSpeedFps.isNotEmpty() && it.videoSettings.fps !in caps.supportedHighSpeedFps) {
                        caps.supportedHighSpeedFps.minByOrNull { f -> abs(f - it.videoSettings.fps) } ?: caps.supportedHighSpeedFps.first()
                    } else it.videoSettings.fps
                    val clampedSlowMo = it.videoSettings.isSlowMotion && caps.supportedHighSpeedFps.contains(120)
                    it.copy(
                        previewState = CameraPreviewState.READY,
                        previewErrorMessage = null,
                        capabilities = caps,
                        selectedResolution = chosenRes,
                        videoSettings = it.videoSettings.copy(
                            quality = clampedQuality,
                            fps = clampedFps,
                            isSlowMotion = clampedSlowMo,
                            stabilizationEnabled = it.videoSettings.stabilizationEnabled && caps.supportsVideoStabilization
                        ),
                        errorBanner = null
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "No se pudo inicializar el visor de cámara."
                _uiState.update {
                    it.copy(
                        previewState = CameraPreviewState.ERROR,
                        previewErrorMessage = msg,
                        errorBanner = msg
                    )
                }
            }
        }
    }

    fun retryBindCamera() {
        _uiState.update { it.copy(previewState = CameraPreviewState.LOADING, previewErrorMessage = null, errorBanner = null) }
        rebindCallback?.invoke()
    }

    fun onViewfinderDisposed() {
        bindJob?.cancel()
        bindJob = null
        viewModelScope.launch {
            controller.unbindAllSafely()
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
        _uiState.value.multiExposureFirstBitmap?.let { if (!it.isRecycled) it.recycle() }
        _uiState.value.panoramaStrips.forEach { if (!it.isRecycled) it.recycle() }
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
                showSceneDrawer = false,
                showQuickFilters = false,
                multiExposureFirstBitmap = null,
                panoramaStrips = emptyList(),
                statusBanner = mode.description
            )
        }
        viewModelScope.launch {
            preferencesRepo.updateSettings { prefs ->
                if (prefs.preserveLastCameraMode) prefs.copy(lastSavedCameraMode = mode.name) else prefs
            }
        }
        rebindCallback?.invoke()
    }

    fun cycleFlashMode() {
        val order = FlashModeOption.entries
        val next = order[(order.indexOf(_uiState.value.flashMode) + 1) % order.size]
        _uiState.update { it.copy(flashMode = next) }
        controller.updateFlashMode(next, isVideoMode = (_uiState.value.mode == CaptureMode.VIDEO))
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
                focusPointNormalized = (x / viewW.coerceAtLeast(1f)).coerceIn(0.05f, 0.95f) to
                    (y / viewH.coerceAtLeast(1f)).coerceIn(0.05f, 0.95f),
                focusLocked = lock,
                proSettings = it.proSettings.copy(afLocked = lock, aeLocked = lock)
            )
        }
    }

    fun clearFocusReticle() {
        _uiState.update { it.copy(focusPointNormalized = null) }
    }

    fun adjustEvStep(delta: Int) {
        val caps = _uiState.value.capabilities
        val minEv = caps.evRange.lower
        val maxEv = caps.evRange.upper
        if (minEv >= maxEv) return
        val nextEv = (_uiState.value.proSettings.evIndex + delta).coerceIn(minEv, maxEv)
        updateProSettings { it.copy(evIndex = nextEv) }
    }

    fun updateProSettings(transform: (ProManualSettings) -> ProManualSettings) {
        val prev = _uiState.value.proSettings
        val updated = transform(prev)
        _uiState.update { it.copy(proSettings = updated) }
        if (updated.focusMagnifyEnabled != prev.focusMagnifyEnabled) {
            setZoom(if (updated.focusMagnifyEnabled) 2.0f else 1.0f, aiSuperRes = false)
        }
        controller.updateLiveProControls(
            _uiState.value.mode,
            updated,
            _uiState.value.capabilities,
            _uiState.value.videoSettings.stabilizationEnabled
        )
    }

    fun resetProSettingsToAuto() {
        val current = _uiState.value.proSettings
        val wasMagnified = current.focusMagnifyEnabled
        val clean = ProManualSettings(histogramEnabled = current.histogramEnabled)
        _uiState.update { it.copy(proSettings = clean, focusLocked = false, statusBanner = "Controles PRO en Automático") }
        if (wasMagnified) setZoom(1.0f, aiSuperRes = false)
        controller.updateLiveProControls(
            _uiState.value.mode,
            clean,
            _uiState.value.capabilities,
            _uiState.value.videoSettings.stabilizationEnabled
        )
    }

    fun updateVideoSettings(transform: (VideoSettingsState) -> VideoSettingsState, rebind: Boolean = false) {
        val updated = transform(_uiState.value.videoSettings)
        _uiState.update { it.copy(videoSettings = updated) }
        viewModelScope.launch {
            preferencesRepo.updateSettings { prefs ->
                prefs.copy(
                    videoQuality = updated.quality,
                    videoFps = updated.fps,
                    videoBitrateMbps = updated.bitrateMbps,
                    videoCodec = updated.codec,
                    videoStabilization = updated.stabilizationEnabled,
                    videoAudioEnabled = updated.audioEnabled
                )
            }
        }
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

    fun toggleQuickFilters() = _uiState.update { it.copy(showQuickFilters = !it.showQuickFilters, showProDrawer = false, showSceneDrawer = false) }
    fun toggleProDrawer() = _uiState.update { it.copy(showProDrawer = !it.showProDrawer, showQuickFilters = false, showSceneDrawer = false) }
    fun toggleSceneDrawer() = _uiState.update { it.copy(showSceneDrawer = !it.showSceneDrawer, showQuickFilters = false, showProDrawer = false) }
    fun toggleGridMenu() = _uiState.update { it.copy(showGridAndToolsMenu = !it.showGridAndToolsMenu) }
    fun clearStatusBanner() = _uiState.update { it.copy(statusBanner = null) }
    fun clearBanners() = _uiState.update { it.copy(statusBanner = null, errorBanner = null) }

    fun stopActiveCaptureOrRecording() {
        timerJob?.cancel()
        timerJob = null
        if (_uiState.value.countdownRemainingSec > 0) {
            _uiState.update { it.copy(countdownRemainingSec = 0) }
        }
        if (_uiState.value.isRecordingVideo) {
            if (_uiState.value.videoSettings.isTimeLapse) {
                timeLapseJob?.cancel()
                timeLapseJob = null
                _uiState.update {
                    it.copy(
                        isRecordingVideo = false,
                        captureProgressLabel = null,
                        statusBanner = "Secuencia Time-Lapse finalizada y guardada"
                    )
                }
            } else {
                controller.stopVideoRecording()
            }
        }
    }

    fun setOutputResolution(size: Size) {
        val mp = (size.width * size.height) / 1_000_000f
        val label = if (mp >= 1f) String.format(java.util.Locale.US, "%.1f MP", mp) else "Compacta"
        val idx = _uiState.value.capabilities.supportedJpegSizes.indexOfFirst {
            it.width == size.width && it.height == size.height
        }.coerceAtLeast(0)
        persistedResolutionIndex = idx
        _uiState.update {
            it.copy(
                selectedResolution = size,
                statusBanner = "Resolución foto: ${size.width}×${size.height} ($label)"
            )
        }
        viewModelScope.launch {
            preferencesRepo.updateSettings { it.copy(selectedResolutionIndex = idx) }
        }
        rebindCallback?.invoke()
    }

    fun setPhotoQualityPreset(preset: PhotoQualityPreset) {
        viewModelScope.launch {
            preferencesRepo.updateSettings { it.copy(jpegQuality = preset.jpegQuality) }
        }
        _uiState.update { it.copy(statusBanner = "Calidad JPEG: ${preset.label} (${preset.jpegQuality}%)") }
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
        val restoredPro = runCatching {
            if (profile.proSettingsJson.isNotBlank() && profile.proSettingsJson != "{}") {
                proSettingsAdapter.fromJson(profile.proSettingsJson)
            } else null
        }.getOrNull()

        _uiState.update {
            it.copy(
                mode = mode,
                aspectRatio = ratio,
                outputFormat = fmt,
                activeFilter = filter,
                proSettings = restoredPro ?: it.proSettings,
                showProDrawer = (mode == CaptureMode.PRO),
                statusBanner = "Perfil aplicado: ${profile.name}"
            )
        }
        viewModelScope.launch {
            preferencesRepo.updateSettings {
                it.copy(
                    aspectRatio = ratio,
                    outputFormat = fmt,
                    hdrAuto = profile.hdrEnabled
                )
            }
        }
        rebindCallback?.invoke()
    }

    fun onShutterPressed(appSettings: LuminaAppSettings) {
        val state = _uiState.value
        if (state.mode == CaptureMode.VIDEO) {
            if (state.videoSettings.isTimeLapse) {
                toggleTimeLapseCapture(appSettings)
            } else {
                toggleVideoRecording(appSettings)
            }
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

    fun handleVolumeKey(isVolumeUp: Boolean, appSettings: LuminaAppSettings): Boolean {
        return when (appSettings.volumeButtonAction) {
            VolumeButtonAction.SHUTTER -> {
                onShutterPressed(appSettings)
                true
            }
            VolumeButtonAction.ZOOM -> {
                val step = if (isVolumeUp) 0.35f else -0.35f
                setZoom(_uiState.value.zoomRatio + step)
                true
            }
            VolumeButtonAction.SYSTEM -> false
        }
    }

    fun startBurstHold(appSettings: LuminaAppSettings) {
        if (_uiState.value.mode == CaptureMode.VIDEO || _uiState.value.isCapturing) return
        val maxShots = appSettings.burstMaxShots.coerceIn(3, 30)
        burstJob?.cancel()
        burstJob = viewModelScope.launch {
            var count = 0
            while (count < maxShots) {
                count++
                _uiState.update { it.copy(isCapturing = true, captureProgressLabel = "Ráfaga $count/$maxShots") }
                try {
                    val bmp = controller.captureBitmap(appSettings.shutterSoundEnabled)
                    finalizeAndSaveCapture(bmp, appSettings, "BURST_$count")
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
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
                        try {
                            evs.forEachIndexed { idx, ev ->
                                _uiState.update { it.copy(captureProgressLabel = "Bracketing ${idx + 1}/3") }
                                val b = controller.captureBitmap(appSettings.shutterSoundEnabled, evOverride = ev)
                                finalizeAndSaveCapture(b, appSettings, "BRK_${idx + 1}")
                            }
                            _uiState.update { it.copy(statusBanner = "Bracketing 3 exposiciones guardado") }
                        } finally {
                            controller.updateLiveProControls(
                                state.mode,
                                state.proSettings,
                                state.capabilities,
                                state.videoSettings.stabilizationEnabled
                            )
                        }
                    }

                    // Intervalometer
                    state.mode == CaptureMode.PRO && state.proSettings.intervalometerEnabled -> {
                        val shots = state.proSettings.intervalShotCount.coerceIn(2, 10)
                        for (i in 1..shots) {
                            _uiState.update { it.copy(captureProgressLabel = "Intervalómetro $i/$shots") }
                            val b = controller.captureBitmap(appSettings.shutterSoundEnabled)
                            finalizeAndSaveCapture(b, appSettings, "INT_$i")
                            if (i < shots) delay(state.proSettings.intervalSeconds * 1000L)
                        }
                        _uiState.update { it.copy(statusBanner = "Secuencia de intervalómetro ($shots) guardada") }
                    }

                    // Genuine Camera2 RAW_SENSOR + DngCreator capture
                    state.mode == CaptureMode.RAW ||
                        state.outputFormat == OutputImageFormat.DNG ||
                        (state.outputFormat == OutputImageFormat.RAW_PLUS_JPEG &&
                            state.mode != CaptureMode.HDR &&
                            state.mode != CaptureMode.NIGHT &&
                            state.mode != CaptureMode.NIGHT_TRIPOD &&
                            state.mode != CaptureMode.PANORAMA &&
                            state.mode != CaptureMode.MULTI_EXPOSURE &&
                            state.mode != CaptureMode.LONG_EXPOSURE) -> {
                        if (!state.capabilities.supportsRawDng) {
                            if (state.mode == CaptureMode.RAW || state.outputFormat == OutputImageFormat.DNG) {
                                _uiState.update {
                                    it.copy(
                                        errorBanner = "Este sensor no expone captura RAW (DNG) real. Selecciona JPEG, PNG o WebP."
                                    )
                                }
                            } else {
                                val rawBmp = controller.captureBitmap(appSettings.shutterSoundEnabled)
                                val savedMeta = finalizeAndSaveCapture(rawBmp, appSettings, "LUM")
                                rawBmp.recycle()
                                val (_, savedSize, savedBytes) = savedMeta
                                _uiState.update {
                                    it.copy(statusBanner = "JPEG ${savedSize.width}×${savedSize.height} (${formatBytesLabel(savedBytes)} · sensor sin RAW DNG)")
                                }
                            }
                        } else {
                            captureAndPersistRealRawDng(
                                appSettings = appSettings,
                                includeJpegCompanion = state.outputFormat == OutputImageFormat.RAW_PLUS_JPEG
                            )
                        }
                    }

                    // Computational Multi-Frame HDR when hardware HDR Extension is unavailable
                    state.mode == CaptureMode.HDR && !state.capabilities.supportsHdrExtension &&
                        state.capabilities.evRange.upper > state.capabilities.evRange.lower -> {
                        val evRange = state.capabilities.evRange
                        val isLowTier = state.deviceProfile?.isLowRamDevice == true ||
                            state.effectivePerformanceProfile == PerformanceProfile.LOW
                        val maxSpan = minOf(abs(evRange.lower), evRange.upper).coerceAtLeast(1)
                        val step = maxSpan.coerceAtMost(2)
                        val evs = if (isLowTier) listOf(-1, 1) else listOf(-step, 0, step)
                        val frames = mutableListOf<Bitmap>()
                        try {
                            evs.forEachIndexed { idx, ev ->
                                val clampedEv = ev.coerceIn(evRange.lower, evRange.upper)
                                _uiState.update { it.copy(captureProgressLabel = "HDR Multifoto ${idx + 1}/${evs.size}") }
                                frames.add(controller.captureBitmap(idx == 0 && appSettings.shutterSoundEnabled, evOverride = clampedEv))
                            }
                            _uiState.update { it.copy(captureProgressLabel = "Fusionando rango dinámico HDR...") }
                            val merged = ComputationalProcessor.mergeMultiFrameHdr(frames)
                            frames.forEach { if (!it.isRecycled) it.recycle() }
                            val (_, savedSz, savedBytes) = finalizeAndSaveCapture(merged, appSettings, "HDR")
                            _uiState.update { it.copy(statusBanner = "HDR Multifoto ${savedSz.width}×${savedSz.height} (${formatBytesLabel(savedBytes)})") }
                        } finally {
                            frames.forEach { if (!it.isRecycled) it.recycle() }
                            controller.updateLiveProControls(
                                state.mode,
                                state.proSettings,
                                state.capabilities,
                                state.videoSettings.stabilizationEnabled
                            )
                        }
                    }

                    // Night multi-frame stacking (respecting low-RAM / LOW performance tier)
                    state.mode == CaptureMode.NIGHT || state.mode == CaptureMode.NIGHT_TRIPOD -> {
                        val isLowTier = state.deviceProfile?.isLowRamDevice == true ||
                            state.effectivePerformanceProfile == PerformanceProfile.LOW
                        val maxFrames = if (isLowTier) 2 else state.nightProfile.frameCount.coerceAtMost(5)
                        val frames = mutableListOf<Bitmap>()
                        for (i in 1..maxFrames) {
                            _uiState.update { it.copy(captureProgressLabel = "Noche: captura $i/$maxFrames") }
                            frames.add(controller.captureBitmap(i == 1 && appSettings.shutterSoundEnabled))
                        }
                        _uiState.update { it.copy(captureProgressLabel = "Alineando y reduciendo ruido...") }
                        val stacked = ComputationalProcessor.stackNightFrames(frames, state.nightProfile)
                        frames.forEach { it.recycle() }
                        val (_, savedSz, savedBytes) = finalizeAndSaveCapture(stacked, appSettings, "NIGHT")
                        _uiState.update { it.copy(statusBanner = "Foto nocturna ${savedSz.width}×${savedSz.height} (${formatBytesLabel(savedBytes)})") }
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
                            finalizeAndSaveCapture(blended, appSettings, "MULTI")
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
                            val (_, panoSize, panoBytes) = finalizeAndSaveCapture(
                                sourceBitmap = stitched,
                                appSettings = appSettings,
                                prefix = "PANO",
                                preserveAspectAndResolution = true
                            )
                            _uiState.update {
                                it.copy(
                                    panoramaStrips = emptyList(),
                                    statusBanner = "Panorámica ${panoSize.width}×${panoSize.height} (${formatBytesLabel(panoBytes)}) guardada"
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
                        finalizeAndSaveCapture(merged, appSettings, "LONG")
                        _uiState.update { it.copy(statusBanner = "Larga exposición guardada") }
                    }

                    // Standard & computational single-frame modes
                    else -> {
                        val rawBmp = controller.captureBitmap(appSettings.shutterSoundEnabled)
                        _uiState.update { it.copy(captureProgressLabel = "Procesando imagen...") }
                        val processed = ComputationalProcessor.processCapturedBitmap(
                            source = rawBmp,
                            mode = state.mode,
                            sharpnessBoost = appSettings.captureSharpnessBoost,
                            denoiseEnabled = appSettings.captureDenoiseEnabled,
                            bokehStrength = state.portraitBokehStrength,
                            faceLightStrength = state.portraitFaceLight,
                            skinSmoothStrength = state.portraitSkinSmooth,
                            watermarkText = buildWatermarkLabel(appSettings),
                            dateStamp = appSettings.dateStampEnabled
                        )
                        rawBmp.recycle()

                        val savedMeta = finalizeAndSaveCapture(processed, appSettings, "LUM")
                        val (effFmt, savedSize, savedBytes) = savedMeta
                        val sizeText = formatBytesLabel(savedBytes)
                        val msg = if (state.outputFormat == OutputImageFormat.DNG || state.outputFormat == OutputImageFormat.RAW_PLUS_JPEG) {
                            "Maestro ${savedSize.width}×${savedSize.height} (${effFmt.label} · $sizeText)"
                        } else {
                            "Foto ${savedSize.width}×${savedSize.height} (${effFmt.label} · $sizeText)"
                        }
                        _uiState.update { it.copy(statusBanner = msg) }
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

    private suspend fun captureAndPersistRealRawDng(
        appSettings: LuminaAppSettings,
        includeJpegCompanion: Boolean
    ) {
        val state = _uiState.value
        val cameraId = controller.getActiveCameraId()
            ?: state.selectedLens?.cameraId
            ?: run {
                _uiState.update { it.copy(errorBanner = "No se identificó sensor activo para captura RAW.") }
                return
            }

        var companionNote = ""
        if (includeJpegCompanion) {
            _uiState.update { it.copy(captureProgressLabel = "Capturando JPEG maestro...") }
            val jpegBmp = controller.captureBitmap(playSound = false)
            finalizeAndSaveCapture(jpegBmp, appSettings, "RAW_COMP")
            if (!jpegBmp.isRecycled) jpegBmp.recycle()
            companionNote = " + JPEG"
        }

        _uiState.update { it.copy(captureProgressLabel = "Capturando RAW 12/16-bit (DNG)...") }
        var tempFile: java.io.File? = null
        try {
            val rawResult = controller.captureRawDng(
                cameraId = cameraId,
                proSettings = state.proSettings,
                flashMode = state.flashMode,
                playSound = appSettings.shutterSoundEnabled
            )
            tempFile = rawResult.dngFile
            val published = StorageManager.publishRawDngFileToMediaStore(
                context = appContext,
                tempDngFile = rawResult.dngFile,
                folderName = appSettings.photoFolderName,
                filePrefix = "RAW"
            ).getOrThrow()

            mediaRepo.recordCapturedMedia(
                uri = published.uri,
                originalUri = published.uri,
                displayName = published.uri.lastPathSegment ?: "RAW_${System.currentTimeMillis()}.dng",
                mimeType = OutputImageFormat.DNG.mimeType,
                isVideo = false,
                isRaw = true,
                isAiEnhanced = false,
                albumName = appSettings.photoFolderName,
                captureMode = "RAW DNG",
                sizeBytes = published.sizeBytes,
                width = rawResult.width,
                height = rawResult.height
            )
            _uiState.update {
                it.copy(
                    lastCapturedUri = published.uri,
                    lastCapturedIsVideo = false,
                    statusBanner = "RAW DNG$companionNote ${rawResult.width}×${rawResult.height} (${formatBytesLabel(published.sizeBytes)})"
                )
            }
        } finally {
            runCatching { tempFile?.delete() }
            rebindCallback?.invoke()
        }
    }

    private fun buildWatermarkLabel(appSettings: LuminaAppSettings): String? {
        if (!appSettings.watermarkEnabled) return null
        val base = appSettings.watermarkText.ifBlank { "LUMINA PRO" }
        if (!appSettings.telemetryWatermark) return base
        val state = _uiState.value
        val lens = state.selectedLens
        val focal = lens?.let { "${it.focalLengthMm.toInt()}mm f/${it.aperture}" } ?: "26mm"
        val iso = if (!state.proSettings.autoIso) state.proSettings.iso else state.telemetry.recommendedIso
        return "$base • $focal • ISO $iso"
    }

    private suspend fun finalizeAndSaveCapture(
        sourceBitmap: Bitmap,
        appSettings: LuminaAppSettings,
        prefix: String,
        preserveAspectAndResolution: Boolean = false
    ): Triple<OutputImageFormat, Size, Long> {
        val state = _uiState.value
        var working = sourceBitmap

        if (appSettings.aiAutoEnhanceOnCapture) {
            val enhanced = LocalAiImageEngines.applyLocalAutoEnhance(
                source = working,
                presetMultiplier = 0.85f,
                intensity = 0.65f
            )
            if (enhanced !== working && !working.isRecycled) working.recycle()
            working = enhanced
        }

        if (!preserveAspectAndResolution) {
            val shaped = enforceResolutionAndAspect(working, state.selectedResolution, state.aspectRatio)
            if (shaped !== working && !working.isRecycled) working.recycle()
            working = shaped
        }

        val originalUri = StorageManager.saveBitmapNonDestructiveOriginal(appContext, working)
        if (state.activeFilter != null) {
            val filtered = com.example.editor.PhotoEditorEngine.renderEditedBitmap(
                source = working,
                adjustments = com.example.domain.model.EditorAdjustments(
                    activeFilterId = state.activeFilter.id,
                    activeFilterIntensity = state.activeFilterIntensity
                ),
                availableFilters = FilterLibrary.builtInFilters
            )
            if (!working.isRecycled) working.recycle()
            working = filtered
        }

        val savedMeta = saveProcessedBitmap(
            bitmap = working,
            appSettings = appSettings,
            prefix = prefix,
            originalUriOverride = originalUri,
            skipShaping = true
        )
        if (!working.isRecycled) working.recycle()
        return savedMeta
    }

    private suspend fun saveProcessedBitmap(
        bitmap: Bitmap,
        appSettings: LuminaAppSettings,
        prefix: String,
        originalUriOverride: Uri? = null,
        albumOverride: String? = null,
        skipShaping: Boolean = false
    ): Triple<OutputImageFormat, Size, Long> {
        val state = _uiState.value
        val deviceMaxDim = state.deviceProfile?.recommendedExportMaxDim ?: 4096
        val shaped = if (skipShaping) bitmap else enforceResolutionAndAspect(bitmap, state.selectedResolution, state.aspectRatio)
        val bounded = MemoryOptimizer.scaleToMaxDimension(shaped, deviceMaxDim)
        if (shaped !== bitmap && shaped !== bounded && !shaped.isRecycled) shaped.recycle()

        val exifMeta = ExifWriteMetadata(
            iso = if (!state.proSettings.autoIso) state.proSettings.iso else state.telemetry.recommendedIso,
            exposureTimeNs = if (!state.proSettings.autoShutter) state.proSettings.shutterTimeNs else null,
            aperture = state.proSettings.selectedAperture ?: state.selectedLens?.aperture,
            focalLengthMm = state.selectedLens?.focalLengthMm,
            whiteBalanceManual = state.proSettings.whiteBalancePreset != WhiteBalancePreset.AUTO,
            flashFired = state.flashMode == FlashModeOption.ON || state.flashMode == FlashModeOption.TORCH
        )
        val targetAlbum = albumOverride ?: appSettings.photoFolderName
        val result = StorageManager.saveBitmapWithMetadata(
            context = appContext,
            bitmap = bounded,
            format = state.outputFormat,
            quality = appSettings.jpegQuality,
            folderName = targetAlbum,
            filePrefix = prefix,
            exifMetadata = exifMeta
        )
        val w = bounded.width
        val h = bounded.height
        if (bounded !== bitmap && !bounded.isRecycled) bounded.recycle()

        var savedFmt = StorageManager.resolveEffectiveFormat(state.outputFormat)
        var savedBytes = 0L
        result.onSuccess { saved ->
            savedFmt = saved.effectiveFormat
            savedBytes = saved.sizeBytes
            mediaRepo.recordCapturedMedia(
                uri = saved.uri,
                originalUri = originalUriOverride ?: saved.losslessMasterUri ?: saved.uri,
                displayName = saved.uri.lastPathSegment ?: "${prefix}_${System.currentTimeMillis()}",
                mimeType = saved.effectiveFormat.mimeType,
                isVideo = false,
                isRaw = false,
                isAiEnhanced = appSettings.aiAutoEnhanceOnCapture,
                albumName = targetAlbum,
                captureMode = state.mode.shortLabel,
                sizeBytes = saved.sizeBytes,
                width = w,
                height = h
            )
            _uiState.update { it.copy(lastCapturedUri = saved.uri, lastCapturedIsVideo = false) }
        }.onFailure { err ->
            _uiState.update { it.copy(errorBanner = err.localizedMessage ?: "No se pudo guardar la foto") }
        }
        return Triple(savedFmt, Size(w, h), savedBytes)
    }

    private fun toggleTimeLapseCapture(appSettings: LuminaAppSettings) {
        if (_uiState.value.isRecordingVideo) {
            timeLapseJob?.cancel()
            timeLapseJob = null
            _uiState.update {
                it.copy(
                    isRecordingVideo = false,
                    captureProgressLabel = null,
                    statusBanner = "Secuencia Time-Lapse finalizada y guardada"
                )
            }
            refreshSystemStats()
            return
        }

        val intervalMs = (_uiState.value.videoSettings.timeLapseIntervalSec.coerceIn(1, 30) * 1000L)
        timeLapseJob = viewModelScope.launch {
            var frameCount = 0
            val startMs = System.currentTimeMillis()
            _uiState.update {
                it.copy(
                    isRecordingVideo = true,
                    isVideoPaused = false,
                    recordingDurationMs = 0L,
                    statusBanner = "Time-Lapse activo (cada ${_uiState.value.videoSettings.timeLapseIntervalSec}s)"
                )
            }
            try {
                while (isActive && frameCount < 120) {
                    frameCount++
                    _uiState.update {
                        it.copy(
                            recordingDurationMs = System.currentTimeMillis() - startMs,
                            captureProgressLabel = "Time-Lapse · Frame $frameCount"
                        )
                    }
                    val bmp = controller.captureBitmap(frameCount == 1 && appSettings.shutterSoundEnabled)
                    saveProcessedBitmap(bmp, appSettings, "TL_$frameCount", albumOverride = appSettings.videoFolderName)
                    if (!bmp.isRecycled) bmp.recycle()
                    delay(intervalMs)
                }
            } catch (_: CancellationException) {
                // Stopped cleanly by user
            } catch (e: Exception) {
                _uiState.update { it.copy(errorBanner = e.localizedMessage ?: "Error en Time-Lapse") }
            } finally {
                _uiState.update {
                    it.copy(
                        isRecordingVideo = false,
                        isVideoPaused = false,
                        captureProgressLabel = null
                    )
                }
                refreshSystemStats()
            }
        }
    }

    fun toggleVideoRecording(appSettings: LuminaAppSettings) {
        val state = _uiState.value
        if (state.isRecordingVideo) {
            controller.stopVideoRecording()
            return
        }
        val maxClipMs = appSettings.videoMaxClipSeconds.takeIf { it > 0 }?.let { it * 1000L }
        controller.startVideoRecording(
            audioEnabled = state.videoSettings.audioEnabled,
            folderName = appSettings.videoFolderName,
            onStarted = {
                _uiState.update { it.copy(isRecordingVideo = true, isVideoPaused = false, recordingDurationMs = 0L) }
            },
            onDurationTick = { ms, amp ->
                _uiState.update { it.copy(recordingDurationMs = ms, audioAmplitude = amp) }
                if (maxClipMs != null && ms >= maxClipMs) {
                    controller.stopVideoRecording()
                }
            },
            onFinalized = { _, file, err ->
                _uiState.update { it.copy(isRecordingVideo = false, isVideoPaused = false) }
                if (err != null) {
                    runCatching { file?.delete() }
                    _uiState.update { it.copy(errorBanner = err) }
                } else if (file != null && file.exists()) {
                    viewModelScope.launch {
                        val (realW, realH, realDurMs) = controller.extractVideoFileMetadata(file)
                        val recordedDurMs = realDurMs.takeIf { it > 0L } ?: state.recordingDurationMs
                        val fileSize = file.length()
                        val displayName = file.name
                        val mediaStoreUri = StorageManager.copyFileToMediaStore(
                            appContext, file, "video/mp4", appSettings.videoFolderName
                        )
                        val exportedUri = if (mediaStoreUri != null) {
                            runCatching { file.delete() }
                            mediaStoreUri
                        } else {
                            // Move fallback clip out of lumina_tmp so cache clear doesn't wipe saved video
                            val permanentFile = java.io.File(StorageManager.getAppMediaDirectory(appContext), file.name)
                            val moved = runCatching {
                                if (!file.renameTo(permanentFile)) {
                                    file.copyTo(permanentFile, overwrite = true)
                                    file.delete()
                                }
                                permanentFile
                            }.getOrDefault(file)
                            Uri.fromFile(moved)
                        }
                        mediaRepo.recordCapturedMedia(
                            uri = exportedUri,
                            displayName = displayName,
                            mimeType = "video/mp4",
                            isVideo = true,
                            albumName = appSettings.videoFolderName,
                            captureMode = if (state.videoSettings.isSlowMotion) "SLOWMO" else "VIDEO",
                            sizeBytes = fileSize,
                            durationMs = recordedDurMs,
                            width = realW,
                            height = realH
                        )
                        val resTag = if (realW > 0 && realH > 0) "${realW}×${realH}" else state.videoSettings.quality.label
                        _uiState.update {
                            it.copy(
                                lastCapturedUri = exportedUri,
                                lastCapturedIsVideo = true,
                                statusBanner = "Vídeo $resTag guardado (${formatBytesLabel(fileSize)})"
                            )
                        }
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
        timeLapseJob?.cancel()
        _uiState.value.multiExposureFirstBitmap?.let { if (!it.isRecycled) it.recycle() }
        _uiState.value.panoramaStrips.forEach { if (!it.isRecycled) it.recycle() }
        controller.release()
    }

    companion object {
        fun enforceResolutionAndAspect(
            bitmap: Bitmap,
            selectedResolution: Size?,
            aspectRatio: AspectRatioOption
        ): Bitmap {
            var current = bitmap
            if (aspectRatio != AspectRatioOption.FULL && aspectRatio.ratio > 0f) {
                val targetRatio = if (current.width >= current.height) aspectRatio.ratio else (1f / aspectRatio.ratio)
                val curRatio = current.width.toFloat() / current.height.toFloat().coerceAtLeast(1f)
                if (abs(curRatio - targetRatio) > 0.025f) {
                    val cropW: Int
                    val cropH: Int
                    if (curRatio > targetRatio) {
                        cropH = current.height
                        cropW = (cropH * targetRatio).toInt().coerceIn(1, current.width)
                    } else {
                        cropW = current.width
                        cropH = (cropW / targetRatio).toInt().coerceIn(1, current.height)
                    }
                    val left = ((current.width - cropW) / 2).coerceAtLeast(0)
                    val top = ((current.height - cropH) / 2).coerceAtLeast(0)
                    current = Bitmap.createBitmap(current, left, top, cropW, cropH)
                }
            }
            if (selectedResolution != null) {
                val maxEdge = maxOf(selectedResolution.width, selectedResolution.height).coerceAtLeast(320)
                if (maxOf(current.width, current.height) > maxEdge) {
                    val scaled = MemoryOptimizer.scaleToMaxDimension(current, maxEdge)
                    if (scaled !== current && current !== bitmap && !current.isRecycled) {
                        current.recycle()
                    }
                    current = scaled
                }
            }
            return current
        }

        private fun formatBytesLabel(bytes: Long): String {
            return when {
                bytes >= 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024f * 1024f))
                bytes >= 1024L -> "${bytes / 1024L} KB"
                else -> "$bytes B"
            }
        }
    }
}
