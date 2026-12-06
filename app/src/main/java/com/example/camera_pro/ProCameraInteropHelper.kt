package com.example.camera_pro

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.MeteringRectangle
import android.hardware.camera2.params.RggbChannelVector
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import com.example.domain.model.CaptureMode
import com.example.domain.model.HardwareCapabilities
import com.example.domain.model.MeteringMode
import com.example.domain.model.ProManualSettings
import com.example.domain.model.WhiteBalancePreset
import kotlin.math.roundToInt

object ProCameraInteropHelper {

    @OptIn(ExperimentalCamera2Interop::class)
    fun applyLiveControls(
        camera: Camera?,
        mode: CaptureMode,
        pro: ProManualSettings,
        caps: HardwareCapabilities,
        videoStabilization: Boolean
    ) {
        val cam = camera ?: return
        try {
            val cam2Control = Camera2CameraControl.from(cam.cameraControl)
            val options = CaptureRequestOptions.Builder()

            val hasCustomExposure = !pro.autoIso || !pro.autoShutter
            val useManualExposure = hasCustomExposure && caps.supportsManualSensor

            if (useManualExposure) {
                options.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AE_MODE,
                    CaptureRequest.CONTROL_AE_MODE_OFF
                )
                val targetIso = if (!pro.autoIso && caps.isoRange != null) {
                    pro.iso.coerceIn(caps.isoRange.lower, caps.isoRange.upper)
                } else {
                    (caps.isoRange?.lower ?: 100).coerceAtLeast(100)
                }
                val targetShutter = if (!pro.autoShutter && caps.exposureTimeRangeNs != null) {
                    pro.shutterTimeNs.coerceIn(caps.exposureTimeRangeNs.lower, caps.exposureTimeRangeNs.upper)
                } else {
                    16_666_667L
                }
                options.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, targetIso)
                options.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, targetShutter)
            } else {
                options.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AE_MODE,
                    CaptureRequest.CONTROL_AE_MODE_ON
                )
                if (caps.supportsAeLock) {
                    options.setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, pro.aeLocked)
                }
            }

            // Mode-specific scene/shutter hints
            when (mode) {
                CaptureMode.SPORTS, CaptureMode.PETS -> {
                    options.setCaptureRequestOption(
                        CaptureRequest.CONTROL_SCENE_MODE,
                        CaptureRequest.CONTROL_SCENE_MODE_SPORTS
                    )
                }
                CaptureMode.LANDSCAPE -> {
                    options.setCaptureRequestOption(
                        CaptureRequest.CONTROL_SCENE_MODE,
                        CaptureRequest.CONTROL_SCENE_MODE_LANDSCAPE
                    )
                }
                CaptureMode.NIGHT, CaptureMode.NIGHT_TRIPOD -> {
                    options.setCaptureRequestOption(
                        CaptureRequest.CONTROL_SCENE_MODE,
                        CaptureRequest.CONTROL_SCENE_MODE_NIGHT
                    )
                }
                CaptureMode.MONOCHROME -> {
                    options.setCaptureRequestOption(
                        CaptureRequest.CONTROL_EFFECT_MODE,
                        CaptureRequest.CONTROL_EFFECT_MODE_MONO
                    )
                }
                else -> {
                    options.setCaptureRequestOption(
                        CaptureRequest.CONTROL_EFFECT_MODE,
                        CaptureRequest.CONTROL_EFFECT_MODE_OFF
                    )
                }
            }

            // Manual focus vs Continuous AF
            if (!pro.autoFocus && caps.supportsManualFocus) {
                options.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AF_MODE,
                    CaptureRequest.CONTROL_AF_MODE_OFF
                )
                options.setCaptureRequestOption(
                    CaptureRequest.LENS_FOCUS_DISTANCE,
                    pro.focusDistance.coerceIn(0f, caps.minFocusDistance)
                )
            } else if (mode == CaptureMode.MACRO && caps.supportsManualFocus) {
                options.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AF_MODE,
                    CaptureRequest.CONTROL_AF_MODE_MACRO
                )
            } else {
                val afMode = if (mode == CaptureMode.VIDEO) {
                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
                } else {
                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                }
                options.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, afMode)
            }

            // White balance
            if (pro.whiteBalancePreset != WhiteBalancePreset.AUTO) {
                when (pro.whiteBalancePreset) {
                    WhiteBalancePreset.DAYLIGHT -> options.setCaptureRequestOption(
                        CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT
                    )
                    WhiteBalancePreset.CLOUDY -> options.setCaptureRequestOption(
                        CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT
                    )
                    WhiteBalancePreset.SHADE -> options.setCaptureRequestOption(
                        CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_SHADE
                    )
                    WhiteBalancePreset.TUNGSTEN -> options.setCaptureRequestOption(
                        CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT
                    )
                    WhiteBalancePreset.FLUORESCENT -> options.setCaptureRequestOption(
                        CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT
                    )
                    WhiteBalancePreset.CUSTOM -> {
                        options.setCaptureRequestOption(
                            CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_OFF
                        )
                        options.setCaptureRequestOption(
                            CaptureRequest.COLOR_CORRECTION_MODE,
                            CaptureRequest.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX
                        )
                        options.setCaptureRequestOption(
                            CaptureRequest.COLOR_CORRECTION_GAINS,
                            kelvinToRggbGains(pro.kelvinTemp, pro.wbTint)
                        )
                    }
                    WhiteBalancePreset.AUTO -> Unit
                }
            } else {
                options.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AWB_MODE,
                    CaptureRequest.CONTROL_AWB_MODE_AUTO
                )
            }

            if (caps.supportsAwbLock) {
                options.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_LOCK, pro.awbLocked)
            }

            // Variable aperture only if hardware supports > 1 aperture
            if (caps.availableApertures.size > 1 && pro.selectedAperture != null) {
                options.setCaptureRequestOption(CaptureRequest.LENS_APERTURE, pro.selectedAperture)
            }

            // AE Metering regions (SPOT / CENTER / MATRIX) when AE is active and hardware supports AE regions
            if (!useManualExposure && caps.maxAeRegions > 0) {
                val arrayRect = Camera2CameraInfo.from(cam.cameraInfo)
                    .getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
                if (arrayRect != null && arrayRect.width() > 0 && arrayRect.height() > 0) {
                    val region = computeMeteringRectangle(pro.meteringMode, arrayRect.width(), arrayRect.height())
                    options.setCaptureRequestOption(CaptureRequest.CONTROL_AE_REGIONS, arrayOf(region))
                }
            }

            // Stabilization (OIS + Video EIS)
            if (caps.supportsOpticalStabilization) {
                options.setCaptureRequestOption(
                    CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                    if (videoStabilization) CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON
                    else CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_OFF
                )
            }
            if (mode == CaptureMode.VIDEO && caps.supportsVideoStabilization) {
                options.setCaptureRequestOption(
                    CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                    if (videoStabilization) CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON
                    else CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF
                )
            }

            cam2Control.setCaptureRequestOptions(options.build())

            // Apply EV compensation if AE is active
            if (!useManualExposure && caps.evRange.lower < caps.evRange.upper) {
                val clampedEv = pro.evIndex.coerceIn(caps.evRange.lower, caps.evRange.upper)
                cam.cameraControl.setExposureCompensationIndex(clampedEv)
            }
        } catch (_: Exception) {
            // Some OEM Camera2 HALs reject certain combinations; fail silently without crashing preview
        }
    }

    fun computeMeteringRectangle(mode: MeteringMode, arrayWidth: Int, arrayHeight: Int): MeteringRectangle {
        val w = arrayWidth.coerceAtLeast(100)
        val h = arrayHeight.coerceAtLeast(100)
        return when (mode) {
            MeteringMode.SPOT -> {
                val rw = (w * 0.18f).roundToInt().coerceAtLeast(16)
                val rh = (h * 0.18f).roundToInt().coerceAtLeast(16)
                MeteringRectangle((w - rw) / 2, (h - rh) / 2, rw, rh, MeteringRectangle.METERING_WEIGHT_MAX)
            }
            MeteringMode.CENTER -> {
                val rw = (w * 0.45f).roundToInt().coerceAtLeast(32)
                val rh = (h * 0.45f).roundToInt().coerceAtLeast(32)
                MeteringRectangle((w - rw) / 2, (h - rh) / 2, rw, rh, 800)
            }
            MeteringMode.MATRIX -> {
                MeteringRectangle(0, 0, w, h, 500)
            }
        }
    }

    fun kelvinToRggbGains(kelvin: Int, tint: Int): RggbChannelVector {
        val norm = ((kelvin.coerceIn(2400, 9000) - 5500f) / 3500f)
        val r = (1.65f + norm * 0.65f).coerceIn(0.8f, 3.0f)
        val tintAdj = (tint / 100f) * 0.25f
        val g = (1.0f - tintAdj).coerceIn(0.75f, 1.4f)
        val b = (1.65f - norm * 0.70f).coerceIn(0.8f, 3.0f)
        return RggbChannelVector(r, g, g, b)
    }

    fun formatShutterSpeed(ns: Long): String {
        return if (ns >= 1_000_000_000L) {
            "${(ns / 1_000_000_000.0).roundToInt()}s"
        } else {
            val denom = (1_000_000_000.0 / ns.coerceAtLeast(1L)).roundToInt().coerceAtLeast(1)
            "1/$denom"
        }
    }
}
