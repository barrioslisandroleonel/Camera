package com.example.core

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PhotoExifInfo(
    val width: Int = 0,
    val height: Int = 0,
    val iso: String? = null,
    val shutterSpeed: String? = null,
    val aperture: String? = null,
    val focalLength: String? = null,
    val dateTaken: String? = null,
    val whiteBalance: String? = null,
    val deviceModel: String? = null,
    val flashUsed: String? = null
)

data class ExifWriteMetadata(
    val iso: Int? = null,
    val exposureTimeNs: Long? = null,
    val aperture: Float? = null,
    val focalLengthMm: Float? = null,
    val whiteBalanceManual: Boolean = false,
    val flashFired: Boolean? = null
)

object ExifMetadataHelper {

    private val exifDateFormat = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US)

    suspend fun readExif(context: Context, uri: Uri): PhotoExifInfo = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                val width = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
                val height = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
                val iso = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
                    ?: exif.getAttribute("ISOSpeedRatings")
                val exposureTime = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, -1.0)
                val shutter = if (exposureTime > 0) {
                    if (exposureTime >= 1.0) {
                        String.format(Locale.US, "%.1fs", exposureTime)
                    } else {
                        "1/${(1.0 / exposureTime).toInt().coerceAtLeast(1)}s"
                    }
                } else null
                val apertureVal = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, -1.0)
                val aperture = if (apertureVal > 0) String.format(Locale.US, "f/%.1f", apertureVal) else null
                val focalVal = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, -1.0)
                val focal = if (focalVal > 0) String.format(Locale.US, "%.1f mm", focalVal) else null
                val date = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                val wbInt = exif.getAttributeInt(ExifInterface.TAG_WHITE_BALANCE, -1)
                val wb = when (wbInt) {
                    ExifInterface.WHITE_BALANCE_AUTO.toInt() -> "Automático"
                    ExifInterface.WHITE_BALANCE_MANUAL.toInt() -> "Manual"
                    else -> null
                }
                val model = exif.getAttribute(ExifInterface.TAG_MODEL)
                val flashInt = exif.getAttributeInt(ExifInterface.TAG_FLASH, -1)
                val flash = if (flashInt >= 0) {
                    if ((flashInt and 1) != 0) "Disparado" else "Sin flash"
                } else null

                PhotoExifInfo(
                    width = width,
                    height = height,
                    iso = iso?.let { "ISO $it" },
                    shutterSpeed = shutter,
                    aperture = aperture,
                    focalLength = focal,
                    dateTaken = date,
                    whiteBalance = wb,
                    deviceModel = model,
                    flashUsed = flash
                )
            } ?: PhotoExifInfo()
        } catch (_: Exception) {
            PhotoExifInfo()
        }
    }

    suspend fun writeCustomExif(
        filePath: String,
        iso: Int?,
        exposureTimeNs: Long?,
        aperture: Float?,
        focalLengthMm: Float?,
        whiteBalanceManual: Boolean = false,
        flashFired: Boolean? = null
    ) = withContext(Dispatchers.IO) {
        try {
            val exif = ExifInterface(filePath)
            val nowFormatted = exifDateFormat.format(Date())
            exif.setAttribute(ExifInterface.TAG_DATETIME, nowFormatted)
            exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, nowFormatted)
            iso?.takeIf { it > 0 }?.let {
                exif.setAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, it.toString())
            }
            exposureTimeNs?.takeIf { it > 0L }?.let { ns ->
                val sec = ns / 1_000_000_000.0
                exif.setAttribute(ExifInterface.TAG_EXPOSURE_TIME, String.format(Locale.US, "%.6f", sec))
            }
            aperture?.takeIf { it > 0f }?.let {
                exif.setAttribute(ExifInterface.TAG_F_NUMBER, String.format(Locale.US, "%.2f", it))
            }
            focalLengthMm?.takeIf { it > 0f }?.let {
                val scaled = (it * 100f).toInt().coerceAtLeast(1)
                exif.setAttribute(ExifInterface.TAG_FOCAL_LENGTH, "$scaled/100")
            }
            exif.setAttribute(
                ExifInterface.TAG_WHITE_BALANCE,
                if (whiteBalanceManual) ExifInterface.WHITE_BALANCE_MANUAL.toString()
                else ExifInterface.WHITE_BALANCE_AUTO.toString()
            )
            flashFired?.let { fired ->
                exif.setAttribute(ExifInterface.TAG_FLASH, if (fired) "1" else "0")
            }
            exif.setAttribute(ExifInterface.TAG_MAKE, Build.MANUFACTURER)
            exif.setAttribute(ExifInterface.TAG_MODEL, Build.MODEL)
            exif.setAttribute(ExifInterface.TAG_SOFTWARE, "Lumina AI Camera Pro")
            exif.saveAttributes()
        } catch (_: Exception) {
            // Non-fatal if file format doesn't support EXIF tags (e.g., PNG)
        }
    }
}
