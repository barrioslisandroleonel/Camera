package com.example.editor

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.MemoryOptimizer
import com.example.core.OutputImageFormat
import com.example.core.StorageManager
import com.example.data.local.preferences.LuminaAppSettings
import com.example.data.repository.MediaRepository
import com.example.domain.model.BackgroundStudioEffect
import com.example.domain.model.EditorAdjustments
import com.example.domain.model.FilterCategory
import com.example.domain.model.FilterDefinition
import com.example.domain.model.FrameStyle
import com.example.domain.model.LocalMaskAdjustment
import com.example.domain.model.SpotRetouchAction
import com.example.domain.model.TextOverlayItem
import com.example.filters.CubeLut3D
import com.example.filters.FilterLibrary
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class EditorUiState(
    val sourceUri: Uri? = null,
    val originalUri: Uri? = null,
    val previewSourceBitmap: Bitmap? = null,
    val renderedPreviewBitmap: Bitmap? = null,
    val adjustments: EditorAdjustments = EditorAdjustments(),
    val undoStack: List<EditorAdjustments> = emptyList(),
    val redoStack: List<EditorAdjustments> = emptyList(),
    val allFilters: List<FilterDefinition> = FilterLibrary.builtInFilters,
    val selectedFilterCategory: FilterCategory = FilterCategory.ALL,
    val loadedCubeLut: CubeLut3D? = null,
    val loadedCubeLutName: String? = null,
    val isRendering: Boolean = false,
    val showBeforeOriginal: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val lastExportedUri: Uri? = null
)

