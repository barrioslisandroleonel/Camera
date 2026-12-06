package com.example.core

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.exifinterface.media.ExifInterface
import com.example.domain.model.PerformanceProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class DeviceResourceProfile(
    val totalRamMb: Long,
    val availableRamMb: Long,
    val isLowRamDevice: Boolean,
    val recommendedPreviewMaxDim: Int,
    val recommendedExportMaxDim: Int,
    val thermalSeverityLabel: String,
    val isThermalThrottled: Boolean,
    val cpuAbi: String,
    val resolvedPerformanceTier: PerformanceProfile = PerformanceProfile.BALANCED,
    val batteryPercent: Int = -1,
    val isReduceMotionSystem: Boolean = false
)

object MemoryOptimizer {

    fun inspectDeviceProfile(context: Context): DeviceResourceProfile {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)

        val totalMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(512L)
        val availMb = (memInfo.availMem / (1024L * 1024L)).coerceAtLeast(64L)
        val isLowRam = (am?.isLowRamDevice == true) || totalMb <= 4200L

        val previewMax = when {
            totalMb <= 2400L -> 1080
            totalMb <= 4200L -> 1440
            else -> 1920
        }
        val exportMax = when {
            totalMb <= 2400L -> 3072
            totalMb <= 4200L -> 4096
            else -> 6144
        }

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val (thermalLabel, throttled) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null) {
            when (pm.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "Óptima" to false
                PowerManager.THERMAL_STATUS_LIGHT -> "Templada" to false
                PowerManager.THERMAL_STATUS_MODERATE -> "Moderada" to true
                PowerManager.THERMAL_STATUS_SEVERE -> "Alta (Protección)" to true
                PowerManager.THERMAL_STATUS_CRITICAL,
                PowerManager.THERMAL_STATUS_EMERGENCY,
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "Crítica" to true
                else -> "Normal" to false
            }
        } else {
            "Normal" to false
        }

        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "armeabi-v7a"
        val resolvedTier = when {
            throttled || am?.isLowRamDevice == true || totalMb <= 3200L -> PerformanceProfile.LOW
            totalMb <= 5500L -> PerformanceProfile.BALANCED
            else -> PerformanceProfile.HIGH
        }

        return DeviceResourceProfile(
            totalRamMb = totalMb,
            availableRamMb = availMb,
            isLowRamDevice = isLowRam,
            recommendedPreviewMaxDim = previewMax,
            recommendedExportMaxDim = exportMax,
            thermalSeverityLabel = thermalLabel,
            isThermalThrottled = throttled,
            cpuAbi = abi,
            resolvedPerformanceTier = resolvedTier,
            batteryPercent = readBatteryPercent(context),
            isReduceMotionSystem = isReduceMotionEnabled(context)
        )
    }

    fun resolveEffectivePerformanceProfile(
        requested: PerformanceProfile,
        device: DeviceResourceProfile?
    ): PerformanceProfile {
        if (device == null) return if (requested == PerformanceProfile.AUTO) PerformanceProfile.BALANCED else requested
        val base = if (requested == PerformanceProfile.AUTO) device.resolvedPerformanceTier else requested
        return if (device.isThermalThrottled && base == PerformanceProfile.HIGH) {
            PerformanceProfile.BALANCED
        } else {
            base
        }
    }

    fun readBatteryPercent(context: Context): Int {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val prop = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        if (prop in 0..100) return prop
        val sticky = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        return if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt().coerceIn(0, 100) else -1
    }

    fun isReduceMotionEnabled(context: Context): Boolean {
        return runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f) == 0f
        }.getOrDefault(false)
    }

    suspend fun decodeSampledBitmap(
        context: Context,
        uri: Uri,
        maxDimension: Int
    ): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return@withContext null

            val sampleSize = calculateInSampleSize(
                boundsOpts.outWidth,
                boundsOpts.outHeight,
                maxDimension,
                maxDimension
            )

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inMutable = true
            }

            val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext null

            val orientation = readExifOrientation(context, uri)
            val rotated = applyExifOrientation(rawBitmap, orientation)
            scaleToMaxDimension(rotated, maxDimension)
        } catch (_: OutOfMemoryError) {
            System.gc()
            null
        } catch (_: Exception) {
            null
        }
    }

    fun calculateInSampleSize(width: Int, height: Int, reqWidth: Int, reqHeight: Int): Int {
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    fun scaleToMaxDimension(bitmap: Bitmap, maxDim: Int): Bitmap {
        val currentMax = max(bitmap.width, bitmap.height)
        if (currentMax <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / currentMax.toFloat()
        val w = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, w, h, true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    fun prepareForAiPayload(bitmap: Bitmap, maxDim: Int = 1536): Bitmap {
        val currentMax = max(bitmap.width, bitmap.height)
        if (currentMax <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / currentMax.toFloat()
        val w = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    fun estimateJpegByteSize(bitmap: Bitmap, quality: Int = 90): Int {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.size()
    }

    private fun readExifOrientation(context: Context, uri: Uri): Int {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    fun isNetworkAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun isWifiConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }
}
