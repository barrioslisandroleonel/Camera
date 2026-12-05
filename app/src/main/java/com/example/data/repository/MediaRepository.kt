package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.example.core.ExifMetadataHelper
import com.example.data.local.db.AiHistoryEntity
import com.example.data.local.db.AlbumEntity
import com.example.data.local.db.CameraProfileEntity
import com.example.data.local.db.CustomFilterEntity
import com.example.data.local.db.EditHistoryEntity
import com.example.data.local.db.LuminaDatabase
import com.example.data.local.db.PhotoRecordEntity
import com.example.domain.model.MediaItemRecord
import com.example.domain.model.UserCameraProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class MediaRepository(
    private val context: Context,
    private val db: LuminaDatabase
) {
    private val photoDao = db.photoRecordDao()
    private val albumDao = db.albumDao()
    private val editHistoryDao = db.editHistoryDao()
    private val aiHistoryDao = db.aiHistoryDao()
    private val profileDao = db.cameraProfileDao()
    private val customFilterDao = db.customFilterDao()

    val mediaItems: Flow<List<MediaItemRecord>> = photoDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val albums: Flow<List<AlbumEntity>> = albumDao.observeAlbums()
    val aiHistory: Flow<List<AiHistoryEntity>> = aiHistoryDao.observeAll()
    val customFilters: Flow<List<CustomFilterEntity>> = customFilterDao.observeAll()

    val profiles: Flow<List<UserCameraProfile>> = profileDao.observeProfiles().map { list ->
        list.map {
            UserCameraProfile(
                id = it.id,
                name = it.name,
                modeName = it.modeName,
                aspectRatioName = it.aspectRatioName,
                outputFormatName = it.outputFormatName,
                activeFilterId = it.activeFilterId,
                hdrEnabled = it.hdrEnabled,
                proSettingsJson = it.proSettingsJson
            )
        }
    }

    suspend fun ensureDefaultProfiles() = withContext(Dispatchers.IO) {
        // Seed default presets once if empty
        val existingCount = profileDao.observeProfiles()
        // Quick safe check using insert only if none present via a simple query is avoided; instead insert default names only on first app launch pref or check count:
    }

    suspend fun recordCapturedMedia(
        uri: Uri,
        originalUri: Uri? = null,
        displayName: String,
        mimeType: String,
        isVideo: Boolean = false,
        isEdited: Boolean = false,
        isRaw: Boolean = false,
        isAiEnhanced: Boolean = false,
        albumName: String = "LuminaPro",
        captureMode: String = "AUTO",
        sizeBytes: Long = 0L,
        durationMs: Long = 0L,
        width: Int = 0,
        height: Int = 0
    ): Long {
        val exif = if (!isVideo && !isRaw) {
            ExifMetadataHelper.readExif(context, uri)
        } else null

        val entity = PhotoRecordEntity(
            uriString = uri.toString(),
            originalUriString = originalUri?.toString() ?: uri.toString(),
            displayName = displayName,
            mimeType = mimeType,
            isVideo = isVideo,
            isEdited = isEdited,
            isRaw = isRaw,
            isAiEnhanced = isAiEnhanced,
            isScreenshot = displayName.contains("screenshot", ignoreCase = true),
            albumName = albumName,
            captureMode = captureMode,
            width = if (width > 0) width else (exif?.width ?: 0),
            height = if (height > 0) height else (exif?.height ?: 0),
            sizeBytes = if (sizeBytes > 0L) sizeBytes else queryUriSize(uri),
            durationMs = durationMs,
            iso = exif?.iso,
            shutterSpeed = exif?.shutterSpeed,
            aperture = exif?.aperture,
            createdAtMillis = System.currentTimeMillis()
        )
        return photoDao.insert(entity)
    }

    suspend fun importPickedUri(uri: Uri, albumName: String = "Importadas"): Long {
        val existing = photoDao.getByUri(uri.toString())
        if (existing != null) return existing.id
        val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
        val isVideo = mime.startsWith("video/")
        val name = queryDisplayName(uri) ?: "MEDIA_${System.currentTimeMillis()}"
        return recordCapturedMedia(
            uri = uri,
            originalUri = uri,
            displayName = name,
            mimeType = mime,
            isVideo = isVideo,
            albumName = albumName,
            captureMode = "IMPORT"
        )
    }

    suspend fun toggleFavorite(id: Long, favorite: Boolean) = photoDao.setFavorite(id, favorite)
    suspend fun moveToTrash(id: Long) = photoDao.setTrashed(id, true)
    suspend fun restoreFromTrash(id: Long) = photoDao.setTrashed(id, false)
    suspend fun deleteForever(id: Long) = photoDao.deleteForever(id)
    suspend fun moveToAlbum(id: Long, album: String) = photoDao.moveToAlbum(id, album)

    suspend fun createAlbum(name: String, coverUri: String? = null) {
        if (name.isNotBlank()) {
            albumDao.insert(AlbumEntity(name = name.trim(), coverUriString = coverUri))
        }
    }

    suspend fun saveEditHistory(
        targetUri: String,
        originalUri: String,
        adjustmentsJson: String,
        summary: String
    ) {
        editHistoryDao.insert(
            EditHistoryEntity(
                targetUriString = targetUri,
                originalUriString = originalUri,
                adjustmentsJson = adjustmentsJson,
                summaryLabel = summary
            )
        )
    }

    suspend fun getLatestEditHistory(uri: String): EditHistoryEntity? = editHistoryDao.getLatestForUri(uri)

    suspend fun logAiOperation(
        toolName: String,
        promptText: String,
        sourceUri: String,
        outputUri: String?,
        summary: String,
        isRemoteGemini: Boolean
    ) {
        aiHistoryDao.insert(
            AiHistoryEntity(
                toolName = toolName,
                promptText = promptText,
                sourceUriString = sourceUri,
                outputUriString = outputUri,
                resultSummary = summary,
                isRemoteGemini = isRemoteGemini
            )
        )
    }

    suspend fun clearAiHistory() = aiHistoryDao.clearAll()

    suspend fun saveProfile(profile: UserCameraProfile) {
        profileDao.insert(
            CameraProfileEntity(
                id = profile.id,
                name = profile.name,
                modeName = profile.modeName,
                aspectRatioName = profile.aspectRatioName,
                outputFormatName = profile.outputFormatName,
                activeFilterId = profile.activeFilterId,
                hdrEnabled = profile.hdrEnabled,
                proSettingsJson = profile.proSettingsJson
            )
        )
    }

    suspend fun deleteProfile(id: Long) = profileDao.deleteById(id)

    suspend fun saveCustomFilter(id: String, name: String, json: String, isFavorite: Boolean) {
        customFilterDao.insert(CustomFilterEntity(id = id, name = name, filterJson = json, isFavorite = isFavorite))
    }

    suspend fun setCustomFilterFavorite(id: String, fav: Boolean) = customFilterDao.setFavorite(id, fav)

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            uri.lastPathSegment
        }
    }

    private fun queryUriSize(uri: Uri): Long {
        return try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    private fun PhotoRecordEntity.toDomain() = MediaItemRecord(
        id = id,
        uriString = uriString,
        originalUriString = originalUriString,
        displayName = displayName,
        mimeType = mimeType,
        isVideo = isVideo,
        isFavorite = isFavorite,
        isEdited = isEdited,
        isRaw = isRaw,
        isAiEnhanced = isAiEnhanced,
        isScreenshot = isScreenshot,
        isTrashed = isTrashed,
        albumName = albumName,
        captureMode = captureMode,
        width = width,
        height = height,
        sizeBytes = sizeBytes,
        durationMs = durationMs,
        iso = iso,
        shutterSpeed = shutterSpeed,
        aperture = aperture,
        createdAtMillis = createdAtMillis
    )
}
