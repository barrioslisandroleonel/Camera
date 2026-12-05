package com.example.domain.model

enum class GalleryCategory(val label: String) {
    ALL("Todas"),
    VIDEOS("Vídeos"),
    FAVORITES("Favoritos"),
    EDITED("Editadas"),
    RAW("RAW"),
    AI_ENHANCED("IA Studio"),
    SCREENSHOTS("Capturas"),
    ALBUMS("Álbumes"),
    TRASH("Papelera")
}

enum class GallerySortOrder(val label: String) {
    NEWEST("Más recientes"),
    OLDEST("Más antiguas"),
    LARGEST("Mayor tamaño"),
    NAME("Nombre")
}

data class MediaItemRecord(
    val id: Long = 0L,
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

data class UserCameraProfile(
    val id: Long = 0L,
    val name: String,
    val modeName: String,
    val aspectRatioName: String,
    val outputFormatName: String,
    val activeFilterId: String?,
    val hdrEnabled: Boolean,
    val proSettingsJson: String
)