class EditorViewModel(
    application: Application,
    private val mediaRepo: MediaRepository
) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private var renderJob: Job? = null
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val adjAdapter = moshi.adapter(EditorAdjustments::class.java)

    init {
        viewModelScope.launch {
            mediaRepo.customFilters.collect { customRows ->
                val customFilters = customRows.mapNotNull { row ->
                    runCatching {
                        val parts = row.filterJson.split("|")
                        FilterDefinition(
                            id = row.id,
                            name = row.name,
                            category = FilterCategory.CUSTOM,
                            exposure = parts.getOrNull(0)?.toFloatOrNull() ?: 0f,
                            contrast = parts.getOrNull(1)?.toFloatOrNull() ?: 1f,
                            saturation = parts.getOrNull(2)?.toFloatOrNull() ?: 1f,
                            temperature = parts.getOrNull(3)?.toFloatOrNull() ?: 0f,
                            isFavorite = row.isFavorite,
                            isCustom = true
                        )
                    }.getOrNull()
                }
                _uiState.update { state ->
                    val merged = FilterLibrary.builtInFilters + customFilters
                    state.copy(allFilters = merged)
                }
            }
        }
    }

    fun loadImage(uri: Uri, originalUri: Uri? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRendering = true, errorMessage = null, sourceUri = uri, originalUri = originalUri ?: uri) }
            val profile = MemoryOptimizer.inspectDeviceProfile(appContext)
            val bmp = MemoryOptimizer.decodeSampledBitmap(appContext, uri, profile.recommendedPreviewMaxDim)
            if (bmp == null) {
                _uiState.update { it.copy(isRendering = false, errorMessage = "No se pudo abrir la imagen seleccionada.") }
                return@launch
            }
            // Restore saved non-destructive adjustment history if present
            val savedHistory = mediaRepo.getLatestEditHistory(uri.toString())
            val restoredAdj = savedHistory?.let {
                runCatching { adjAdapter.fromJson(it.adjustmentsJson) }.getOrNull()
            } ?: EditorAdjustments()

            _uiState.update {
                it.copy(
                    previewSourceBitmap = bmp,
                    renderedPreviewBitmap = bmp,
                    adjustments = restoredAdj,
                    undoStack = emptyList(),
                    redoStack = emptyList()
                )
            }
            scheduleRender()
        }
    }

    fun updateAdjustments(pushUndo: Boolean = true, transform: (EditorAdjustments) -> EditorAdjustments) {
        val current = _uiState.value.adjustments
        val next = transform(current)
        if (next == current) return
        _uiState.update { state ->
            state.copy(
                adjustments = next,
                undoStack = if (pushUndo) (state.undoStack + current).takeLast(25) else state.undoStack,
                redoStack = if (pushUndo) emptyList() else state.redoStack
            )
        }
        scheduleRender()
    }

    fun undo() {
        val state = _uiState.value
        val prev = state.undoStack.lastOrNull() ?: return
        _uiState.update {
            it.copy(
                adjustments = prev,
                undoStack = it.undoStack.dropLast(1),
                redoStack = it.redoStack + state.adjustments
            )
        }
        scheduleRender()
    }

    fun redo() {
        val state = _uiState.value
        val next = state.redoStack.lastOrNull() ?: return
        _uiState.update {
            it.copy(
                adjustments = next,
                undoStack = it.undoStack + state.adjustments,
                redoStack = it.redoStack.dropLast(1)
            )
        }
        scheduleRender()
    }

    fun resetToOriginal() {
        val origUri = _uiState.value.originalUri ?: _uiState.value.sourceUri
        updateAdjustments { EditorAdjustments() }
        if (origUri != null && origUri != _uiState.value.sourceUri) {
            loadImage(origUri, origUri)
        } else {
            _uiState.update { it.copy(statusMessage = "Original restaurado") }
        }
    }

    fun setBeforeComparison(showOriginal: Boolean) {
        _uiState.update { it.copy(showBeforeOriginal = showOriginal) }
    }

    fun selectFilterCategory(cat: FilterCategory) {
        _uiState.update { it.copy(selectedFilterCategory = cat) }
    }

    fun toggleFilterFavorite(filterId: String) {
        _uiState.update { state ->
            state.copy(
                allFilters = state.allFilters.map { f ->
                    if (f.id == filterId) f.copy(isFavorite = !f.isFavorite) else f
                }
            )
        }
    }

    fun saveCurrentAsCustomFilter(name: String) {
        if (name.isBlank()) return
        val adj = _uiState.value.adjustments
        val id = "custom_${System.currentTimeMillis()}"
        val compact = "${adj.exposure}|${adj.contrast}|${adj.saturation}|${adj.temperature}"
        viewModelScope.launch {
            mediaRepo.saveCustomFilter(id, name.trim(), compact, true)
            _uiState.update { it.copy(statusMessage = "Filtro personalizado '$name' guardado") }
        }
    }

    fun importCubeLut(uri: Uri) {
        viewModelScope.launch {
            val lut = FilterLibrary.parseCubeLut(appContext, uri)
            if (lut != null) {
                _uiState.update {
                    it.copy(
                        loadedCubeLut = lut,
                        loadedCubeLutName = uri.lastPathSegment ?: "LUT .cube",
                        statusMessage = "LUT 3D cargado (${lut.size}³)"
                    )
                }
                scheduleRender()
            } else {
                _uiState.update { it.copy(errorMessage = "El archivo .cube no tiene formato LUT 3D válido.") }
            }
        }
    }

    fun addLocalMask(isRadial: Boolean) {
        updateAdjustments {
            it.copy(
                localMasks = it.localMasks + LocalMaskAdjustment(
                    id = UUID.randomUUID().toString(),
                    isRadial = isRadial,
                    exposure = 0.35f,
                    saturation = 0.15f
                )
            )
        }
    }

    fun addSpotRetouch(xNorm: Float, yNorm: Float, isRedEye: Boolean) {
        updateAdjustments {
            it.copy(spotRetouches = it.spotRetouches + SpotRetouchAction(xNorm, yNorm, 0.035f, isRedEye))
        }
    }

    fun addTextOverlay(text: String) {
        if (text.isBlank()) return
        updateAdjustments {
            it.copy(textOverlays = it.textOverlays + TextOverlayItem(UUID.randomUUID().toString(), text.trim()))
        }
    }

    fun buildCollageFromUris(uris: List<Uri>) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRendering = true) }
            val collage = createCollageSafe(uris)
            if (collage != null) {
                _uiState.update {
                    it.copy(
                        previewSourceBitmap = collage,
                        renderedPreviewBitmap = collage,
                        adjustments = EditorAdjustments(),
                        isRendering = false,
                        statusMessage = "Collage creado (${uris.size} fotos)"
                    )
                }
            } else {
                _uiState.update { it.copy(isRendering = false, errorMessage = "No se pudo crear el collage.") }
            }
        }
    }

    private suspend fun createCollageSafe(uris: List<Uri>): Bitmap? =
        PhotoEditorEngine.createCollage(appContext, uris)

    fun blendWithOverlayUri(overlayUri: Uri) {
        val base = _uiState.value.previewSourceBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isRendering = true) }
            val blended = PhotoEditorEngine.blendImages(appContext, base, overlayUri, 0.5f)
            if (blended != null) {
                _uiState.update {
                    it.copy(
                        previewSourceBitmap = blended,
                        renderedPreviewBitmap = blended,
                        isRendering = false,
                        statusMessage = "Imágenes combinadas"
                    )
                }
            } else {
                _uiState.update { it.copy(isRendering = false, errorMessage = "Error al combinar imagen.") }
            }
        }
    }

    fun exportEditedPhoto(settings: LuminaAppSettings, formatOverride: OutputImageFormat? = null) {
        val sourceUri = _uiState.value.sourceUri ?: return
        val origUri = _uiState.value.originalUri ?: sourceUri
        val adj = _uiState.value.adjustments
        val filters = _uiState.value.allFilters
        val lut = _uiState.value.loadedCubeLut
        val fmt = formatOverride ?: settings.exportFormat

        viewModelScope.launch {
            _uiState.update { it.copy(isRendering = true, statusMessage = "Exportando en alta resolución...") }
            try {
                val profile = MemoryOptimizer.inspectDeviceProfile(appContext)
                val fullResSource = MemoryOptimizer.decodeSampledBitmap(appContext, origUri, profile.recommendedExportMaxDim)
                    ?: _uiState.value.previewSourceBitmap
                    ?: throw IllegalStateException("No hay imagen para exportar.")

                val rendered = PhotoEditorEngine.renderEditedBitmap(fullResSource, adj, filters, lut)
                if (fullResSource !== _uiState.value.previewSourceBitmap) fullResSource.recycle()

                val res = StorageManager.saveBitmapToGalleryAndLocal(
                    context = appContext,
                    bitmap = rendered,
                    format = fmt,
                    quality = settings.exportQuality,
                    folderName = settings.photoFolderName,
                    filePrefix = "EDIT"
                )
                val w = rendered.width
                val h = rendered.height
                rendered.recycle()

                res.onSuccess { (uri, bytes) ->
                    mediaRepo.saveEditHistory(
                        targetUri = uri.toString(),
                        originalUri = origUri.toString(),
                        adjustmentsJson = adjAdapter.toJson(adj),
                        summary = "Editado (${fmt.label})"
                    )
                    mediaRepo.recordCapturedMedia(
                        uri = uri,
                        originalUri = origUri,
                        displayName = uri.lastPathSegment ?: "EDIT_${System.currentTimeMillis()}",
                        mimeType = fmt.mimeType,
                        isEdited = true,
                        albumName = settings.photoFolderName,
                        captureMode = "EDITOR",
                        sizeBytes = bytes,
                        width = w,
                        height = h
                    )
                    _uiState.update {
                        it.copy(
                            isRendering = false,
                            lastExportedUri = uri,
                            statusMessage = "Guardado sin modificar el original (${fmt.label})"
                        )
                    }
                }.onFailure { e ->
                    _uiState.update { it.copy(isRendering = false, errorMessage = e.localizedMessage ?: "Error al exportar") }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isRendering = false, errorMessage = e.localizedMessage ?: "Error de exportación") }
            }
        }
    }

    private fun scheduleRender() {
        val source = _uiState.value.previewSourceBitmap ?: return
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            delay(45L)
            _uiState.update { it.copy(isRendering = true) }
            val rendered = PhotoEditorEngine.renderEditedBitmap(
                source = source,
                adjustments = _uiState.value.adjustments,
                availableFilters = _uiState.value.allFilters,
                loadedCubeLut = _uiState.value.loadedCubeLut
            )
            _uiState.update { it.copy(renderedPreviewBitmap = rendered, isRendering = false) }
        }
    }

    fun clearNotices() = _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
}
