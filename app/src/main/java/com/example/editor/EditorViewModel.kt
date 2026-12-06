package com.example.editor

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ExifWriteMetadata
import com.example.core.MemoryOptimizer
import com.example.core.OutputImageFormat
import com.example.core.StorageManager
import com.example.data.local.preferences.LuminaAppSettings
import com.example.data.repository.MediaRepository
import com.example.domain.model.BlendLayerMode
import com.example.domain.model.EditorAdjustments
import com.example.domain.model.FilterCategory
import com.example.domain.model.FilterDefinition
import com.example.domain.model.LocalMaskAdjustment
import com.example.domain.model.SpotRetouchAction
import com.example.domain.model.TextOverlayItem
import com.example.filters.CubeLut3D
import com.example.filters.FilterLibrary
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

private const val TAG = "EditorViewModel"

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
    val hasCopiedRecipe: Boolean = false,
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

    private var loadJob: Job? = null
    private var renderJob: Job? = null
    private var pendingPreDragAdjustments: EditorAdjustments? = null
    private var copiedRecipeAdjustments: EditorAdjustments? = null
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

    fun loadImage(
        uri: Uri,
        originalUri: Uri? = null,
        initialAdjustmentsOverride: EditorAdjustments? = null,
        initialStatusMessage: String? = null
    ) {
        loadJob?.cancel()
        renderJob?.cancel()
        pendingPreDragAdjustments = null
        loadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRendering = true,
                    errorMessage = null,
                    statusMessage = null,
                    lastExportedUri = null,
                    showBeforeOriginal = false,
                    loadedCubeLut = null,
                    loadedCubeLutName = null,
                    sourceUri = uri,
                    originalUri = originalUri ?: uri
                )
            }
            try {
                val profile = MemoryOptimizer.inspectDeviceProfile(appContext)
                val bmp = MemoryOptimizer.decodeSampledBitmap(appContext, uri, profile.recommendedPreviewMaxDim)
                if (bmp == null) {
                    _uiState.update { it.copy(isRendering = false, errorMessage = "No se pudo abrir la imagen seleccionada.") }
                    return@launch
                }
                val savedHistory = mediaRepo.getLatestEditHistory(uri.toString())
                val restoredAdj = initialAdjustmentsOverride ?: savedHistory?.let {
                    runCatching { adjAdapter.fromJson(it.adjustmentsJson) }.getOrNull()
                } ?: EditorAdjustments()

                _uiState.update {
                    it.copy(
                        previewSourceBitmap = bmp,
                        renderedPreviewBitmap = bmp,
                        adjustments = restoredAdj,
                        undoStack = emptyList(),
                        redoStack = emptyList(),
                        statusMessage = initialStatusMessage
                    )
                }
                scheduleRender()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error loading image into Editor", e)
                _uiState.update {
                    it.copy(isRendering = false, errorMessage = e.localizedMessage ?: "No se pudo cargar la imagen.")
                }
            }
        }
    }

    fun updateAdjustments(pushUndo: Boolean = true, transform: (EditorAdjustments) -> EditorAdjustments) {
        val current = _uiState.value.adjustments
        val next = transform(current)
        if (next == current) return
        if (!pushUndo && pendingPreDragAdjustments == null) {
            pendingPreDragAdjustments = current
        }
        _uiState.update { state ->
            state.copy(
                adjustments = next,
                undoStack = if (pushUndo) {
                    pendingPreDragAdjustments = null
                    (state.undoStack + current).takeLast(25)
                } else state.undoStack,
                redoStack = if (pushUndo) emptyList() else state.redoStack
            )
        }
        scheduleRender()
    }

    fun commitSliderUndoCheckpoint() {
        val baseline = pendingPreDragAdjustments ?: return
        pendingPreDragAdjustments = null
        val cur = _uiState.value.adjustments
        if (baseline == cur) return
        _uiState.update { state ->
            state.copy(
                undoStack = (state.undoStack + baseline).takeLast(25),
                redoStack = emptyList()
            )
        }
    }

    fun undo() {
        pendingPreDragAdjustments = null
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
        pendingPreDragAdjustments = null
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
        pendingPreDragAdjustments = null
        val curState = _uiState.value
        val origUri = curState.originalUri ?: curState.sourceUri
        _uiState.update { it.copy(loadedCubeLut = null, loadedCubeLutName = null, showBeforeOriginal = false) }
        if (origUri != null && origUri != curState.sourceUri) {
            loadImage(
                uri = origUri,
                originalUri = origUri,
                initialAdjustmentsOverride = EditorAdjustments(),
                initialStatusMessage = "Original restaurado"
            )
        } else {
            updateAdjustments { EditorAdjustments() }
            _uiState.update { it.copy(statusMessage = "Original restaurado") }
        }
    }

    fun applyAutoTone() {
        val src = _uiState.value.previewSourceBitmap ?: return
        viewModelScope.launch {
            val stats = withContext(Dispatchers.Default) {
                val w = src.width
                val h = src.height
                val stepX = (w / 48).coerceAtLeast(1)
                val stepY = (h / 48).coerceAtLeast(1)
                var lumaSum = 0f
                var lumaSqSum = 0f
                var satSum = 0f
                var cnt = 0
                for (y in 0 until h step stepY) {
                    for (x in 0 until w step stepX) {
                        val p = src.getPixel(x, y)
                        val r = ((p shr 16) and 0xFF) / 255f
                        val g = ((p shr 8) and 0xFF) / 255f
                        val b = (p and 0xFF) / 255f
                        val lum = 0.299f * r + 0.587f * g + 0.114f * b
                        val mx = max(r, max(g, b))
                        val mn = min(r, min(g, b))
                        lumaSum += lum
                        lumaSqSum += lum * lum
                        satSum += if (mx > 0f) (mx - mn) / mx else 0f
                        cnt++
                    }
                }
                val avgLuma = if (cnt > 0) lumaSum / cnt else 0.5f
                val variance = if (cnt > 0) (lumaSqSum / cnt - avgLuma * avgLuma).coerceAtLeast(0f) else 0.04f
                val avgSat = if (cnt > 0) satSum / cnt else 0.35f
                Triple(avgLuma, variance, avgSat)
            }
            val (avgLuma, variance, avgSat) = stats
            updateAdjustments { cur ->
                cur.copy(
                    exposure = ((0.48f - avgLuma) * 0.85f).coerceIn(-0.6f, 0.7f),
                    contrast = (if (variance < 0.038f) 1.14f else 1.06f),
                    shadows = if (avgLuma < 0.42f) 0.22f else 0.10f,
                    highlights = -0.14f,
                    vibrance = if (avgSat < 0.34f) 0.24f else 0.10f,
                    clarity = 0.16f
                )
            }
            _uiState.update { it.copy(statusMessage = "Auto Tono Pro calculado según luminancia y contraste") }
        }
    }

    fun applyExternalPreset(presetAdj: EditorAdjustments, summary: String) {
        updateAdjustments { cur ->
            cur.copy(
                exposure = presetAdj.exposure,
                contrast = presetAdj.contrast,
                saturation = presetAdj.saturation,
                shadows = presetAdj.shadows,
                highlights = presetAdj.highlights,
                sharpness = presetAdj.sharpness,
                noiseReduction = presetAdj.noiseReduction,
                activeFilterId = presetAdj.activeFilterId,
                activeFilterIntensity = presetAdj.activeFilterIntensity
            )
        }
        _uiState.update { it.copy(statusMessage = summary) }
    }

    fun setBeforeComparison(showOriginal: Boolean) {
        _uiState.update { it.copy(showBeforeOriginal = showOriginal) }
    }

    fun copyCurrentAdjustments() {
        copiedRecipeAdjustments = _uiState.value.adjustments
        _uiState.update { it.copy(hasCopiedRecipe = true, statusMessage = "Receta de color copiada al portapapeles") }
    }

    fun pasteCopiedAdjustments() {
        val recipe = copiedRecipeAdjustments ?: return
        updateAdjustments { cur ->
            recipe.copy(
                rotation90Steps = cur.rotation90Steps,
                straightenDegrees = cur.straightenDegrees,
                flipHorizontal = cur.flipHorizontal,
                flipVertical = cur.flipVertical,
                perspectiveVertical = cur.perspectiveVertical,
                cropAspectRatio = cur.cropAspectRatio,
                cropLeft = cur.cropLeft,
                cropTop = cur.cropTop,
                cropRight = cur.cropRight,
                cropBottom = cur.cropBottom,
                spotRetouches = cur.spotRetouches,
                textOverlays = cur.textOverlays
            )
        }
        _uiState.update { it.copy(statusMessage = "Ajustes de color pegados") }
    }

    fun selectFilterCategory(cat: FilterCategory) {
        _uiState.update { it.copy(selectedFilterCategory = cat) }
    }

    fun toggleFilterFavorite(filterId: String) {
        val existing = _uiState.value.allFilters.find { it.id == filterId }
        _uiState.update { state ->
            state.copy(
                allFilters = state.allFilters.map { f ->
                    if (f.id == filterId) f.copy(isFavorite = !f.isFavorite) else f
                }
            )
        }
        if (existing?.isCustom == true) {
            viewModelScope.launch { mediaRepo.setCustomFilterFavorite(filterId, !existing.isFavorite) }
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

    fun clearCubeLut() {
        _uiState.update { it.copy(loadedCubeLut = null, loadedCubeLutName = null, statusMessage = "LUT 3D quitado") }
        scheduleRender()
    }

    fun updateHslBand(bandIndex: Int, hueShift: Float, saturation: Float, luminance: Float) {
        updateAdjustments(pushUndo = false) { cur ->
            cur.copy(
                hslBands = cur.hslBands.mapIndexed { i, b ->
                    if (i == bandIndex) b.copy(hueShift = hueShift, saturation = saturation, luminance = luminance) else b
                }
            )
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

    fun updateLocalMask(
        id: String,
        exposure: Float,
        saturation: Float,
        clarity: Float? = null,
        radius: Float? = null,
        centerX: Float? = null,
        centerY: Float? = null
    ) {
        updateAdjustments(pushUndo = false) { cur ->
            cur.copy(
                localMasks = cur.localMasks.map { m ->
                    if (m.id == id) {
                        m.copy(
                            exposure = exposure,
                            saturation = saturation,
                            clarity = clarity ?: m.clarity,
                            radius = radius ?: m.radius,
                            centerX = centerX ?: m.centerX,
                            centerY = centerY ?: m.centerY
                        )
                    } else m
                }
            )
        }
    }

    fun moveLocalMaskCenter(id: String, centerX: Float, centerY: Float) {
        updateAdjustments { cur ->
            cur.copy(
                localMasks = cur.localMasks.map { m ->
                    if (m.id == id) {
                        m.copy(centerX = centerX.coerceIn(0.05f, 0.95f), centerY = centerY.coerceIn(0.05f, 0.95f))
                    } else m
                }
            )
        }
    }

    fun removeLocalMask(id: String) {
        updateAdjustments { cur ->
            cur.copy(localMasks = cur.localMasks.filterNot { it.id == id })
        }
    }

    fun clearLocalMasks() {
        updateAdjustments { it.copy(localMasks = emptyList()) }
    }

    fun addSpotRetouch(xNorm: Float, yNorm: Float, isRedEye: Boolean) {
        updateAdjustments {
            it.copy(
                spotRetouches = it.spotRetouches + SpotRetouchAction(
                    xNorm.coerceIn(0f, 1f),
                    yNorm.coerceIn(0f, 1f),
                    0.035f,
                    isRedEye
                )
            )
        }
    }

    fun removeLastSpotRetouch() {
        updateAdjustments {
            if (it.spotRetouches.isEmpty()) it
            else it.copy(spotRetouches = it.spotRetouches.dropLast(1))
        }
    }

    fun addTextOverlay(text: String) {
        if (text.isBlank()) return
        updateAdjustments {
            it.copy(textOverlays = it.textOverlays + TextOverlayItem(UUID.randomUUID().toString(), text.trim()))
        }
    }

    fun removeLastTextOverlay() {
        updateAdjustments {
            if (it.textOverlays.isEmpty()) it
            else it.copy(textOverlays = it.textOverlays.dropLast(1))
        }
    }

    fun buildCollageFromUris(uris: List<Uri>) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRendering = true, errorMessage = null) }
            val collage = createCollageSafe(uris)
            if (collage != null) {
                val masterUri = runCatching {
                    StorageManager.saveBitmapNonDestructiveOriginal(appContext, collage, prefix = "COLLAGE")
                }.getOrNull()
                pendingPreDragAdjustments = null
                _uiState.update {
                    it.copy(
                        sourceUri = masterUri,
                        originalUri = masterUri,
                        previewSourceBitmap = collage,
                        renderedPreviewBitmap = collage,
                        adjustments = EditorAdjustments(),
                        loadedCubeLut = null,
                        loadedCubeLutName = null,
                        lastExportedUri = null,
                        showBeforeOriginal = false,
                        undoStack = emptyList(),
                        redoStack = emptyList(),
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

    fun blendWithOverlayUri(
        overlayUri: Uri,
        alpha: Float = 0.5f,
        mode: BlendLayerMode = BlendLayerMode.LIGHTEN
    ) {
        val base = _uiState.value.previewSourceBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isRendering = true, errorMessage = null) }
            val blended = PhotoEditorEngine.blendImages(appContext, base, overlayUri, alpha, mode)
            if (blended != null) {
                val masterUri = runCatching {
                    StorageManager.saveBitmapNonDestructiveOriginal(appContext, blended, prefix = "BLEND")
                }.getOrNull()
                _uiState.update {
                    it.copy(
                        sourceUri = masterUri,
                        originalUri = masterUri,
                        previewSourceBitmap = blended,
                        renderedPreviewBitmap = blended,
                        lastExportedUri = null,
                        isRendering = false,
                        statusMessage = "Capa combinada (${mode.label} · ${(alpha * 100).toInt()}%)"
                    )
                }
                scheduleRender()
            } else {
                _uiState.update { it.copy(isRendering = false, errorMessage = "Error al combinar imagen.") }
            }
        }
    }

    fun exportEditedPhoto(settings: LuminaAppSettings, formatOverride: OutputImageFormat? = null) {
        val previewFallback = _uiState.value.previewSourceBitmap ?: return
        val sourceUri = _uiState.value.sourceUri
        val origUri = _uiState.value.originalUri ?: sourceUri
        val adj = _uiState.value.adjustments
        val filters = _uiState.value.allFilters
        val lut = _uiState.value.loadedCubeLut
        val fmt = formatOverride ?: settings.exportFormat

        viewModelScope.launch {
            _uiState.update { it.copy(isRendering = true, statusMessage = "Exportando en alta resolución...", errorMessage = null) }
            try {
                val profile = MemoryOptimizer.inspectDeviceProfile(appContext)
                val fullResSource = origUri?.let { MemoryOptimizer.decodeSampledBitmap(appContext, it, profile.recommendedExportMaxDim) }
                    ?: previewFallback

                val rendered = PhotoEditorEngine.renderEditedBitmap(fullResSource, adj, filters, lut)
                if (fullResSource !== previewFallback && !fullResSource.isRecycled) fullResSource.recycle()

                val res = StorageManager.saveBitmapWithMetadata(
                    context = appContext,
                    bitmap = rendered,
                    format = fmt,
                    quality = settings.exportQuality,
                    folderName = settings.photoFolderName,
                    filePrefix = "EDIT",
                    exifMetadata = ExifWriteMetadata(
                        whiteBalanceManual = adj.temperature != 0f || adj.tint != 0f
                    )
                )
                val w = rendered.width
                val h = rendered.height
                if (rendered !== previewFallback && !rendered.isRecycled) rendered.recycle()

                res.onSuccess { saved ->
                    mediaRepo.saveEditHistory(
                        targetUri = saved.uri.toString(),
                        originalUri = (origUri ?: saved.uri).toString(),
                        adjustmentsJson = adjAdapter.toJson(adj),
                        summary = "Editado (${saved.effectiveFormat.label})"
                    )
                    mediaRepo.recordCapturedMedia(
                        uri = saved.uri,
                        originalUri = origUri ?: saved.losslessMasterUri ?: saved.uri,
                        displayName = saved.uri.lastPathSegment ?: "EDIT_${System.currentTimeMillis()}",
                        mimeType = saved.effectiveFormat.mimeType,
                        isEdited = true,
                        albumName = settings.photoFolderName,
                        captureMode = "EDITOR",
                        sizeBytes = saved.sizeBytes,
                        width = w,
                        height = h
                    )
                    _uiState.update {
                        it.copy(
                            isRendering = false,
                            lastExportedUri = saved.uri,
                            statusMessage = "Guardado sin modificar el original (${saved.effectiveFormat.label})"
                        )
                    }
                }.onFailure { e ->
                    _uiState.update { it.copy(isRendering = false, errorMessage = e.localizedMessage ?: "Error al exportar") }
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isRendering = false) }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error exporting edited photo", e)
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
            try {
                val rendered = PhotoEditorEngine.renderEditedBitmap(
                    source = source,
                    adjustments = _uiState.value.adjustments,
                    availableFilters = _uiState.value.allFilters,
                    loadedCubeLut = _uiState.value.loadedCubeLut
                )
                _uiState.update { it.copy(renderedPreviewBitmap = rendered, isRendering = false) }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isRendering = false) }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Preview render failed", e)
                _uiState.update { it.copy(isRendering = false, errorMessage = e.localizedMessage ?: "Error al renderizar vista previa") }
            }
        }
    }

    fun clearNotices() = _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
}
