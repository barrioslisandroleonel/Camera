package com.example.core

import android.content.Context
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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

object ExifMetadataHelper {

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
                        String.format("%.1fs", exposureTime)
                    } else {
                        "1/${(1.0 / exposureTime).toInt().coerceAtLeast(1)}s"
                    }
                } else null
                val apertureVal = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, -1.0)
                val aperture = if (apertureVal > 0) String.format("f/%.1f", apertureVal) else null
                val focalVal = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, -1.0)
                val focal = if (focalVal > 0) String.format("%.1f mm", focalVal) else null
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
        focalLengthMm: Float?
    ) = withContext(Dispatchers.IO) {
        try {
            val exif = ExifInterface(filePath)
            iso?.let { exif.setAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, it.toString()) }
            exposureTimeNs?.let { ns ->
                val sec = ns / 1_000_000_000.0
                exif.setAttribute(ExifInterface.TAG_EXPOSURE_TIME, sec.toString())
            }
            aperture?.let { exif.setAttribute(ExifInterface.TAG_F_NUMBER, it.toString()) }
            focalLengthMm?.let { exif.setAttribute(ExifInterface.TAG_FOCAL_LENGTH, it.toString()) }
            exif.setAttribute(ExifInterface.TAG_SOFTWARE, "Lumina AI Camera Pro")
            exif.saveAttributes()
        } catch (_: Exception) {
            // Non-fatal if file format doesn't support EXIF tags (e.g., PNG)
        }
    }
}
