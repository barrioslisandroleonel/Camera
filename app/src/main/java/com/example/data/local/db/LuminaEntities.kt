package com.example.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "photo_records")
data class PhotoRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val uriString: String,
    val originalUriString: String? = null,
    val displayName: String,
    val mimeType: String,
    val isVideo: Boolean = false,
    val isFavorite: Boolean = false,
    val isEdited: Boolean = false,
    val isRaw: Boolean = false,
    val isAiEnhanced: Boolean = false,
    val isScreenshot: Boolean = false,
    val isTrashed: Boolean = false,
    val albumName: String = "LuminaPro",
    val captureMode: String = "AUTO",
    val width: Int = 0,
    val height: Int = 0,
    val sizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val iso: String? = null,
    val shutterSpeed: String? = null,
    val aperture: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "albums")
data class AlbumEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val coverUriString: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "edit_history")
data class EditHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val targetUriString: String,
    val originalUriString: String,
    val adjustmentsJson: String,
    val summaryLabel: String,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "ai_history")
data class AiHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val toolName: String,
    val promptText: String,
    val sourceUriString: String,
    val outputUriString: String? = null,
    val resultSummary: String,
    val isRemoteGemini: Boolean,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "camera_profiles")
data class CameraProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val modeName: String,
    val aspectRatioName: String,
    val outputFormatName: String,
    val activeFilterId: String? = null,
    val hdrEnabled: Boolean = true,
    val proSettingsJson: String = "{}"
)

@Entity(tableName = "custom_filters")
data class CustomFilterEntity(
    @PrimaryKey val id: String,
    val name: String,
    val filterJson: String,
    val isFavorite: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)
