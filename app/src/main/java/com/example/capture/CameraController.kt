package com.example.capture

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.hardware.camera2.CameraCharacteristics
import android.media.MediaActionSound
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Range
import android.util.Size
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalSessionConfig
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.ExperimentalHighSpeedVideo
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.HighSpeedVideoSessionConfig
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.example.camera.HardwareCapabilityInspector
import com.example.camera.LiveFrameAnalyzer
import com.example.camera_pro.ProCameraInteropHelper
import com.example.core.StorageManager
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.CameraLensInfo
import com.example.domain.model.CaptureMode
import com.example.domain.model.FlashModeOption
import com.example.domain.model.HardwareCapabilities
import com.example.domain.model.LiveTelemetry
import com.example.domain.model.ProManualSettings
import com.example.domain.model.VideoQualityOption
import com.example.domain.model.VideoSettingsState
import com.example.permissions.hasPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class CameraController(private val context: Context) {

    private var cameraProvider: ProcessCameraProvider? = null
    private var extensionsManager: ExtensionsManager? = null
    private var camera: Camera? = null
    private var preview: Preview? = null
    private var imageCapture: ImageCapture? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeRecording: Recording? = null

    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private val sessionMutex = Mutex()
    private val shutterSound by lazy { MediaActionSound() }

    @OptIn(
        ExperimentalHighSpeedVideo::class,
        ExperimentalSessionConfig::class
    )
    suspend fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        selectedLens: CameraLensInfo?,
        useFrontCamera: Boolean,
        mode: CaptureMode,
        aspectRatio: AspectRatioOption,
        selectedResolution: Size?,
        flashMode: FlashModeOption,
        proSettings: ProManualSettings,
        videoSettings: VideoSettingsState,
        onTelemetry: (LiveTelemetry) -> Unit
    ): HardwareCapabilities = sessionMutex.withLock {
        withContext(Dispatchers.Main) {
        val provider = cameraProvider ?: suspendCancellableCoroutine<ProcessCameraProvider> { cont ->
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                try {
                    cont.resume(future.get())
                } catch (e: Exception) {
                    cont.resumeWithException(e)
                }
            }, ContextCompat.getMainExecutor(context))
        }.also { cameraProvider = it }

        val extManager = extensionsManager ?: runCatching {
            suspendCancellableCoroutine<ExtensionsManager> { cont ->
                val future = ExtensionsManager.getInstanceAsync(context, provider)
                future.addListener({
                    try {
                        cont.resume(future.get())
                    } catch (e: Exception) {
                        cont.resumeWithException(e)
                    }
                }, ContextCompat.getMainExecutor(context))
            }
        }.getOrNull()?.also { extensionsManager = it }

        val baseSelector = buildCameraSelector(selectedLens, useFrontCamera)
        val extensionMode = when (mode) {
            CaptureMode.NIGHT, CaptureMode.NIGHT_TRIPOD -> ExtensionMode.NIGHT
            CaptureMode.HDR -> ExtensionMode.HDR
            CaptureMode.PORTRAIT -> ExtensionMode.BOKEH
            CaptureMode.PRO_SELFIE -> ExtensionMode.FACE_RETOUCH
            else -> ExtensionMode.NONE
        }

        val finalSelector = if (extensionMode != ExtensionMode.NONE &&
            extManager != null &&
            extManager.isExtensionAvailable(baseSelector, extensionMode)
        ) {
            @Suppress("DEPRECATION")
            extManager.getExtensionEnabledCameraSelector(baseSelector, extensionMode)
        } else {
            baseSelector
        }

        val camXRatio = when (aspectRatio) {
            AspectRatioOption.RATIO_16_9, AspectRatioOption.FULL -> AspectRatio.RATIO_16_9
            else -> AspectRatio.RATIO_4_3
        }

        val resSelectorBuilder = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy(camXRatio, AspectRatioStrategy.FALLBACK_RULE_AUTO))
        if (selectedResolution != null) {
            resSelectorBuilder.setResolutionStrategy(
                ResolutionStrategy(selectedResolution, ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)
            )
        }
        val resSelector = resSelectorBuilder.build()

        preview?.surfaceProvider = null
        imageAnalysis?.clearAnalyzer()
        provider.unbindAll()

        val previewBuilder = Preview.Builder()
            .setResolutionSelector(resSelector)
        preview = previewBuilder.build().apply {
            surfaceProvider = previewView.surfaceProvider
        }

        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(Size(480, 360), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER)
                    )
                    .build()
            )
            .build().apply {
                setAnalyzer(cameraExecutor, LiveFrameAnalyzer(onTelemetry))
            }
        imageAnalysis = analysis

        if (mode == CaptureMode.VIDEO && !videoSettings.isTimeLapse) {
            val quality = when (videoSettings.quality) {
                VideoQualityOption.UHD -> Quality.UHD
                VideoQualityOption.FHD -> Quality.FHD
                VideoQualityOption.HD -> Quality.HD
                VideoQualityOption.SD -> Quality.SD
            }
            val recorder = Recorder.Builder()
                .setQualitySelector(
                    QualitySelector.from(quality, FallbackStrategy.lowerQualityOrHigherThan(quality))
                )
                .setVideoCapabilitiesSource(Recorder.VIDEO_CAPABILITIES_SOURCE_CODEC_CAPABILITIES)
                .setTargetVideoEncodingBitRate(videoSettings.bitrateMbps * 1_000_000)
                .build()

            val fpsRange = Range(videoSettings.fps, videoSettings.fps)
            val vcWithFps = VideoCapture.Builder(recorder)
                .setVideoStabilizationEnabled(videoSettings.stabilizationEnabled)
                .setTargetFrameRate(fpsRange)
                .build()
            val vcFallback = VideoCapture.Builder(recorder)
                .setVideoStabilizationEnabled(videoSettings.stabilizationEnabled)
                .build()

            imageCapture = null

            // Prefer 3-stream bind (Preview + Video + Live Analysis) so histogram & peaking stay active in Video,
            // falling back cleanly to 2-stream or default FPS on constrained HALs / emulators.
            val tempCam = runCatching {
                videoCapture = vcWithFps
                provider.bindToLifecycle(lifecycleOwner, baseSelector, preview, vcWithFps, analysis)
            }.recoverCatching {
                provider.unbindAll()
                videoCapture = vcWithFps
                provider.bindToLifecycle(lifecycleOwner, baseSelector, preview, vcWithFps)
            }.recoverCatching {
                provider.unbindAll()
                videoCapture = vcFallback
                provider.bindToLifecycle(lifecycleOwner, baseSelector, preview, vcFallback)
            }.getOrElse {
                provider.unbindAll()
                videoCapture = null
                provider.bindToLifecycle(lifecycleOwner, baseSelector, preview)
            }

            val caps = HardwareCapabilityInspector.inspectCameraCapabilities(
                context, tempCam.cameraInfo, extManager, baseSelector
            )

            // If user selected 120fps slow-mo and hardware supports HighSpeedVideoSessionConfig
            if (videoCapture != null && videoSettings.isSlowMotion && caps.supportedHighSpeedFps.contains(120)) {
                val highSpeedCaps = Recorder.getHighSpeedVideoCapabilities(tempCam.cameraInfo)
                val hsQualities = highSpeedCaps?.getSupportedQualities(androidx.camera.core.DynamicRange.SDR)
                if (!hsQualities.isNullOrEmpty()) {
                    val hsRecorder = Recorder.Builder()
                        .setQualitySelector(QualitySelector.from(hsQualities.first()))
                        .setVideoCapabilitiesSource(Recorder.VIDEO_CAPABILITIES_SOURCE_CODEC_CAPABILITIES)
                        .build()
                    val hsVc = VideoCapture.withOutput(hsRecorder)
                    val hsBuilder = HighSpeedVideoSessionConfig.Builder(hsVc)
                        .setPreview(preview!!)
                        .setSlowMotionEnabled(true)
                    val ranges = tempCam.cameraInfo.getSupportedFrameRateRanges(hsBuilder.build())
                    if (ranges.isNotEmpty()) {
                        hsBuilder.setFrameRateRange(ranges.first())
                        provider.unbindAll()
                        videoCapture = hsVc
                        camera = provider.bindToLifecycle(lifecycleOwner, baseSelector, hsBuilder.build())
                        applyTorchForVideo(flashMode)
                        ProCameraInteropHelper.applyLiveControls(
                            camera, mode, proSettings, caps, videoSettings.stabilizationEnabled
                        )
                        return@withContext caps
                    }
                }
            }

            camera = tempCam
            applyTorchForVideo(flashMode)
            ProCameraInteropHelper.applyLiveControls(
                camera, mode, proSettings, caps, videoSettings.stabilizationEnabled
            )
            return@withContext caps
        } else {
            videoCapture = null
            val captureBuilder = ImageCapture.Builder()
                .setResolutionSelector(resSelector)
                .setCaptureMode(
                    if (mode == CaptureMode.BURST || mode == CaptureMode.SPORTS || mode == CaptureMode.PETS) {
                        ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                    } else {
                        ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
                    }
                )
            val camXFlash = when (flashMode) {
                FlashModeOption.ON -> ImageCapture.FLASH_MODE_ON
                FlashModeOption.AUTO -> ImageCapture.FLASH_MODE_AUTO
                else -> ImageCapture.FLASH_MODE_OFF
            }
            captureBuilder.setFlashMode(camXFlash)
            val ic = captureBuilder.build()
            imageCapture = ic

            camera = runCatching {
                provider.bindToLifecycle(lifecycleOwner, finalSelector, preview, ic, analysis)
            }.recoverCatching {
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, baseSelector, preview, ic, analysis)
            }.getOrElse {
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, baseSelector, preview, ic)
            }
            val caps = HardwareCapabilityInspector.inspectCameraCapabilities(
                context, camera!!.cameraInfo, extManager, baseSelector
            )
            camera?.cameraControl?.enableTorch(flashMode == FlashModeOption.TORCH)
            ProCameraInteropHelper.applyLiveControls(
                camera, mode, proSettings, caps, videoStabilization = true
            )
            return@withContext caps
        }
        }
    }

    @androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
    private fun buildCameraSelector(selectedLens: CameraLensInfo?, useFrontCamera: Boolean): CameraSelector {
        if (selectedLens == null) {
            return if (useFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        }
        return CameraSelector.Builder()
            .addCameraFilter { infos ->
                infos.filter { info ->
                    val id = Camera2CameraInfo.from(info).cameraId
                    id == selectedLens.cameraId
                }.ifEmpty {
                    infos.filter {
                        val facing = Camera2CameraInfo.from(it).getCameraCharacteristic(CameraCharacteristics.LENS_FACING)
                        if (useFrontCamera) facing == CameraCharacteristics.LENS_FACING_FRONT
                        else facing == CameraCharacteristics.LENS_FACING_BACK
                    }
                }
            }
            .build()
    }

    @androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
    fun getActiveCameraId(): String? {
        val info = camera?.cameraInfo ?: return null
        return runCatching { Camera2CameraInfo.from(info).cameraId }.getOrNull()
    }

    suspend fun unbindAllSafely() = sessionMutex.withLock {
        withContext(Dispatchers.Main) {
            runCatching { preview?.surfaceProvider = null }
            runCatching { imageAnalysis?.clearAnalyzer() }
            runCatching { cameraProvider?.unbindAll() }
            camera = null
            imageCapture = null
            videoCapture = null
        }
    }

    suspend fun unbindAllForExternalCapture() = sessionMutex.withLock {
        withContext(Dispatchers.Main) {
            runCatching { preview?.surfaceProvider = null }
            runCatching { imageAnalysis?.clearAnalyzer() }
            runCatching { cameraProvider?.unbindAll() }
        }
    }

    suspend fun captureRawDng(
        cameraId: String,
        proSettings: ProManualSettings,
        flashMode: FlashModeOption,
        playSound: Boolean
    ): RawCaptureResult {
        if (playSound) {
            runCatching { shutterSound.play(MediaActionSound.SHUTTER_CLICK) }
        }
        unbindAllForExternalCapture()
        return RawDngCaptureHelper.captureRawDng(
            context = context,
            cameraId = cameraId,
            proSettings = proSettings,
            flashMode = flashMode
        )
    }

    fun applyZoomRatio(ratio: Float) {
        val cam = camera ?: return
        val state = cam.cameraInfo.zoomState.value ?: return
        val clamped = ratio.coerceIn(state.minZoomRatio, state.maxZoomRatio)
        cam.cameraControl.setZoomRatio(clamped)
    }

    fun applyTorchForVideo(flashMode: FlashModeOption) {
        camera?.cameraControl?.enableTorch(flashMode == FlashModeOption.TORCH || flashMode == FlashModeOption.ON)
    }

    fun tapToFocus(previewView: PreviewView, x: Float, y: Float, lockAeAf: Boolean) {
        val cam = camera ?: return
        val factory = previewView.meteringPointFactory
        val point = factory.createPoint(x, y)
        val builder = FocusMeteringAction.Builder(
            point,
            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE or FocusMeteringAction.FLAG_AWB
        )
        if (lockAeAf) {
            builder.disableAutoCancel()
        } else {
            builder.setAutoCancelDuration(3, TimeUnit.SECONDS)
        }
        cam.cameraControl.startFocusAndMetering(builder.build())
    }

    fun updateFlashMode(flashMode: FlashModeOption, isVideoMode: Boolean = false) {
        imageCapture?.flashMode = when (flashMode) {
            FlashModeOption.ON -> ImageCapture.FLASH_MODE_ON
            FlashModeOption.AUTO -> ImageCapture.FLASH_MODE_AUTO
            else -> ImageCapture.FLASH_MODE_OFF
        }
        val torchOn = flashMode == FlashModeOption.TORCH || (isVideoMode && flashMode == FlashModeOption.ON)
        camera?.cameraControl?.enableTorch(torchOn)
    }

    suspend fun extractVideoFileMetadata(file: File): Triple<Int, Int, Long> = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val orientedW = if (rot == 90 || rot == 270) h else w
            val orientedH = if (rot == 90 || rot == 270) w else h
            Triple(orientedW, orientedH, dur)
        } catch (_: Exception) {
            Triple(0, 0, 0L)
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun updateLiveProControls(mode: CaptureMode, pro: ProManualSettings, caps: HardwareCapabilities, stab: Boolean) {
        ProCameraInteropHelper.applyLiveControls(camera, mode, pro, caps, stab)
    }

    suspend fun captureBitmap(playSound: Boolean, evOverride: Int? = null): Bitmap {
        val ic = imageCapture ?: throw IllegalStateException("Cámara de captura no inicializada")
        if (playSound) {
            runCatching { shutterSound.play(MediaActionSound.SHUTTER_CLICK) }
        }
        evOverride?.let { ev ->
            camera?.cameraControl?.setExposureCompensationIndex(ev)
        }

        return suspendCancellableCoroutine { cont ->
            ic.takePicture(
                cameraExecutor,
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        try {
                            val bmp = imageProxyToBitmap(image)
                            cont.resume(bmp)
                        } catch (e: Exception) {
                            cont.resumeWithException(e)
                        } finally {
                            image.close()
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        cont.resumeWithException(exception)
                    }
                }
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun startVideoRecording(
        audioEnabled: Boolean,
        folderName: String,
        onStarted: () -> Unit,
        onDurationTick: (Long, Double) -> Unit,
        onFinalized: (Uri?, File?, String?) -> Unit
    ) {
        val vc = videoCapture ?: run {
            onFinalized(null, null, "Modo vídeo no inicializado")
            return
        }
        if (activeRecording != null) return

        val file = StorageManager.createTempFile(context, "VID", "mp4")
        val outputOptions = FileOutputOptions.Builder(file).build()

        // Fluent immutable builder reassignment pattern per CameraX guidelines
        var pending = vc.output.prepareRecording(context, outputOptions)
        if (audioEnabled && context.hasPermission(Manifest.permission.RECORD_AUDIO)) {
            pending = pending.withAudioEnabled()
        }

        activeRecording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
            when (event) {
                is VideoRecordEvent.Start -> onStarted()
                is VideoRecordEvent.Status -> {
                    val stats = event.recordingStats
                    onDurationTick(stats.recordedDurationNanos / 1_000_000L, stats.audioStats.audioAmplitude)
                }
                is VideoRecordEvent.Finalize -> {
                    activeRecording = null
                    if (event.hasError()) {
                        onFinalized(null, file, "Error al guardar vídeo (${event.error})")
                    } else {
                        onFinalized(event.outputResults.outputUri, file, null)
                    }
                }
            }
        }
    }

    fun pauseVideoRecording() {
        activeRecording?.pause()
    }

    fun resumeVideoRecording() {
        activeRecording?.resume()
    }

    fun stopVideoRecording() {
        activeRecording?.stop()
    }

    private fun imageProxyToBitmap(image: ImageProxy): Bitmap {
        val buffer = image.planes[0].buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: throw IllegalStateException("No se pudo decodificar la imagen capturada")
        val rot = image.imageInfo.rotationDegrees
        return if (rot != 0) {
            val m = Matrix().apply { postRotate(rot.toFloat()) }
            val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
            if (rotated !== raw) raw.recycle()
            rotated
        } else {
            raw
        }
    }

    fun release() {
        runCatching { activeRecording?.stop() }
        runCatching { cameraProvider?.unbindAll() }
        runCatching { shutterSound.release() }
        cameraExecutor.shutdown()
    }
}
