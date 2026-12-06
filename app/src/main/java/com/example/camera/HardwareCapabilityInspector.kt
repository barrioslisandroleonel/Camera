package com.example.camera

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.media.MediaRecorder
import android.os.Build
import android.util.Range
import android.util.Size
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.DynamicRange
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.video.Quality
import androidx.camera.video.Recorder
import com.example.domain.model.CameraLensInfo
import com.example.domain.model.HardwareCapabilities
import com.example.domain.model.VideoQualityOption
import kotlin.math.abs
import kotlin.math.roundToInt

object HardwareCapabilityInspector {

    private val STANDARD_SHUTTER_SPEEDS: List<Pair<String, Long>> = listOf(
        "1/8000" to 125_000L,
        "1/4000" to 250_000L,
        "1/2000" to 500_000L,
        "1/1000" to 1_000_000L,
        "1/500" to 2_000_000L,
        "1/250" to 4_000_000L,
        "1/125" to 8_000_000L,
        "1/60" to 16_666_667L,
        "1/30" to 33_333_333L,
        "1/15" to 66_666_667L,
        "1/8" to 125_000_000L,
        "1/4" to 250_000_000L,
        "1/2" to 500_000_000L,
        "1s" to 1_000_000_000L,
        "2s" to 2_000_000_000L,
        "4s" to 4_000_000_000L,
        "8s" to 8_000_000_000L
    )

