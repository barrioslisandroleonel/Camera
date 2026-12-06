package com.example

import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai_studio.AiStudioViewModel
import com.example.camera.CameraViewModel
import com.example.core.MemoryOptimizer
import com.example.core.configureAppCheck
import com.example.data.local.db.LuminaDatabase
import com.example.data.local.preferences.LuminaPreferencesRepository
import com.example.data.repository.MediaRepository
import com.example.editor.EditorViewModel
import com.example.gallery.GalleryAndSettingsViewModel
import com.example.navigation.LuminaNavShell
import com.example.ui.theme.LuminaCameraTheme

class MainActivity : ComponentActivity() {

    private var volumeKeyConsumer: ((isVolumeUp: Boolean) -> Boolean)? = null

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        configureAppCheck(this, intent)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (volumeKeyConsumer?.invoke(keyCode == KeyEvent.KEYCODE_VOLUME_UP) == true) {
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        val app = application
        val db = LuminaDatabase.getInstance(applicationContext)
        val mediaRepo = MediaRepository(applicationContext, db)
        val prefsRepo = LuminaPreferencesRepository(applicationContext)
        val factory = LuminaViewModelFactory(app, mediaRepo, prefsRepo)

        setContent {
            val widthSizeClass = calculateWindowSizeClass(this).widthSizeClass
            val cameraVm: CameraViewModel = viewModel(factory = factory)
            val editorVm: EditorViewModel = viewModel(factory = factory)
            val aiStudioVm: AiStudioViewModel = viewModel(factory = factory)
            val gallerySettingsVm: GalleryAndSettingsViewModel = viewModel(factory = factory)
            val settings by gallerySettingsVm.settings.collectAsStateWithLifecycle()
            val deviceProfile = remember { MemoryOptimizer.inspectDeviceProfile(applicationContext) }
            val effectivePerf = remember(settings.performanceProfile, deviceProfile) {
                MemoryOptimizer.resolveEffectivePerformanceProfile(settings.performanceProfile, deviceProfile)
            }

            LuminaCameraTheme(
                themeMode = settings.themeMode,
                accentPreset = settings.accentPreset,
                performanceProfile = effectivePerf,
                liquidGlassEnabled = settings.liquidGlassEnabled,
                reduceMotion = deviceProfile.isReduceMotionSystem
            ) {
                LuminaNavShell(
                    widthSizeClass = widthSizeClass,
                    cameraViewModel = cameraVm,
                    editorViewModel = editorVm,
                    aiStudioViewModel = aiStudioVm,
                    gallerySettingsViewModel = gallerySettingsVm,
                    onRegisterVolumeHandler = { handler -> volumeKeyConsumer = handler }
                )
            }
        }
    }
}

class LuminaViewModelFactory(
    private val application: Application,
    private val mediaRepo: MediaRepository,
    private val prefsRepo: LuminaPreferencesRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(CameraViewModel::class.java) ->
                CameraViewModel(application, prefsRepo, mediaRepo) as T
            modelClass.isAssignableFrom(EditorViewModel::class.java) ->
                EditorViewModel(application, mediaRepo) as T
            modelClass.isAssignableFrom(AiStudioViewModel::class.java) ->
                AiStudioViewModel(application, mediaRepo) as T
            modelClass.isAssignableFrom(GalleryAndSettingsViewModel::class.java) ->
                GalleryAndSettingsViewModel(application, mediaRepo, prefsRepo) as T
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
