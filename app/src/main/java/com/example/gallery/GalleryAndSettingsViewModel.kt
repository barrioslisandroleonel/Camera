package com.example.gallery

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai_studio.LuminaAiRepository
import com.example.core.AppCheckDiagnostics
import com.example.core.AppCheckStatusReport
import com.example.core.AppCheckVerificationResult
import com.example.core.ExifMetadataHelper
import com.example.core.MemoryOptimizer
import com.example.core.PhotoExifInfo
import com.example.core.StorageManager
import com.example.core.StorageStatus
import com.example.core.verifyAppCheckTokenHealth
import com.example.data.local.db.AiHistoryEntity
import com.example.data.local.db.AlbumEntity
import com.example.data.local.preferences.LuminaAppSettings
import com.example.data.local.preferences.LuminaPreferencesRepository
import com.example.data.repository.MediaRepository
import com.example.domain.model.GalleryCategory
import com.example.domain.model.GallerySortOrder
import com.example.domain.model.MediaItemRecord
import com.example.domain.model.ProManualSettings
import com.example.domain.model.UserCameraProfile
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DiagnosticCheckState(
    val isRunning: Boolean = false,
    val lastVerification: AppCheckVerificationResult? = null,
    val checkedAtMillis: Long? = null
)

data class GalleryFilterState(
    val category: GalleryCategory = GalleryCategory.ALL,
    val sortOrder: GallerySortOrder = GallerySortOrder.NEWEST,
    val searchQuery: String = "",
    val selectedAlbumFilter: String? = null,
    val selectedIds: Set<Long> = emptySet(),
    val inspectedItem: MediaItemRecord? = null,
    val inspectedExif: PhotoExifInfo? = null
)

