package com.example.capture

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.DngCreator
import android.hardware.camera2.TotalCaptureResult
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.util.Size
import com.example.camera_pro.ProCameraInteropHelper
import com.example.core.StorageManager
import com.example.domain.model.FlashModeOption
import com.example.domain.model.ProManualSettings
import com.example.domain.model.WhiteBalancePreset
import com.example.permissions.hasPermission
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.FileOutputStream

data class RawCaptureResult(
    val dngFile: File,
    val width: Int,
    val height: Int
)

/**
 * Genuine Camera2 RAW_SENSOR + DngCreator capture helper.
 * Yields CameraX preview briefly, captures RAW sensor buffer + TotalCaptureResult,
 * serializes a real Adobe DNG file, and releases hardware resources deterministically.
 */
object RawDngCaptureHelper {

    fun isRawSensorSupported(context: Context, cameraId: String): Boolean {
        return try {
            val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return false
            val chars = manager.getCameraCharacteristics(cameraId)
            val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: return false
            val hasRawCap = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)
            val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val rawSizes = map?.getOutputSizes(ImageFormat.RAW_SENSOR)
            hasRawCap && !rawSizes.isNullOrEmpty()
        } catch (_: Exception) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun captureRawDng(
        context: Context,
        cameraId: String,
        proSettings: ProManualSettings,
        flashMode: FlashModeOption
    ): RawCaptureResult = withContext(Dispatchers.IO) {
        require(context.hasPermission(Manifest.permission.CAMERA)) {
            "Permiso CAMERA requerido para captura RAW DNG."
        }
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: throw IllegalStateException("CameraManager no disponible.")
        val characteristics = manager.getCameraCharacteristics(cameraId)
        val caps = characteristics.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
        require(caps != null && caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)) {
            "El sensor activo ($cameraId) no soporta capacidad RAW_SENSOR."
        }
        val streamMap = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            ?: throw IllegalStateException("Mapa de flujos Camera2 no disponible.")
        val rawSize: Size = streamMap.getOutputSizes(ImageFormat.RAW_SENSOR)
            ?.maxByOrNull { it.width * it.height }
            ?: throw IllegalStateException("No hay resoluciones RAW_SENSOR disponibles en este sensor.")

        val thread = HandlerThread("LuminaRawDngThread").apply { start() }
        val handler = Handler(thread.looper)

        var cameraDevice: CameraDevice? = null
        var captureSession: CameraCaptureSession? = null
        var imageReader: ImageReader? = null
        var rawImage: Image? = null

