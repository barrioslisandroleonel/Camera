package com.example

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai_deblur.LocalAiImageEngines
import com.example.core.ExifMetadataHelper
import com.example.core.MemoryOptimizer
import com.example.core.OutputImageFormat
import com.example.core.StorageManager
import com.example.data.local.db.LuminaDatabase
import com.example.data.local.db.PhotoRecordEntity
import com.example.data.repository.MediaRepository
import com.example.domain.model.EditorAdjustments
import com.example.domain.model.FilterCategory
import com.example.domain.model.LocalMaskAdjustment
import com.example.domain.model.NightProfile
import com.example.domain.model.ProManualSettings
import com.example.domain.model.SpotRetouchAction
import com.example.domain.model.WhiteBalancePreset
import com.example.editor.EditorViewModel
import com.example.editor.PhotoEditorEngine
import com.example.filters.FilterLibrary
import com.example.image_processing.ComputationalProcessor
import com.example.ui.common.ImageCoordinateUtils
import com.google.common.truth.Truth.assertThat
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LuminaEngineRobolectricTest {

    @Test
    fun memoryOptimizer_calculatesSampleSizeAndProfile() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sample = MemoryOptimizer.calculateInSampleSize(4000, 3000, 1080, 1080)
        assertThat(sample).isAtLeast(2)

        val profile = MemoryOptimizer.inspectDeviceProfile(context)
        assertThat(profile.recommendedPreviewMaxDim).isAtLeast(1080)
        assertThat(profile.cpuAbi).isNotEmpty()
    }

    @Test
    fun hardwareCapabilityInspector_infersVideoQualitiesAndGuardsHighSpeedSafely() {
        assertThat(
            com.example.camera.HardwareCapabilityInspector.supportsHighSpeed120Fps(null)
        ).isFalse()
        val inferred = com.example.camera.HardwareCapabilityInspector.inferVideoQualitiesFromSizes(
            listOf(android.util.Size(1920, 1080), android.util.Size(1280, 720))
        )
        assertThat(inferred).containsExactly(
            com.example.domain.model.VideoQualityOption.FHD,
            com.example.domain.model.VideoQualityOption.HD,
            com.example.domain.model.VideoQualityOption.SD
        )
    }

    @Test
    fun imageCoordinateUtils_mapsLetterboxedImageCoordinatesAccurately() {
        // 100x200 portrait image inside a 400x200 container -> drawn in x=[150..250], y=[0..200]
        val outOfBoundsTap = ImageCoordinateUtils.containerOffsetToNormalizedImage(
            offset = Offset(50f, 100f),
            containerWidth = 400f,
            containerHeight = 200f,
            imageWidth = 100,
            imageHeight = 200
        )
        assertThat(outOfBoundsTap).isNull()

        val centerTap = ImageCoordinateUtils.containerOffsetToNormalizedImage(
            offset = Offset(200f, 100f),
            containerWidth = 400f,
            containerHeight = 200f,
            imageWidth = 100,
            imageHeight = 200
        )
        assertThat(centerTap).isNotNull()
        assertThat(centerTap!!.first).isWithin(0.001f).of(0.5f)
        assertThat(centerTap.second).isWithin(0.001f).of(0.5f)

        val roundTrip = ImageCoordinateUtils.normalizedImageToContainerOffset(
            nx = 0.5f,
            ny = 0.5f,
            containerWidth = 400f,
            containerHeight = 200f,
            imageWidth = 100,
            imageHeight = 200
        )
        assertThat(roundTrip.x).isWithin(0.1f).of(200f)
        assertThat(roundTrip.y).isWithin(0.1f).of(100f)
    }

    @Test
    fun filterLibrary_coversAllRequiredCategories() {
        val categories = FilterLibrary.builtInFilters.map { it.category }.toSet()
        assertThat(categories).containsAtLeast(
            FilterCategory.NATURAL,
            FilterCategory.CINEMATIC,
            FilterCategory.ANALOG,
            FilterCategory.PORTRAIT,
            FilterCategory.BW,
            FilterCategory.LANDSCAPE,
            FilterCategory.NIGHT,
            FilterCategory.CREATIVE
        )
        val mat = FilterLibrary.buildComposeColorMatrix(FilterLibrary.builtInFilters.first(), 0.8f)
        assertThat(mat.size).isEqualTo(20)
    }

    @Test
    fun photoEditor_isNonDestructiveAndAppliesMonochromeFilterAndRetouch() = runBlocking {
        val source = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(220, 40, 20))
        }
        val adj = EditorAdjustments(
            activeFilterId = "bw_classic",
            activeFilterIntensity = 1.0f,
            rgbCurveMidY = 0.58f,
            spotRetouches = listOf(SpotRetouchAction(0.5f, 0.5f, 0.1f, isRedEye = true)),
            localMasks = listOf(LocalMaskAdjustment("m1", isRadial = true, exposure = 0.2f, saturation = 0.1f))
        )
        val edited = PhotoEditorEngine.renderEditedBitmap(source, adj, FilterLibrary.builtInFilters)

        val origPixel = source.getPixel(32, 32)
        assertThat(Color.red(origPixel)).isGreaterThan(Color.blue(origPixel) + 100)

        val edPixel = edited.getPixel(32, 32)
        assertThat(kotlin.math.abs(Color.red(edPixel) - Color.blue(edPixel))).isAtMost(3)
        source.recycle()
        edited.recycle()
    }

    @Test
    fun editorViewModel_sliderCheckpointSupportsUndoAndRedo() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, LuminaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = MediaRepository(app, db)
        val vm = EditorViewModel(app, repo)

        // Simulate slider drag (multiple pushUndo=false updates, then commit)
        vm.updateAdjustments(pushUndo = false) { it.copy(exposure = 0.4f) }
        vm.updateAdjustments(pushUndo = false) { it.copy(exposure = 0.9f) }
        vm.commitSliderUndoCheckpoint()

        assertThat(vm.uiState.value.adjustments.exposure).isWithin(0.001f).of(0.9f)
        assertThat(vm.uiState.value.undoStack).hasSize(1)

        vm.undo()
        assertThat(vm.uiState.value.adjustments.exposure).isWithin(0.001f).of(0f)

        vm.redo()
        assertThat(vm.uiState.value.adjustments.exposure).isWithin(0.001f).of(0.9f)

        db.close()
    }

    @Test
    fun computationalAndLocalAiEngines_processRealBitmaps() = runBlocking {
        val frame1 = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(40, 50, 60)) }
        val frame2 = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(60, 70, 80)) }

        val stacked = ComputationalProcessor.stackNightFrames(listOf(frame1, frame2), NightProfile.AUTO_NIGHT)
        assertThat(stacked.width).isEqualTo(48)

        val upscaled = LocalAiImageEngines.applyLocalSuperResolution(frame1, scaleFactor = 2, detailEnhance = 0.3f)
        assertThat(upscaled.width).isEqualTo(96)
        assertThat(upscaled.height).isEqualTo(96)

        val autoEnhanced = LocalAiImageEngines.applyLocalAutoEnhance(frame1, presetMultiplier = 1.0f, intensity = 1.0f)
        assertThat(autoEnhanced.width).isEqualTo(48)

        val inpainted = LocalAiImageEngines.applyLocalPatchInpaint(frame1, listOf(0.5f to 0.5f))
        assertThat(inpainted.width).isEqualTo(48)

        frame1.recycle()
        frame2.recycle()
        stacked.recycle()
        upscaled.recycle()
        autoEnhanced.recycle()
        inpainted.recycle()
    }

    @Test
    fun roomDatabase_persistsAndQueriesPhotoRecords() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, LuminaDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val dao = db.photoRecordDao()
        val id = dao.insert(
            PhotoRecordEntity(
                uriString = "file:///tmp/test.jpg",
                displayName = "LUM_001.jpg",
                mimeType = "image/jpeg",
                captureMode = "PRO",
                width = 4000,
                height = 3000,
                sizeBytes = 2_400_000L
            )
        )
        val records = dao.observeAll().first()
        assertThat(records).hasSize(1)
        assertThat(records.first().id).isEqualTo(id)
        assertThat(records.first().captureMode).isEqualTo("PRO")
        db.close()
    }

    @Test
    fun exifMetadataHelper_writesAndReadsCustomCaptureTelemetry() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = java.io.File(context.cacheDir, "exif_test_${System.currentTimeMillis()}.jpg")
        val bmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.DKGRAY) }
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        bmp.recycle()

        ExifMetadataHelper.writeCustomExif(
            filePath = file.absolutePath,
            iso = 640,
            exposureTimeNs = 1_000_000_000L / 125L,
            aperture = 1.8f,
            focalLengthMm = 26f,
            whiteBalanceManual = true,
            flashFired = true
        )

        val parsed = ExifMetadataHelper.readExif(context, android.net.Uri.fromFile(file))
        assertThat(parsed.iso).isEqualTo("ISO 640")
        assertThat(parsed.aperture).contains("1.8")
        assertThat(parsed.focalLength).contains("26")
        assertThat(parsed.whiteBalance).isEqualTo("Manual")
        assertThat(parsed.flashUsed).isEqualTo("Disparado")
        file.delete()
        Unit
    }

    @Test
    fun storageManager_mapsFormatsHonestlyWithoutFakingRawAsPng() {
        assertThat(StorageManager.resolveEffectiveFormat(OutputImageFormat.DNG)).isEqualTo(OutputImageFormat.DNG)
        assertThat(StorageManager.resolveEffectiveFormat(OutputImageFormat.RAW_PLUS_JPEG)).isEqualTo(OutputImageFormat.JPEG)
        assertThat(StorageManager.resolveEffectiveFormat(OutputImageFormat.WEBP)).isEqualTo(OutputImageFormat.WEBP)
    }

    @Test
    fun mediaRepository_seedsStarterProfilesWithValidProManualJson() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, LuminaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = MediaRepository(app, db)
        repo.ensureDefaultProfiles()
        val profiles = repo.profiles.first()
        assertThat(profiles).hasSize(3)

        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val adapter = moshi.adapter(ProManualSettings::class.java)
        val nightProfile = profiles.first { it.name.contains("Nocturno") }
        val restoredPro = adapter.fromJson(nightProfile.proSettingsJson)
        assertThat(restoredPro).isNotNull()
        assertThat(restoredPro!!.autoIso).isFalse()
        assertThat(restoredPro.whiteBalancePreset).isEqualTo(WhiteBalancePreset.CUSTOM)
        db.close()
    }

    @Test
    fun photoEditor_localMaskClarityModifiesPixelsAndApplyExternalPresetUpdatesState() = runBlocking {
        val source = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        for (y in 0 until 64) {
            for (x in 0 until 64) {
                val v = if ((x + y) % 2 == 0) 180 else 100
                source.setPixel(x, y, Color.rgb(v, v, v))
            }
        }
        val adj = EditorAdjustments(
            localMasks = listOf(
                LocalMaskAdjustment(
                    id = "clarity_mask",
                    isRadial = true,
                    centerX = 0.5f,
                    centerY = 0.5f,
                    radius = 0.45f,
                    exposure = 0f,
                    saturation = 0f,
                    clarity = 0.85f
                )
            )
        )
        val out = PhotoEditorEngine.renderEditedBitmap(source, adj, FilterLibrary.builtInFilters)
        assertThat(out.getPixel(32, 32)).isNotEqualTo(source.getPixel(32, 32))
        source.recycle()
        out.recycle()

        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, LuminaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val vm = EditorViewModel(app, MediaRepository(app, db))
        vm.applyExternalPreset(
            EditorAdjustments(exposure = 0.35f, contrast = 1.2f, sharpness = 0.4f),
            "Gemini preset aplicado"
        )
        assertThat(vm.uiState.value.adjustments.exposure).isWithin(0.001f).of(0.35f)
        assertThat(vm.uiState.value.statusMessage).isEqualTo("Gemini preset aplicado")
        db.close()
    }

    @Test
    fun resolutionAndAspectScaling_enforcesRealLowVsHighPixelDimensions() {
        val curated = com.example.camera.HardwareCapabilityInspector.curatePhotoResolutions(
            listOf(android.util.Size(4000, 3000))
        )
        assertThat(curated.map { maxOf(it.width, it.height) }).containsAtLeast(4000, 2560, 1920, 1280, 640)

        val largePhoto = Bitmap.createBitmap(2400, 1800, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.CYAN)
        }
        val lowRes = com.example.camera.CameraViewModel.enforceResolutionAndAspect(
            bitmap = largePhoto,
            selectedResolution = android.util.Size(640, 480),
            aspectRatio = com.example.domain.model.AspectRatioOption.RATIO_4_3
        )
        assertThat(lowRes.width).isEqualTo(640)
        assertThat(lowRes.height).isEqualTo(480)

        val squareCrop = com.example.camera.CameraViewModel.enforceResolutionAndAspect(
            bitmap = largePhoto,
            selectedResolution = android.util.Size(1280, 960),
            aspectRatio = com.example.domain.model.AspectRatioOption.RATIO_1_1
        )
        assertThat(squareCrop.width).isEqualTo(squareCrop.height)
        assertThat(squareCrop.width).isAtMost(1280)

        val wideCrop = com.example.camera.CameraViewModel.enforceResolutionAndAspect(
            bitmap = largePhoto,
            selectedResolution = android.util.Size(1920, 1440),
            aspectRatio = com.example.domain.model.AspectRatioOption.RATIO_16_9
        )
        assertThat(wideCrop.width.toFloat() / wideCrop.height.toFloat()).isWithin(0.05f).of(16f / 9f)

        largePhoto.recycle()
        lowRes.recycle()
        squareCrop.recycle()
        wideCrop.recycle()
    }

    @Test
    fun videoQualityOptions_exposeDistinctResolutionAndBitrateTiers() {
        val tiers = com.example.domain.model.VideoQualityOption.entries
        assertThat(tiers.map { it.suggestedBitrateMbps }).isInStrictOrder()
        assertThat(com.example.domain.model.VideoQualityOption.SD.width).isEqualTo(720)
        assertThat(com.example.domain.model.VideoQualityOption.UHD.width).isEqualTo(3840)
    }

    @Test
    fun settingsAndPreferences_persistAndResetToIosDefaultsCleanly() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = com.example.data.local.preferences.LuminaPreferencesRepository(context)

        assertThat(StorageManager.resolveEffectiveFormat(OutputImageFormat.HEIF)).isEqualTo(OutputImageFormat.WEBP)

        repo.updateSettings {
            it.copy(
                volumeButtonAction = com.example.domain.model.VolumeButtonAction.ZOOM,
                burstMaxShots = 24,
                telemetryWatermark = true,
                videoMaxClipSeconds = 60,
                hapticFeedbackEnabled = false,
                accentPreset = com.example.ui.theme.AccentPreset.IOS_BLUE
            )
        }
        val modified = repo.settingsFlow.first()
        assertThat(modified.volumeButtonAction).isEqualTo(com.example.domain.model.VolumeButtonAction.ZOOM)
        assertThat(modified.burstMaxShots).isEqualTo(24)
        assertThat(modified.telemetryWatermark).isTrue()
        assertThat(modified.videoMaxClipSeconds).isEqualTo(60)
        assertThat(modified.hapticFeedbackEnabled).isFalse()
        assertThat(modified.accentPreset).isEqualTo(com.example.ui.theme.AccentPreset.IOS_BLUE)

        repo.resetToDefaults()
        val restored = repo.settingsFlow.first()
        assertThat(restored.volumeButtonAction).isEqualTo(com.example.domain.model.VolumeButtonAction.SHUTTER)
        assertThat(restored.burstMaxShots).isEqualTo(8)
        assertThat(restored.telemetryWatermark).isFalse()
        assertThat(restored.videoMaxClipSeconds).isEqualTo(0)
        assertThat(restored.hapticFeedbackEnabled).isTrue()
        assertThat(restored.accentPreset).isEqualTo(com.example.ui.theme.AccentPreset.TITANIUM_GOLD)
    }

    @Test
    fun panoramaFullAspect_preservesWideStitchedProportions() = runBlocking {
        val strips = listOf(
            Bitmap.createBitmap(120, 100, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) },
            Bitmap.createBitmap(120, 100, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) },
            Bitmap.createBitmap(120, 100, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        )
        val stitched = ComputationalProcessor.stitchHorizontalPanorama(strips)
        strips.forEach { it.recycle() }
        assertThat(stitched.width).isGreaterThan(stitched.height * 2)

        val preserved = com.example.camera.CameraViewModel.enforceResolutionAndAspect(
            bitmap = stitched,
            selectedResolution = null,
            aspectRatio = com.example.domain.model.AspectRatioOption.FULL
        )
        assertThat(preserved.width).isEqualTo(stitched.width)
        assertThat(preserved.height).isEqualTo(stitched.height)
        if (!stitched.isRecycled) stitched.recycle()
    }

    @Test
    fun editorViewModel_resetToOriginalClearsAdjustmentsAndPreservesSource() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, LuminaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = MediaRepository(app, db)
        val vm = EditorViewModel(app, repo)
        val bmp = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GRAY) }
        val origUri = StorageManager.saveBitmapNonDestructiveOriginal(app, bmp, "TEST_ORIG")
        val editedUri = StorageManager.saveBitmapNonDestructiveOriginal(app, bmp, "TEST_EDIT")
        bmp.recycle()

        // Seed saved edit history for origUri so resetToOriginal must ignore it when restoring original
        repo.saveEditHistory(origUri.toString(), origUri.toString(), "{\"exposure\":0.75}", "Old Edit")

        vm.loadImage(editedUri, origUri)
        val deadline = System.currentTimeMillis() + 3000L
        while (vm.uiState.value.previewSourceBitmap == null && System.currentTimeMillis() < deadline) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            kotlinx.coroutines.delay(25)
        }
        assertThat(vm.uiState.value.previewSourceBitmap).isNotNull()

        vm.updateAdjustments { it.copy(exposure = 0.7f, contrast = 1.3f) }
        vm.resetToOriginal()

        val resetDeadline = System.currentTimeMillis() + 3000L
        while (vm.uiState.value.statusMessage != "Original restaurado" && System.currentTimeMillis() < resetDeadline) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            kotlinx.coroutines.delay(25)
        }
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        assertThat(vm.uiState.value.adjustments).isEqualTo(EditorAdjustments())
        assertThat(vm.uiState.value.statusMessage).isEqualTo("Original restaurado")
        assertThat(vm.uiState.value.previewSourceBitmap).isNotNull()
        db.close()
    }

    @Test
    fun editorViewModel_copyAndPasteRecipePreservesGeometryAndTransfersGrade() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, LuminaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = MediaRepository(app, db)
        val vm = EditorViewModel(app, repo)

        vm.updateAdjustments {
            it.copy(
                exposure = 0.55f,
                contrast = 1.25f,
                saturation = 1.15f,
                activeFilterId = "cin_teal_orange",
                rotation90Steps = 1
            )
        }
        vm.copyCurrentAdjustments()
        assertThat(vm.uiState.value.hasCopiedRecipe).isTrue()

        // Change to different geometry (2x 90-degree rotation) and paste grade
        vm.updateAdjustments { EditorAdjustments(rotation90Steps = 2, flipHorizontal = true) }
        vm.pasteCopiedAdjustments()

        val pasted = vm.uiState.value.adjustments
        assertThat(pasted.exposure).isWithin(0.001f).of(0.55f)
        assertThat(pasted.contrast).isWithin(0.001f).of(1.25f)
        assertThat(pasted.activeFilterId).isEqualTo("cin_teal_orange")
        assertThat(pasted.rotation90Steps).isEqualTo(2)
        assertThat(pasted.flipHorizontal).isTrue()
        db.close()
    }

    @Test
    fun themePresets_includeExpandedIosPalettesAndCenteredCropWorks() = runBlocking {
        assertThat(com.example.ui.theme.AccentPreset.entries.map { it.name }).containsAtLeast(
            "TITANIUM_GOLD",
            "IOS_BLUE",
            "ALPINE_TEAL",
            "CUPERTINO_CORAL",
            "LEICA_CRIMSON",
            "SILVER_MONO"
        )

        val src = Bitmap.createBitmap(120, 90, Bitmap.Config.ARGB_8888)
        for (y in 0 until 90) {
            for (x in 0 until 120) {
                val color = if (y < 10) Color.RED else Color.BLUE
                src.setPixel(x, y, color)
            }
        }
        // Cropping 16:9 from 120x90 -> cw=120, ch=68 -> centered crop starts at y=11 (all BLUE, excludes top RED border)
        val cropped = PhotoEditorEngine.renderEditedBitmap(
            source = src,
            adjustments = EditorAdjustments(cropAspectRatio = 16f / 9f),
            availableFilters = FilterLibrary.builtInFilters
        )
        assertThat(cropped.width).isEqualTo(120)
        assertThat(cropped.height).isIn(67..68)
        assertThat(cropped.getPixel(60, 0)).isEqualTo(Color.BLUE)
        src.recycle()
        cropped.recycle()
    }

    @Test
    fun appCheckAndAiFailureClassifier_distinguishesHttp403AndNetworkErrors() {
        val appCheckErr = com.example.ai_studio.LuminaAiRepository.classifyAiFailure(
            IllegalStateException("HTTP 403 Firebase App Check token is invalid.")
        )
        assertThat(appCheckErr.isAppCheckError).isTrue()
        assertThat(appCheckErr.requiresInternet).isFalse()
        assertThat(appCheckErr.userMessage).contains("403")

        val offlineErr = com.example.ai_studio.LuminaAiRepository.classifyAiFailure(
            java.net.UnknownHostException("Unable to resolve host firebase.googleapis.com")
        )
        assertThat(offlineErr.isAppCheckError).isFalse()
        assertThat(offlineErr.requiresInternet).isTrue()

        val genericErr = com.example.ai_studio.LuminaAiRepository.classifyAiFailure(
            RuntimeException("Timeout")
        )
        assertThat(genericErr.isAppCheckError).isFalse()
        assertThat(genericErr.userMessage).isNotEmpty()
        assertThat(com.example.core.AppCheckDiagnostics.lastReport.status).isNotNull()
    }

    @Test
    fun proCameraAndHardwareInspector_curateSupportedFpsAndMeteringRectangles() {
        val fpsFixed30 = com.example.camera.HardwareCapabilityInspector.curateSupportedFps(
            arrayOf(android.util.Range(30, 30)),
            supports120Fps = false
        )
        assertThat(fpsFixed30).containsExactly(30)

        val fpsWide = com.example.camera.HardwareCapabilityInspector.curateSupportedFps(
            arrayOf(android.util.Range(24, 60)),
            supports120Fps = true
        )
        assertThat(fpsWide).containsExactly(24, 25, 30, 60, 120).inOrder()

        val fpsEmpty = com.example.camera.HardwareCapabilityInspector.curateSupportedFps(
            emptyArray(),
            supports120Fps = false
        )
        assertThat(fpsEmpty).containsExactly(30)

        val spotRect = com.example.camera_pro.ProCameraInteropHelper.computeMeteringRectangle(
            com.example.domain.model.MeteringMode.SPOT, 1000, 1000
        )
        val centerRect = com.example.camera_pro.ProCameraInteropHelper.computeMeteringRectangle(
            com.example.domain.model.MeteringMode.CENTER, 1000, 1000
        )
        val matrixRect = com.example.camera_pro.ProCameraInteropHelper.computeMeteringRectangle(
            com.example.domain.model.MeteringMode.MATRIX, 1000, 1000
        )
        assertThat(spotRect.width).isLessThan(centerRect.width)
        assertThat(centerRect.width).isLessThan(matrixRect.width)
        assertThat(spotRect.meteringWeight).isGreaterThan(centerRect.meteringWeight)
    }

    @Test
    fun computationalHdrAndFrameAlignment_mergesMultiExposureCleanly() = runBlocking {
        val dark = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(35, 35, 35)) }
        val mid = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(120, 125, 130)) }
        val bright = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(225, 225, 225)) }

        val merged = ComputationalProcessor.mergeMultiFrameHdr(listOf(dark, mid, bright))
        assertThat(merged.width).isEqualTo(64)
        assertThat(merged.height).isEqualTo(64)
        val centerR = Color.red(merged.getPixel(32, 32))
        // Well-exposed midtone wins Mertens weight -> stays balanced away from clipped extremes
        assertThat(centerR).isIn(90..175)

        val basePx = IntArray(64 * 64)
        mid.getPixels(basePx, 0, 64, 0, 0, 64, 64)
        val (dx, dy) = ComputationalProcessor.estimateFrameShiftXY(basePx, basePx, 64, 64)
        assertThat(dx).isEqualTo(0)
        assertThat(dy).isEqualTo(0)

        val texA = IntArray(64 * 64)
        val texB = IntArray(64 * 64)
        for (y in 20 until 36) {
            for (x in 20 until 36) {
                texA[y * 64 + x] = Color.WHITE
                texB[(y + 2) * 64 + (x + 4)] = Color.WHITE
            }
        }
        val (shiftX, shiftY) = ComputationalProcessor.estimateFrameShiftXY(texA, texB, 64, 64)
        assertThat(shiftX).isEqualTo(4)
        assertThat(shiftY).isEqualTo(2)

        dark.recycle()
        mid.recycle()
        bright.recycle()
        merged.recycle()
    }

    @Test
    fun localAiStudio2Engines_colorizeLightCorrectAndRecoverDetail() = runBlocking {
        val gray = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(128, 128, 128))
        }
        val colorized = LocalAiImageEngines.applyLocalColorization(gray, warmth = 0.6f, vibrance = 0.9f)
        val cPx = colorized.getPixel(24, 24)
        val chromaDiff = kotlin.math.abs(Color.red(cPx) - Color.blue(cPx))
        assertThat(chromaDiff).isGreaterThan(3)

        val dark = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(28, 28, 28))
        }
        val lit = LocalAiImageEngines.applyLocalLightCorrection(dark, fillLight = 0.9f, highlightRecover = 0.4f)
        assertThat(Color.red(lit.getPixel(24, 24))).isGreaterThan(28)

        val checker = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)
        for (y in 0 until 48) {
            for (x in 0 until 48) {
                val v = if ((x + y) % 2 == 0) 140 else 100
                checker.setPixel(x, y, Color.rgb(v, v, v))
            }
        }
        val recovered = LocalAiImageEngines.applyLocalDetailRecovery(checker, detailStrength = 0.8f, haloGuard = 0.5f)
        assertThat(Color.red(recovered.getPixel(24, 24))).isGreaterThan(140)

        gray.recycle()
        colorized.recycle()
        dark.recycle()
        lit.recycle()
        checker.recycle()
        recovered.recycle()
    }

    @Test
    fun photoEditorPro2_appliesLensDistortionAndColorBalance() = runBlocking {
        val src = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(120, 120, 120))
        }
        val edited = PhotoEditorEngine.renderEditedBitmap(
            source = src,
            adjustments = EditorAdjustments(
                lensDistortion = 0.25f,
                colorBalanceCyanRed = 0.35f,
                colorBalanceYellowBlue = -0.25f
            ),
            availableFilters = FilterLibrary.builtInFilters
        )
        val center = edited.getPixel(32, 32)
        assertThat(Color.red(center)).isGreaterThan(Color.blue(center))
        // Non-destructive guarantee: original source pixels untouched
        assertThat(Color.red(src.getPixel(32, 32))).isEqualTo(Color.blue(src.getPixel(32, 32)))
        src.recycle()
        edited.recycle()
    }

    @Test
    fun phase11_performanceProfileAndRawGuardBehaveSafely() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val lowDevice = com.example.core.DeviceResourceProfile(
            totalRamMb = 2048L,
            availableRamMb = 512L,
            isLowRamDevice = true,
            recommendedPreviewMaxDim = 1080,
            recommendedExportMaxDim = 3072,
            thermalSeverityLabel = "Óptima",
            isThermalThrottled = false,
            cpuAbi = "armeabi-v7a",
            resolvedPerformanceTier = com.example.domain.model.PerformanceProfile.LOW
        )
        val throttledHighDevice = lowDevice.copy(
            totalRamMb = 8192L,
            isLowRamDevice = false,
            thermalSeverityLabel = "Alta (Protección)",
            isThermalThrottled = true,
            resolvedPerformanceTier = com.example.domain.model.PerformanceProfile.LOW
        )

        assertThat(
            MemoryOptimizer.resolveEffectivePerformanceProfile(
                com.example.domain.model.PerformanceProfile.AUTO,
                lowDevice
            )
        ).isEqualTo(com.example.domain.model.PerformanceProfile.LOW)

        assertThat(
            MemoryOptimizer.resolveEffectivePerformanceProfile(
                com.example.domain.model.PerformanceProfile.HIGH,
                throttledHighDevice
            )
        ).isEqualTo(com.example.domain.model.PerformanceProfile.BALANCED)

        assertThat(
            com.example.capture.RawDngCaptureHelper.isRawSensorSupported(context, "invalid_sensor_99")
        ).isFalse()

        val success = com.example.domain.model.AiOperationState.Success(
            message = "OK",
            processingTimeMs = 42L,
            outputWidth = 512,
            outputHeight = 512
        )
        assertThat(success.processingTimeMs).isEqualTo(42L)
        assertThat(success.outputWidth).isEqualTo(512)
        assertThat(success.outputHeight).isEqualTo(512)
    }

    @Test
    fun phase11_benchmarkAllLocalAiAndHdrEnginesOnRealBitmaps() = runBlocking {
        val w = 256
        val h = 256
        val base = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val r = ((x * 255) / w).coerceIn(10, 240)
                val g = (((x + y) * 127) / w).coerceIn(15, 225)
                val b = ((y * 255) / h).coerceIn(20, 235)
                base.setPixel(x, y, Color.rgb(r, g, b))
            }
        }
        val frameDark = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(45, 50, 55)) }
        val frameBright = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(210, 205, 195)) }

        suspend fun bench(name: String, block: suspend () -> Bitmap) {
            val t0 = System.nanoTime()
            val out = block()
            val ms = (System.nanoTime() - t0) / 1_000_000.0
            println("BENCHMARK_PHASE11|$name|${out.width}x${out.height}|${String.format(java.util.Locale.US, "%.2f", ms)}ms")
            assertThat(out.width).isAtLeast(w)
            assertThat(out.height).isAtLeast(h)
            assertThat(Color.alpha(out.getPixel(out.width / 2, out.height / 2))).isEqualTo(255)
            out.recycle()
        }

        bench("LocalAutoEnhance") { LocalAiImageEngines.applyLocalAutoEnhance(base, 1.0f, 1.0f) }
        bench("LocalDeblurPro") { LocalAiImageEngines.applyLocalDeblurPro(base, 0.7f, 0.5f, 0.4f, 0.6f) }
        bench("LocalSuperRes_2x") { LocalAiImageEngines.applyLocalSuperResolution(base, scaleFactor = 2, detailEnhance = 0.45f) }
        bench("LocalSuperRes_4x") { LocalAiImageEngines.applyLocalSuperResolution(base, scaleFactor = 4, detailEnhance = 0.45f) }
        bench("LocalDenoise") { LocalAiImageEngines.applyLocalDenoise(base, strength = 0.65f, preserveGrain = 0.25f) }
        bench("LocalPhotoRestore") { LocalAiImageEngines.applyLocalPhotoRestore(base, colorizeIfBw = true) }
        bench("LocalColorization") { LocalAiImageEngines.applyLocalColorization(base, warmth = 0.35f, vibrance = 0.55f) }
        bench("LocalLightCorrection") { LocalAiImageEngines.applyLocalLightCorrection(base, fillLight = 0.45f, highlightRecover = 0.35f) }
        bench("LocalDetailRecovery") { LocalAiImageEngines.applyLocalDetailRecovery(base, detailStrength = 0.6f) }
        bench("LocalPatchInpaint") { LocalAiImageEngines.applyLocalPatchInpaint(base, listOf(0.5f to 0.5f)) }

        val tHdr0 = System.nanoTime()
        val hdrOut = ComputationalProcessor.mergeMultiFrameHdr(listOf(frameDark, base, frameBright))
        val hdrMs = (System.nanoTime() - tHdr0) / 1_000_000.0
        println("BENCHMARK_PHASE11|ComputationalHdr3Frames|${hdrOut.width}x${hdrOut.height}|${String.format(java.util.Locale.US, "%.2f", hdrMs)}ms")
        assertThat(hdrOut.width).isEqualTo(w)
        hdrOut.recycle()

        val tNight0 = System.nanoTime()
        val nightOut = ComputationalProcessor.stackNightFrames(listOf(frameDark, base), NightProfile.AUTO_NIGHT)
        val nightMs = (System.nanoTime() - tNight0) / 1_000_000.0
        println("BENCHMARK_PHASE11|ComputationalNight2Frames|${nightOut.width}x${nightOut.height}|${String.format(java.util.Locale.US, "%.2f", nightMs)}ms")
        assertThat(nightOut.width).isEqualTo(w)
        nightOut.recycle()

        val tPortrait0 = System.nanoTime()
        val portraitOut = ComputationalProcessor.applyPortraitComputational(base, 0.35f, 0.45f, 0.25f)
        val portraitMs = (System.nanoTime() - tPortrait0) / 1_000_000.0
        println("BENCHMARK_PHASE11|ComputationalPortrait|${portraitOut.width}x${portraitOut.height}|${String.format(java.util.Locale.US, "%.2f", portraitMs)}ms")
        assertThat(portraitOut.width).isEqualTo(w)
        portraitOut.recycle()

        base.recycle()
        frameDark.recycle()
        frameBright.recycle()
    }

    @Test
    fun luminaAiRepository_classifiesAllHttpTimeoutAndOfflineFailuresAccurately() = runBlocking {
        val f403 = com.example.ai_studio.LuminaAiRepository.classifyAiFailure(
            IllegalStateException("HTTP 403 Firebase App Check token is invalid")
        )
        assertThat(f403.isAppCheckError).isTrue()
        assertThat(f403.httpCode).isEqualTo(403)
        assertThat(f403.isRetryable).isFalse()

        val f401 = com.example.ai_studio.LuminaAiRepository.classifyAiFailure(
            IllegalStateException("HTTP 401 Unauthorized project config")
        )
        assertThat(f401.isAppCheckError).isFalse()
        assertThat(f401.httpCode).isEqualTo(401)
        assertThat(f401.isRetryable).isFalse()

        val f400 = com.example.ai_studio.LuminaAiRepository.classifyAiFailure(
            IllegalArgumentException("HTTP 400 Invalid request payload")
        )
        assertThat(f400.httpCode).isEqualTo(400)
        assertThat(f400.isRetryable).isFalse()

        val f429 = com.example.ai_studio.LuminaAiRepository.classifyAiFailure(
            IllegalStateException("HTTP 429 Quota exceeded")
        )
        assertThat(f429.httpCode).isEqualTo(429)
        assertThat(f429.isRetryable).isTrue()

        val f503 = com.example.ai_studio.LuminaAiRepository.classifyAiFailure(
            IllegalStateException("HTTP 503 Service unavailable")
        )
        assertThat(f503.httpCode).isEqualTo(503)
        assertThat(f503.isRetryable).isTrue()

        val timeoutErr = runCatching {
            kotlinx.coroutines.withTimeout(1L) { kotlinx.coroutines.delay(50L) }
        }.exceptionOrNull()!!
        val fTimeout = com.example.ai_studio.LuminaAiRepository.classifyAiFailure(timeoutErr)
        assertThat(fTimeout.requiresInternet).isTrue()
        assertThat(fTimeout.isRetryable).isTrue()

        val fOffline = com.example.ai_studio.LuminaAiRepository.classifyAiFailure(
            java.net.UnknownHostException("generativelanguage.googleapis.com")
        )
        assertThat(fOffline.requiresInternet).isTrue()
        assertThat(fOffline.isRetryable).isTrue()
    }

    @Test
    fun appCheckDiagnostics_andViewModelStatesExposeSafeDefaults() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, LuminaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val mediaRepo = MediaRepository(app, db)
        val prefsRepo = com.example.data.local.preferences.LuminaPreferencesRepository(app)

        assertThat(com.example.core.AppCheckDiagnostics.DEBUG_REGISTRATION_GUIDE).contains("Manage debug tokens")
        assertThat(com.example.core.AppCheckDiagnostics.reportFlow.value).isNotNull()

        val verif = com.example.core.AppCheckVerificationResult(
            localTokenIssued = true,
            localMessage = "OK",
            providerStatus = com.example.core.AppCheckProviderStatus.DEBUG_LOCAL_SECRET,
            serverVerified = null,
            serverMessage = "Sin red"
        )
        assertThat(verif.localTokenIssued).isTrue()
        assertThat(verif.serverVerified).isNull()

        val aiVm = com.example.ai_studio.AiStudioViewModel(app, mediaRepo)
        assertThat(aiVm.isOperationBusy()).isFalse()
        aiVm.cancelActiveOperation()
        assertThat(aiVm.uiState.value.operationState).isEqualTo(com.example.domain.model.AiOperationState.Idle)
        assertThat(aiVm.uiState.value.showRemoteConsentDialog).isFalse()

        val errState = com.example.domain.model.AiOperationState.Error(
            message = "Error 403",
            appCheckFailed = true,
            localFallbackAvailable = true,
            isRetryable = false
        )
        assertThat(errState.isRetryable).isFalse()

        val camVm = com.example.camera.CameraViewModel(app, prefsRepo, mediaRepo)
        assertThat(camVm.uiState.value.previewState).isEqualTo(com.example.camera.CameraPreviewState.LOADING)
        camVm.selectMode(com.example.domain.model.CaptureMode.PRO)
        assertThat(camVm.uiState.value.showProDrawer).isTrue()
        camVm.toggleProDrawer()
        assertThat(camVm.uiState.value.showProDrawer).isFalse()
        camVm.retryBindCamera()
        camVm.onViewfinderDisposed()

        val settingsVm = com.example.gallery.GalleryAndSettingsViewModel(app, mediaRepo, prefsRepo)
        assertThat(settingsVm.diagnosticCheckState.value.isRunning).isFalse()
        assertThat(settingsVm.appCheckReport.value).isNotNull()

        db.close()
    }
}
