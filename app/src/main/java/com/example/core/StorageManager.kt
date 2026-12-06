package com.example.core

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class OutputImageFormat(
    val label: String,
    val extension: String,
    val mimeType: String
) {
    JPEG("JPEG", "jpg", "image/jpeg"),
    PNG("PNG", "png", "image/png"),
    WEBP("WebP", "webp", "image/webp"),
    HEIF("HEIF/HEIC", "heic", "image/heic"),
    DNG("RAW (DNG)", "dng", "image/x-adobe-dng"),
    RAW_PLUS_JPEG("RAW + JPEG", "jpg", "image/jpeg")
}

data class StorageStatus(
    val freeBytes: Long,
    val totalBytes: Long,
    val formattedFree: String,
    val estimatedPhotosRemaining: Int
)

object StorageManager {

    private val timestampFormat = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US)

    fun queryAvailableStorage(context: Context): StorageStatus {
        return try {
            val path = context.filesDir
            val stat = StatFs(path.absolutePath)
            val free = stat.availableBytes
            val total = stat.totalBytes
            val gb = free / (1024.0 * 1024.0 * 1024.0)
            val mb = free / (1024.0 * 1024.0)
            val formatted = if (gb >= 1.0) {
                String.format(Locale.US, "%.1f GB", gb)
            } else {
                String.format(Locale.US, "%.0f MB", mb)
            }
            val estPhotos = (free / (4_500_000L)).toInt().coerceAtLeast(0)
            StorageStatus(free, total, formatted, estPhotos)
        } catch (_: Exception) {
            StorageStatus(0L, 0L, "--", 0)
        }
    }

    fun getAppMediaDirectory(context: Context): File {
        val dir = File(context.filesDir, "lumina_media")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getOriginalsDirectory(context: Context): File {
        val dir = File(getAppMediaDirectory(context), "originals")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun createTempFile(context: Context, prefix: String, extension: String): File {
        val dir = File(context.cacheDir, "lumina_tmp")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "${prefix}_${timestampFormat.format(Date())}.$extension")
    }

    fun clearTempFiles(context: Context): Long {
        val dir = File(context.cacheDir, "lumina_tmp")
        if (!dir.exists()) return 0L
        var freed = 0L
        dir.listFiles()?.forEach { file ->
            freed += file.length()
            file.delete()
        }
        return freed
    }

    suspend fun saveBitmapNonDestructiveOriginal(
        context: Context,
        bitmap: Bitmap,
        prefix: String = "ORIG"
    ): Uri = withContext(Dispatchers.IO) {
        val file = File(
            getOriginalsDirectory(context),
            "${prefix}_${timestampFormat.format(Date())}.png"
        )
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        Uri.fromFile(file)
    }

    data class SavedImageResult(
        val uri: Uri,
        val sizeBytes: Long,
        val effectiveFormat: OutputImageFormat,
        val losslessMasterUri: Uri? = null
    )

    fun resolveEffectiveFormat(format: OutputImageFormat): OutputImageFormat = when {
        format == OutputImageFormat.HEIF -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) OutputImageFormat.WEBP else OutputImageFormat.JPEG
        format == OutputImageFormat.DNG -> OutputImageFormat.DNG
        format == OutputImageFormat.RAW_PLUS_JPEG -> OutputImageFormat.JPEG
        else -> format
    }

    suspend fun saveBitmapToGalleryAndLocal(
        context: Context,
        bitmap: Bitmap,
        format: OutputImageFormat,
        quality: Int = 95,
        folderName: String = "LuminaPro",
        filePrefix: String = "LUM",
        exifMetadata: ExifWriteMetadata? = null
    ): Result<Pair<Uri, Long>> = saveBitmapWithMetadata(
        context = context,
        bitmap = bitmap,
        format = format,
        quality = quality,
        folderName = folderName,
        filePrefix = filePrefix,
        exifMetadata = exifMetadata
    ).map { it.uri to it.sizeBytes }

    suspend fun saveBitmapWithMetadata(
        context: Context,
        bitmap: Bitmap,
        format: OutputImageFormat,
        quality: Int = 95,
        folderName: String = "LuminaPro",
        filePrefix: String = "LUM",
        exifMetadata: ExifWriteMetadata? = null
    ): Result<SavedImageResult> = withContext(Dispatchers.IO) {
        runCatching {
            val effectiveFormat = resolveEffectiveFormat(format)

            // When user requests RAW + JPEG, also preserve an uncompressed PNG archival copy
            val losslessMasterUri = if (format == OutputImageFormat.RAW_PLUS_JPEG) {
                saveBitmapNonDestructiveOriginal(context, bitmap, prefix = "${filePrefix}_MASTER")
            } else null

            val fileName = "${filePrefix}_${timestampFormat.format(Date())}.${effectiveFormat.extension}"
            val compressFormat = when (effectiveFormat) {
                OutputImageFormat.PNG -> Bitmap.CompressFormat.PNG
                OutputImageFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                else -> Bitmap.CompressFormat.JPEG
            }

            // Always persist a reliable local copy for non-destructive access
            val localFile = File(getAppMediaDirectory(context), fileName)
            FileOutputStream(localFile).use { out ->
                bitmap.compress(compressFormat, quality.coerceIn(50, 100), out)
            }

            // Stamp EXIF metadata before MediaStore publish so system gallery & Lumina inspector read full telemetry
            if (effectiveFormat != OutputImageFormat.PNG) {
                val meta = exifMetadata ?: ExifWriteMetadata()
                ExifMetadataHelper.writeCustomExif(
                    filePath = localFile.absolutePath,
                    iso = meta.iso,
                    exposureTimeNs = meta.exposureTimeNs,
                    aperture = meta.aperture,
                    focalLengthMm = meta.focalLengthMm,
                    whiteBalanceManual = meta.whiteBalanceManual,
                    flashFired = meta.flashFired
                )
            }

            val sizeBytes = localFile.length()

            // Also publish to public MediaStore Pictures/folderName so system gallery sees it
            val mediaStoreUri = publishImageToMediaStore(
                context = context,
                sourceFile = localFile,
                fileName = fileName,
                mimeType = effectiveFormat.mimeType,
                folderName = folderName
            )

            SavedImageResult(
                uri = mediaStoreUri ?: Uri.fromFile(localFile),
                sizeBytes = sizeBytes,
                effectiveFormat = effectiveFormat,
                losslessMasterUri = losslessMasterUri
            )
        }
    }

    private fun publishImageToMediaStore(
        context: Context,
        sourceFile: File,
        fileName: String,
        mimeType: String,
        folderName: String
    ): Uri? {
        return try {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$folderName")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        } catch (_: Exception) {
            null
        }
    }

    suspend fun publishRawDngFileToMediaStore(
        context: Context,
        tempDngFile: File,
        folderName: String = "LuminaPro",
        filePrefix: String = "RAW"
    ): Result<SavedImageResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(tempDngFile.exists() && tempDngFile.length() > 0L) {
                "El archivo DNG generado está vacío o no existe."
            }
            val fileName = "${filePrefix}_${timestampFormat.format(Date())}.dng"
            val localFile = File(getAppMediaDirectory(context), fileName)
            tempDngFile.copyTo(localFile, overwrite = true)
            val sizeBytes = localFile.length()
            val mediaStoreUri = publishImageToMediaStore(
                context = context,
                sourceFile = localFile,
                fileName = fileName,
                mimeType = OutputImageFormat.DNG.mimeType,
                folderName = folderName
            )
            SavedImageResult(
                uri = mediaStoreUri ?: Uri.fromFile(localFile),
                sizeBytes = sizeBytes,
                effectiveFormat = OutputImageFormat.DNG
            )
        }
    }

    suspend fun copyFileToMediaStore(
        context: Context,
        sourceFile: File,
        mimeType: String,
        folderName: String = "LuminaPro"
    ): Uri? = withContext(Dispatchers.IO) {
        try {
            val isVideo = mimeType.startsWith("video/")
            val collection = if (isVideo) {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, sourceFile.name)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val baseDir = if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "$baseDir/$folderName")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(collection, values) ?: return@withContext null
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { it.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        } catch (_: Exception) {
            null
        }
    }

    fun toShareableUri(context: Context, uri: Uri): Uri {
        if (uri.scheme == "file" && uri.path != null) {
            val file = File(uri.path!!)
            if (file.exists()) {
                return FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file
                )
            }
        }
        return uri
    }
}