    fun discoverAvailableLenses(context: Context): List<CameraLensInfo> {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return emptyList()
        val lenses = mutableListOf<CameraLensInfo>()
        try {
            val ids = manager.cameraIdList
            var backMainFocal = 0f

            // First pass to find primary back focal length
            for (id in ids) {
                val chars = manager.getCameraCharacteristics(id)
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                if (facing == CameraCharacteristics.LENS_FACING_BACK && backMainFocal == 0f) {
                    backMainFocal = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull() ?: 4.5f
                }
            }
            if (backMainFocal <= 0f) backMainFocal = 4.5f

            for (id in ids) {
                val chars = manager.getCameraCharacteristics(id)
                val facing = chars.get(CameraCharacteristics.LENS_FACING) ?: continue
                if (facing == CameraCharacteristics.LENS_FACING_EXTERNAL) continue
                val isFront = facing == CameraCharacteristics.LENS_FACING_FRONT
                val focal = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull() ?: backMainFocal
                val aperture = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)?.firstOrNull() ?: 1.8f
                val minFocus = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f

                val zoomEq = if (isFront) 1.0f else (focal / backMainFocal).coerceIn(0.4f, 10f)
                val label = when {
                    isFront -> "Frontal"
                    zoomEq < 0.75f -> "0.5x Ultra"
                    zoomEq > 1.75f -> String.format("%.0fx Tele", zoomEq)
                    minFocus > 12f && lenses.any { !it.isFront && abs(it.zoomEquivalent - 1f) < 0.2f } -> "Macro"
                    else -> "1x Principal"
                }

                // Avoid duplicate 1x entries from multi-camera logical IDs unless distinct role
                val duplicate = lenses.any { it.isFront == isFront && it.label == label }
                if (!duplicate) {
                    lenses.add(
                        CameraLensInfo(
                            cameraId = id,
                            label = label,
                            isFront = isFront,
                            zoomEquivalent = zoomEq,
                            focalLengthMm = focal,
                            aperture = aperture,
                            minFocusDistanceDiopters = minFocus,
                            isOpticalLens = true
                        )
                    )
                }
            }
        } catch (_: Exception) {
            // Device without camera access
        }
        return lenses
    }

    @androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
    fun inspectCameraCapabilities(
        context: Context,
        cameraInfo: CameraInfo,
        extensionsManager: ExtensionsManager?,
        cameraSelector: CameraSelector
    ): HardwareCapabilities {
        val cam2Info = Camera2CameraInfo.from(cameraInfo)
        val cameraId = cam2Info.cameraId
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        val chars = manager?.let { runCatching { it.getCameraCharacteristics(cameraId) }.getOrNull() }

        val facing = chars?.get(CameraCharacteristics.LENS_FACING)
        val isFront = facing == CameraCharacteristics.LENS_FACING_FRONT
        val hasFlash = cameraInfo.hasFlashUnit()

        val isoRange = chars?.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        val expRange = chars?.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        val supportedShutters = if (expRange != null) {
            STANDARD_SHUTTER_SPEEDS.filter { (_, ns) -> expRange.contains(ns) }
                .ifEmpty {
                    listOf(
                        "1/125" to 8_000_000L.coerceIn(expRange.lower, expRange.upper),
                        "1/30" to 33_333_333L.coerceIn(expRange.lower, expRange.upper)
                    )
                }
        } else emptyList()

        val minFocus = chars?.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
        val afModes = chars?.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES) ?: intArrayOf()
        val supportsManualFocus = minFocus > 0f && afModes.contains(CameraMetadata.CONTROL_AF_MODE_OFF)

        val capabilities = chars?.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: intArrayOf()
        val supportsManualSensor = capabilities.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)
        val supportsRaw = capabilities.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)

        val apertures = chars?.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)?.toList() ?: emptyList()
        val aeLockAvail = chars?.get(CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE) ?: false
        val awbLockAvail = chars?.get(CameraCharacteristics.CONTROL_AWB_LOCK_AVAILABLE) ?: false
        val maxAeRegions = chars?.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AE) ?: 0

        val oisModes = chars?.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION) ?: intArrayOf()
        val supportsOis = oisModes.contains(CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON)

        val videoStabModes = chars?.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES) ?: intArrayOf()
        val supportsEis = videoStabModes.any { it != CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_OFF }

        val streamMap = chars?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val rawJpegSizes: List<Size> = streamMap?.getOutputSizes(ImageFormat.JPEG)?.toList().orEmpty()
        val jpegSizes = curatePhotoResolutions(rawJpegSizes)

        val expState = cameraInfo.exposureState
        val evRange = expState.exposureCompensationRange
        val evStep = expState.exposureCompensationStep.toFloat()

        val zoomState = cameraInfo.zoomState.value
        val minZoom = zoomState?.minZoomRatio ?: 1f
        val maxZoom = zoomState?.maxZoomRatio ?: 1f

        val mediaRecorderSizes = runCatching {
            streamMap?.getOutputSizes(MediaRecorder::class.java)?.toList().orEmpty()
        }.getOrDefault(emptyList())

        val recorderQualities = if (mediaRecorderSizes.any { maxOf(it.width, it.height) >= 720 && minOf(it.width, it.height) >= 480 }) {
            runCatching {
                val videoCaps = Recorder.getVideoCapabilities(
                    cameraInfo,
                    Recorder.VIDEO_CAPABILITIES_SOURCE_CODEC_CAPABILITIES
                )
                videoCaps.getSupportedQualities(DynamicRange.SDR).mapNotNull { q ->
                    when (q) {
                        Quality.UHD -> VideoQualityOption.UHD
                        Quality.FHD -> VideoQualityOption.FHD
                        Quality.HD -> VideoQualityOption.HD
                        Quality.SD -> VideoQualityOption.SD
                        else -> null
                    }
                }
            }.getOrDefault(emptyList())
        } else emptyList()

        val mappedQualities = if (recorderQualities.isNotEmpty()) {
            recorderQualities.sortedByDescending { it.width * it.height }
        } else {
            inferVideoQualitiesFromSizes(mediaRecorderSizes)
                .ifEmpty { listOf(VideoQualityOption.FHD, VideoQualityOption.HD, VideoQualityOption.SD) }
        }

        val aeFpsRanges: Array<Range<Int>> = chars?.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES) ?: emptyArray()
        val fpsList = curateSupportedFps(aeFpsRanges, supportsHighSpeed120Fps(chars))

        val supportsNightExt = extensionsManager?.isExtensionAvailable(cameraSelector, ExtensionMode.NIGHT) == true
        val supportsHdrExt = extensionsManager?.isExtensionAvailable(cameraSelector, ExtensionMode.HDR) == true
        val supportsBokehExt = extensionsManager?.isExtensionAvailable(cameraSelector, ExtensionMode.BOKEH) == true
        val supportsFaceRetouchExt = extensionsManager?.isExtensionAvailable(cameraSelector, ExtensionMode.FACE_RETOUCH) == true

        return HardwareCapabilities(
            cameraId = cameraId,
            isFront = isFront,
            hasFlash = hasFlash,
            isoRange = isoRange,
            exposureTimeRangeNs = expRange,
            supportedShutterSpeedsNs = supportedShutters,
            evRange = evRange,
            evStep = evStep,
            minFocusDistance = minFocus,
            supportsManualFocus = supportsManualFocus,
            supportsManualSensor = supportsManualSensor,
            supportsRawDng = supportsRaw,
            availableApertures = apertures,
            supportsAeLock = aeLockAvail,
            supportsAwbLock = awbLockAvail,
            maxAeRegions = maxAeRegions,
            supportsOpticalStabilization = supportsOis,
            supportsVideoStabilization = supportsOis || supportsEis,
            minZoomRatio = minZoom,
            maxZoomRatio = maxZoom,
            supportedJpegSizes = jpegSizes,
            supportedVideoQualities = mappedQualities,
            supportedHighSpeedFps = fpsList,
            supportsNightExtension = supportsNightExt,
            supportsHdrExtension = supportsHdrExt,
            supportsBokehExtension = supportsBokehExt,
            supportsFaceRetouchExtension = supportsFaceRetouchExt
        )
    }

    fun supportsHighSpeed120Fps(chars: CameraCharacteristics?): Boolean {
        if (chars == null) return false
        val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: intArrayOf()
        if (!caps.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_CONSTRAINED_HIGH_SPEED_VIDEO)) {
            return false
        }
        val streamMap = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP) ?: return false
        val hsRanges = runCatching { streamMap.highSpeedVideoFpsRanges }.getOrNull() ?: return false
        return hsRanges.any { it.upper >= 120 }
    }

    fun curateSupportedFps(aeFpsRanges: Array<Range<Int>>, supports120Fps: Boolean): List<Int> {
        if (aeFpsRanges.isEmpty()) {
            return buildList {
                add(30)
                if (supports120Fps) add(120)
            }
        }
        val candidates = listOf(24, 25, 30, 60)
        val matched = candidates.filter { fps ->
            aeFpsRanges.any { range -> fps in range.lower..range.upper }
        }.toMutableList()

        if (matched.isEmpty()) {
            val fallback = aeFpsRanges.maxOf { it.upper }.coerceIn(15, 60)
            matched.add(fallback)
        }
        if (supports120Fps && !matched.contains(120)) {
            matched.add(120)
        }
        return matched
    }

    fun curatePhotoResolutions(rawSizes: List<Size>): List<Size> {
        val sorted = rawSizes
            .filter { it.width >= 320 && it.height >= 240 }
            .sortedByDescending { it.width.toLong() * it.height.toLong() }
            .distinctBy { "${it.width}x${it.height}" }

        val maxSize = sorted.firstOrNull() ?: Size(4000, 3000)
        val aspect = maxSize.width.toFloat() / maxSize.height.toFloat().coerceAtLeast(1f)
        val result = mutableListOf<Size>()
        result.add(maxSize)

        // Include balanced tiers (High / Medium / Low / Compact) using real HAL sizes or aspect-matched scaled targets
        val targetLongEdges = listOf(2560, 1920, 1280, 640)
        for (targetW in targetLongEdges) {
            if (maxOf(maxSize.width, maxSize.height) <= targetW + 160) continue
            val closestReal = sorted.firstOrNull { sz ->
                val longEdge = maxOf(sz.width, sz.height)
                abs(longEdge - targetW) <= 220
            }
            val candidate = closestReal ?: run {
                val w = targetW
                val h = ((targetW / aspect).roundToInt()).coerceAtLeast(240)
                Size(w, h)
            }
            if (result.none { maxOf(it.width, it.height) == maxOf(candidate.width, candidate.height) }) {
                result.add(candidate)
            }
        }
        return result.sortedByDescending { it.width.toLong() * it.height.toLong() }
    }

    fun inferVideoQualitiesFromSizes(sizes: List<Size>): List<VideoQualityOption> {
        if (sizes.isEmpty()) return listOf(VideoQualityOption.FHD, VideoQualityOption.HD, VideoQualityOption.SD)
        return buildList {
            if (sizes.any { maxOf(it.width, it.height) >= 3840 && minOf(it.width, it.height) >= 2160 }) add(VideoQualityOption.UHD)
            if (sizes.any { maxOf(it.width, it.height) >= 1920 && minOf(it.width, it.height) >= 1080 }) add(VideoQualityOption.FHD)
            if (sizes.any { maxOf(it.width, it.height) >= 1280 && minOf(it.width, it.height) >= 720 }) add(VideoQualityOption.HD)
            if (sizes.any { maxOf(it.width, it.height) >= 640 && minOf(it.width, it.height) >= 480 }) add(VideoQualityOption.SD)
        }
    }

    fun isHeicEncodingSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
}