class GalleryAndSettingsViewModel(
    application: Application,
    private val mediaRepo: MediaRepository,
    private val preferencesRepo: LuminaPreferencesRepository
) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val proSettingsAdapter = moshi.adapter(ProManualSettings::class.java)

    init {
        viewModelScope.launch {
            mediaRepo.ensureDefaultProfiles()
        }
    }

    private val _filterState = MutableStateFlow(GalleryFilterState())
    val filterState: StateFlow<GalleryFilterState> = _filterState.asStateFlow()

    val settings: StateFlow<LuminaAppSettings> = preferencesRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LuminaAppSettings())

    val albums: StateFlow<List<AlbumEntity>> = mediaRepo.albums
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val aiHistory: StateFlow<List<AiHistoryEntity>> = mediaRepo.aiHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val profiles: StateFlow<List<UserCameraProfile>> = mediaRepo.profiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredMedia: StateFlow<List<MediaItemRecord>> = combine(
        mediaRepo.mediaItems,
        _filterState
    ) { items, filter ->
        val base = when (filter.category) {
            GalleryCategory.TRASH -> items.filter { it.isTrashed }
            GalleryCategory.ALL -> items.filter { !it.isTrashed }
            GalleryCategory.VIDEOS -> items.filter { !it.isTrashed && it.isVideo }
            GalleryCategory.FAVORITES -> items.filter { !it.isTrashed && it.isFavorite }
            GalleryCategory.EDITED -> items.filter { !it.isTrashed && it.isEdited }
            GalleryCategory.RAW -> items.filter { !it.isTrashed && it.isRaw }
            GalleryCategory.AI_ENHANCED -> items.filter { !it.isTrashed && it.isAiEnhanced }
            GalleryCategory.SCREENSHOTS -> items.filter { !it.isTrashed && it.isScreenshot }
            GalleryCategory.ALBUMS -> items.filter {
                !it.isTrashed && (filter.selectedAlbumFilter == null || it.albumName == filter.selectedAlbumFilter)
            }
        }

        val searched = if (filter.searchQuery.isBlank()) base else {
            val q = filter.searchQuery.trim().lowercase()
            base.filter {
                it.displayName.lowercase().contains(q) ||
                    it.captureMode.lowercase().contains(q) ||
                    it.albumName.lowercase().contains(q)
            }
        }

        when (filter.sortOrder) {
            GallerySortOrder.NEWEST -> searched.sortedByDescending { it.createdAtMillis }
            GallerySortOrder.OLDEST -> searched.sortedBy { it.createdAtMillis }
            GallerySortOrder.LARGEST -> searched.sortedByDescending { it.sizeBytes }
            GallerySortOrder.NAME -> searched.sortedBy { it.displayName.lowercase() }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _storageStatus = MutableStateFlow(StorageManager.queryAvailableStorage(appContext))
    val storageStatus: StateFlow<StorageStatus> = _storageStatus.asStateFlow()

    val appCheckReport: StateFlow<AppCheckStatusReport> = AppCheckDiagnostics.reportFlow

    private val _diagnosticCheckState = MutableStateFlow(DiagnosticCheckState())
    val diagnosticCheckState: StateFlow<DiagnosticCheckState> = _diagnosticCheckState.asStateFlow()

    private val _tempClearedMessage = MutableStateFlow<String?>(null)
    val tempClearedMessage: StateFlow<String?> = _tempClearedMessage.asStateFlow()

    fun runFullGeminiAndAppCheckDiagnostic() {
        if (_diagnosticCheckState.value.isRunning) return
        viewModelScope.launch {
            _diagnosticCheckState.value = DiagnosticCheckState(isRunning = true)
            val report = AppCheckDiagnostics.lastReport
            val (localOk, localMsg) = verifyAppCheckTokenHealth()
            val hasNet = MemoryOptimizer.isNetworkAvailable(appContext)
            if (!hasNet) {
                _diagnosticCheckState.value = DiagnosticCheckState(
                    isRunning = false,
                    lastVerification = AppCheckVerificationResult(
                        localTokenIssued = localOk,
                        localMessage = localMsg,
                        providerStatus = report.status,
                        serverVerified = false,
                        serverMessage = "Sin conexión a Internet; no se pudo probar la respuesta remota de Gemini. Los motores locales funcionan con normalidad."
                    ),
                    checkedAtMillis = System.currentTimeMillis()
                )
                return@launch
            }
            val aiRepo = LuminaAiRepository()
            val remoteResult = try {
                aiRepo.verifyRemoteGeminiConnectivity()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Result.failure(t)
            }
            val serverOk = remoteResult.isSuccess
            val serverMsg = remoteResult.fold(
                onSuccess = { it },
                onFailure = { LuminaAiRepository.classifyAiFailure(it).userMessage }
            )
            _diagnosticCheckState.value = DiagnosticCheckState(
                isRunning = false,
                lastVerification = AppCheckVerificationResult(
                    localTokenIssued = localOk,
                    localMessage = localMsg,
                    providerStatus = report.status,
                    serverVerified = serverOk,
                    serverMessage = serverMsg
                ),
                checkedAtMillis = System.currentTimeMillis()
            )
        }
    }

    fun setCategory(cat: GalleryCategory) = _filterState.update { it.copy(category = cat, selectedIds = emptySet()) }
    fun setSortOrder(order: GallerySortOrder) = _filterState.update { it.copy(sortOrder = order) }
    fun setSearchQuery(q: String) = _filterState.update { it.copy(searchQuery = q) }
    fun setAlbumFilter(album: String?) = _filterState.update { it.copy(selectedAlbumFilter = album) }

    fun toggleSelection(id: Long) {
        _filterState.update { state ->
            val next = if (id in state.selectedIds) state.selectedIds - id else state.selectedIds + id
            state.copy(selectedIds = next)
        }
    }

    fun selectAll(ids: List<Long>) {
        _filterState.update { it.copy(selectedIds = ids.toSet()) }
    }

    fun toggleSelectedFavorite(items: List<MediaItemRecord>) {
        val selectedIds = _filterState.value.selectedIds
        if (selectedIds.isEmpty()) return
        val selectedItems = items.filter { it.id in selectedIds }
        val targetFav = selectedItems.any { !it.isFavorite }
        viewModelScope.launch {
            selectedItems.forEach { item ->
                mediaRepo.toggleFavorite(item.id, targetFav)
            }
            clearSelection()
        }
    }

    fun clearSelection() = _filterState.update { it.copy(selectedIds = emptySet()) }

    fun inspectItem(item: MediaItemRecord?) {
        _filterState.update { it.copy(inspectedItem = item, inspectedExif = null) }
        if (item != null && !item.isVideo) {
            viewModelScope.launch {
                val exif = ExifMetadataHelper.readExif(appContext, Uri.parse(item.uriString))
                _filterState.update { it.copy(inspectedExif = exif) }
            }
        }
    }

    fun importFromPhotoPicker(uris: List<Uri>) {
        viewModelScope.launch {
            uris.forEach { uri -> mediaRepo.importPickedUri(uri) }
        }
    }

    fun toggleFavorite(item: MediaItemRecord) {
        val nextFav = !item.isFavorite
        _filterState.update { state ->
            if (state.inspectedItem?.id == item.id) {
                state.copy(inspectedItem = state.inspectedItem.copy(isFavorite = nextFav))
            } else state
        }
        viewModelScope.launch { mediaRepo.toggleFavorite(item.id, nextFav) }
    }

    fun moveItemToTrash(id: Long) {
        viewModelScope.launch {
            mediaRepo.moveToTrash(id)
            _filterState.update { state ->
                state.copy(selectedIds = state.selectedIds - id)
            }
        }
    }

    fun moveSelectedToTrash() {
        val ids = _filterState.value.selectedIds.toList()
        viewModelScope.launch {
            ids.forEach { mediaRepo.moveToTrash(it) }
            clearSelection()
        }
    }

    fun restoreFromTrash(id: Long) {
        viewModelScope.launch { mediaRepo.restoreFromTrash(id) }
    }

    fun deleteForever(id: Long) {
        viewModelScope.launch { mediaRepo.deleteForever(id) }
    }

    fun emptyTrash(trashedIds: List<Long>) {
        viewModelScope.launch {
            trashedIds.forEach { mediaRepo.deleteForever(it) }
            clearSelection()
        }
    }

    fun createAlbum(name: String) {
        viewModelScope.launch { mediaRepo.createAlbum(name) }
    }

    fun assignItemToAlbum(id: Long, albumName: String) {
        _filterState.update { state ->
            if (state.inspectedItem?.id == id) {
                state.copy(inspectedItem = state.inspectedItem.copy(albumName = albumName))
            } else state
        }
        viewModelScope.launch { mediaRepo.moveToAlbum(id, albumName) }
    }

    fun moveSelectedToAlbum(albumName: String) {
        val ids = _filterState.value.selectedIds.toList()
        viewModelScope.launch {
            ids.forEach { mediaRepo.moveToAlbum(it, albumName) }
            clearSelection()
        }
    }

    fun updateSettings(transform: (LuminaAppSettings) -> LuminaAppSettings) {
        viewModelScope.launch { preferencesRepo.updateSettings(transform) }
    }

    fun resetAllSettings() {
        viewModelScope.launch {
            preferencesRepo.resetToDefaults()
            _tempClearedMessage.value = "Ajustes restablecidos a valores óptimos"
        }
    }

    fun saveCustomProfile(
        name: String,
        modeName: String,
        aspectName: String,
        formatName: String,
        filterId: String?,
        proSettings: ProManualSettings = ProManualSettings()
    ) {
        viewModelScope.launch {
            val proJson = runCatching { proSettingsAdapter.toJson(proSettings) }.getOrDefault("{}")
            mediaRepo.saveProfile(
                UserCameraProfile(
                    name = name,
                    modeName = modeName,
                    aspectRatioName = aspectName,
                    outputFormatName = formatName,
                    activeFilterId = filterId,
                    hdrEnabled = settings.value.hdrAuto,
                    proSettingsJson = proJson
                )
            )
        }
    }

    fun deleteProfile(id: Long) {
        viewModelScope.launch { mediaRepo.deleteProfile(id) }
    }

    fun clearAiHistory() {
        viewModelScope.launch { mediaRepo.clearAiHistory() }
    }

    fun cleanTempStorage() {
        val freed = StorageManager.clearTempFiles(appContext)
        _storageStatus.value = StorageManager.queryAvailableStorage(appContext)
        _tempClearedMessage.value = "Liberados ${freed / 1024} KB de caché temporal"
    }

    fun dismissTempMessage() {
        _tempClearedMessage.value = null
    }
}
