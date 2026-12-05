package com.example.camera

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.media.CamcorderProfile
import android.media.EncoderProfiles
import android.media.MediaRecorder
import android.os.Build
import android.util.Range
import android.util.Size
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.ExperimentalHighSpeedVideo
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import com.example.domain.model.CameraLensInfo
import com.example.domain.model.HardwareCapabilities
import com.example.domain.model.VideoQualityOption
import kotlin.math.abs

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

    @OptIn(
        ExperimentalCamera2Interop::class,
        ExperimentalHighSpeedVideo::class
    )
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
        val jpegSizes: List<Size> = streamMap?.getOutputSizes(ImageFormat.JPEG)
            ?.sortedByDescending { it.width * it.height }
            ?.distinctBy { "${it.width}x${it.height}" }
            ?.take(8)
            ?: emptyList()

        val expState = cameraInfo.exposureState
        val evRange = expState.exposureCompensationRange
        val evStep = expState.exposureCompensationStep.toFloat()

        val zoomState = cameraInfo.zoomState.value
        val minZoom = zoomState?.minZoomRatio ?: 1f
        val maxZoom = zoomState?.maxZoomRatio ?: 1f

        val hasStandardProfiles = hasSupportedStandardEncoderProfiles(cameraId)
        val supportedQualitiesRaw = if (hasStandardProfiles) {
            runCatching {
                Recorder.getVideoCapabilities(cameraInfo)
                    .getSupportedQualities(androidx.camera.core.DynamicRange.SDR)
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val mediaRecorderSizes = runCatching {
            streamMap?.getOutputSizes(MediaRecorder::class.java)?.toList().orEmpty()
        }.getOrDefault(emptyList())

        val mappedQualities = if (supportedQualitiesRaw.isNotEmpty()) {
            buildList {
                if (supportedQualitiesRaw.contains(Quality.UHD)) add(VideoQualityOption.UHD)
                if (supportedQualitiesRaw.contains(Quality.FHD)) add(VideoQualityOption.FHD)
                if (supportedQualitiesRaw.contains(Quality.HD)) add(VideoQualityOption.HD)
                if (supportedQualitiesRaw.contains(Quality.SD)) add(VideoQualityOption.SD)
            }
        } else {
            inferVideoQualitiesFromSizes(mediaRecorderSizes)
        }.ifEmpty { listOf(VideoQualityOption.FHD, VideoQualityOption.HD) }

        val highSpeedCaps = if (hasSupportedHighSpeedEncoderProfiles(cameraId, chars)) {
            runCatching { Recorder.getHighSpeedVideoCapabilities(cameraInfo) }.getOrNull()
        } else {
            null
        }
        val fpsList = buildList {
            add(24)
            add(25)
            add(30)
            // Check AE target FPS ranges for 60fps
            val aeFpsRanges: Array<Range<Int>> = chars?.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES) ?: emptyArray()
            if (aeFpsRanges.any { it.upper >= 60 }) add(60)
            if (highSpeedCaps != null && highSpeedCaps.getSupportedQualities(androidx.camera.core.DynamicRange.SDR).isNotEmpty()) {
                add(120)
            }
        }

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

    @Suppress("DEPRECATION")
    fun hasSupportedStandardEncoderProfiles(cameraId: String): Boolean {
        val qualities = intArrayOf(
            CamcorderProfile.QUALITY_2160P,
            CamcorderProfile.QUALITY_1080P,
            CamcorderProfile.QUALITY_720P,
            CamcorderProfile.QUALITY_480P
        )
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            qualities.any { q ->
                runCatching {
                    val profiles = CamcorderProfile.getAll(cameraId, q)?.videoProfiles ?: return@runCatching false
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        profiles.any {
                            it.width > 0 && it.height > 0 &&
                                it.hdrFormat == EncoderProfiles.VideoProfile.HDR_NONE
                        }
                    } else {
                        profiles.any { it.width > 0 && it.height > 0 }
                    }
                }.getOrDefault(false)
            }
        } else {
            val intId = cameraId.toIntOrNull() ?: return false
            qualities.any { q ->
                runCatching { CamcorderProfile.hasProfile(intId, q) }.getOrDefault(false)
            }
        }
    }

    @Suppress("DEPRECATION")
    fun hasSupportedHighSpeedEncoderProfiles(cameraId: String, chars: CameraCharacteristics?): Boolean {
        val caps = chars?.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: intArrayOf()
        if (!caps.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_CONSTRAINED_HIGH_SPEED_VIDEO)) {
            return false
        }
        val hsQualities = intArrayOf(
            CamcorderProfile.QUALITY_HIGH_SPEED_2160P,
            CamcorderProfile.QUALITY_HIGH_SPEED_1080P,
            CamcorderProfile.QUALITY_HIGH_SPEED_720P,
            CamcorderProfile.QUALITY_HIGH_SPEED_480P
        )
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            hsQualities.any { q ->
                runCatching {
                    CamcorderProfile.getAll(cameraId, q)?.videoProfiles?.isNotEmpty() == true
                }.getOrDefault(false)
            }
        } else {
            val intId = cameraId.toIntOrNull() ?: return false
            hsQualities.any { q ->
                runCatching { CamcorderProfile.hasProfile(intId, q) }.getOrDefault(false)
            }
        }
    }

    private fun inferVideoQualitiesFromSizes(sizes: List<Size>): List<VideoQualityOption> {
        if (sizes.isEmpty()) return listOf(VideoQualityOption.FHD, VideoQualityOption.HD, VideoQualityOption.SD)
        return buildList {
            if (sizes.any { it.width >= 3840 && it.height >= 2160 }) add(VideoQualityOption.UHD)
            if (sizes.any { it.width >= 1920 && it.height >= 1080 }) add(VideoQualityOption.FHD)
            if (sizes.any { it.width >= 1280 && it.height >= 720 }) add(VideoQualityOption.HD)
            if (sizes.any { it.width >= 640 && it.height >= 480 }) add(VideoQualityOption.SD)
        }
    }

    fun isHeicEncodingSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
}