        try {
            val deviceDeferred = CompletableDeferred<CameraDevice>()
            manager.openCamera(cameraId, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    deviceDeferred.complete(camera)
                }

                override fun onDisconnected(camera: CameraDevice) {
                    runCatching { camera.close() }
                    if (!deviceDeferred.isCompleted) {
                        deviceDeferred.completeExceptionally(IllegalStateException("Cámara desconectada durante captura RAW."))
                    }
                }

                override fun onError(camera: CameraDevice, error: Int) {
                    runCatching { camera.close() }
                    if (!deviceDeferred.isCompleted) {
                        deviceDeferred.completeExceptionally(IllegalStateException("Error Camera2 ($error) al abrir sensor RAW."))
                    }
                }
            }, handler)

            cameraDevice = withTimeout(6_000L) { deviceDeferred.await() }

            val imageDeferred = CompletableDeferred<Image>()
            imageReader = ImageReader.newInstance(rawSize.width, rawSize.height, ImageFormat.RAW_SENSOR, 2).apply {
                setOnImageAvailableListener({ reader ->
                    val img = runCatching { reader.acquireNextImage() }.getOrNull()
                    if (img != null && !imageDeferred.isCompleted) {
                        imageDeferred.complete(img)
                    } else {
                        img?.close()
                    }
                }, handler)
            }

            val sessionDeferred = CompletableDeferred<CameraCaptureSession>()
            @Suppress("DEPRECATION")
            cameraDevice.createCaptureSession(
                listOf(imageReader.surface),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        sessionDeferred.complete(session)
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        if (!sessionDeferred.isCompleted) {
                            sessionDeferred.completeExceptionally(
                                IllegalStateException("No se pudo configurar la sesión RAW_SENSOR.")
                            )
                        }
                    }
                },
                handler
            )
            captureSession = withTimeout(5_000L) { sessionDeferred.await() }

            val requestBuilder = cameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                addTarget(imageReader.surface)
                applyProSettingsToRawRequest(this, characteristics, proSettings, flashMode)
            }

            val resultDeferred = CompletableDeferred<TotalCaptureResult>()
            captureSession.capture(
                requestBuilder.build(),
                object : CameraCaptureSession.CaptureCallback() {
                    override fun onCaptureCompleted(
                        session: CameraCaptureSession,
                        request: CaptureRequest,
                        result: TotalCaptureResult
                    ) {
                        if (!resultDeferred.isCompleted) {
                            resultDeferred.complete(result)
                        }
                    }

                    override fun onCaptureFailed(
                        session: CameraCaptureSession,
                        request: CaptureRequest,
                        failure: android.hardware.camera2.CaptureFailure
                    ) {
                        if (!resultDeferred.isCompleted) {
                            resultDeferred.completeExceptionally(
                                IllegalStateException("Captura RAW fallida (reason=${failure.reason}).")
                            )
                        }
                    }
                },
                handler
            )

            val totalResult = withTimeout(10_000L) { resultDeferred.await() }
            rawImage = withTimeout(10_000L) { imageDeferred.await() }

            val dngTempFile = StorageManager.createTempFile(context, "RAW_SENSOR", "dng")
            DngCreator(characteristics, totalResult).use { dngCreator ->
                FileOutputStream(dngTempFile).use { fos ->
                    dngCreator.writeImage(fos, rawImage)
                }
            }

            RawCaptureResult(
                dngFile = dngTempFile,
                width = rawSize.width,
                height = rawSize.height
            )
        } finally {
            runCatching { rawImage?.close() }
            runCatching { captureSession?.close() }
            runCatching { cameraDevice?.close() }
            runCatching { imageReader?.close() }
            runCatching { thread.quitSafely() }
        }
    }

    private fun applyProSettingsToRawRequest(
        builder: CaptureRequest.Builder,
        characteristics: CameraCharacteristics,
        pro: ProManualSettings,
        flashMode: FlashModeOption
    ) {
        val manualSupported = characteristics.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            ?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) == true

        if (manualSupported && (!pro.autoIso || !pro.autoShutter)) {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            val isoRange = characteristics.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
            val targetIso = if (!pro.autoIso && isoRange != null) {
                pro.iso.coerceIn(isoRange.lower, isoRange.upper)
            } else {
                pro.iso
            }
            builder.set(CaptureRequest.SENSOR_SENSITIVITY, targetIso)
            val expRange = characteristics.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
            val targetExp = if (!pro.autoShutter && expRange != null) {
                pro.shutterTimeNs.coerceIn(expRange.lower, expRange.upper)
            } else {
                1_000_000_000L / 60L
            }
            builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, targetExp)
        } else {
            val aeMode = when (flashMode) {
                FlashModeOption.ON -> CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH
                FlashModeOption.AUTO -> CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH
                else -> CaptureRequest.CONTROL_AE_MODE_ON
            }
            builder.set(CaptureRequest.CONTROL_AE_MODE, aeMode)
            val evRange = characteristics.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE)
            if (evRange != null && evRange.upper > evRange.lower) {
                builder.set(
                    CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION,
                    pro.evIndex.coerceIn(evRange.lower, evRange.upper)
                )
            }
        }

        if (!pro.autoFocus) {
            val minFocus = characteristics.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
            if (minFocus > 0f) {
                builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, pro.focusDistance.coerceIn(0f, minFocus))
            }
        } else {
            builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
        }

        if (pro.whiteBalancePreset == WhiteBalancePreset.CUSTOM) {
            val gains = ProCameraInteropHelper.kelvinToRggbGains(pro.kelvinTemp, pro.wbTint)
            builder.set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_OFF)
            builder.set(CaptureRequest.COLOR_CORRECTION_MODE, CaptureRequest.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX)
            builder.set(CaptureRequest.COLOR_CORRECTION_GAINS, gains)
        } else {
            val awbMode = when (pro.whiteBalancePreset) {
                WhiteBalancePreset.AUTO -> CaptureRequest.CONTROL_AWB_MODE_AUTO
                WhiteBalancePreset.DAYLIGHT -> CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT
                WhiteBalancePreset.CLOUDY -> CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT
                WhiteBalancePreset.TUNGSTEN -> CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT
                WhiteBalancePreset.FLUORESCENT -> CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT
                WhiteBalancePreset.SHADE -> CaptureRequest.CONTROL_AWB_MODE_SHADE
                WhiteBalancePreset.CUSTOM -> CaptureRequest.CONTROL_AWB_MODE_AUTO
            }
            builder.set(CaptureRequest.CONTROL_AWB_MODE, awbMode)
        }
    }
}
