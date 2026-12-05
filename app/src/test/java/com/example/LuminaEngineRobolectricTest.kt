package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai_deblur.LocalAiImageEngines
import com.example.core.MemoryOptimizer
import com.example.data.local.db.LuminaDatabase
import com.example.data.local.db.PhotoRecordEntity
import com.example.domain.model.EditorAdjustments
import com.example.domain.model.FilterCategory
import com.example.domain.model.NightProfile
import com.example.editor.PhotoEditorEngine
import com.example.filters.FilterLibrary
import com.example.image_processing.ComputationalProcessor
import com.google.common.truth.Truth.assertThat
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
    fun hardwareCapabilityInspector_guardsMissingEncoderProfilesSafely() {
        assertThat(
            com.example.camera.HardwareCapabilityInspector.hasSupportedStandardEncoderProfiles("non_existent_cam")
        ).isFalse()
        assertThat(
            com.example.camera.HardwareCapabilityInspector.hasSupportedHighSpeedEncoderProfiles("non_existent_cam", null)
        ).isFalse()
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
    fun photoEditor_isNonDestructiveAndAppliesMonochromeFilter() = runBlocking {
        val source = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(220, 40, 20))
        }
        val adj = EditorAdjustments(activeFilterId = "bw_classic", activeFilterIntensity = 1.0f)
        val edited = PhotoEditorEngine.renderEditedBitmap(source, adj, FilterLibrary.builtInFilters)

        // Original remains red
        val origPixel = source.getPixel(32, 32)
        assertThat(Color.red(origPixel)).isGreaterThan(Color.blue(origPixel) + 100)

        // Edited pixel is monochrome (R == G == B within rounding)
        val edPixel = edited.getPixel(32, 32)
        assertThat(kotlin.math.abs(Color.red(edPixel) - Color.blue(edPixel))).isAtMost(3)
        source.recycle()
        edited.recycle()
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

        val inpainted = LocalAiImageEngines.applyLocalPatchInpaint(frame1, listOf(0.5f to 0.5f))
        assertThat(inpainted.width).isEqualTo(48)

        frame1.recycle()
        frame2.recycle()
        stacked.recycle()
        upscaled.recycle()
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
}
