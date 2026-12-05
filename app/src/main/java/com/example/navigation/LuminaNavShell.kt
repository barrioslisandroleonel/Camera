package com.example.navigation

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai_studio.AiStudioViewModel
import com.example.camera.CameraViewModel
import com.example.domain.model.AppSection
import com.example.editor.EditorViewModel
import com.example.gallery.GalleryAndSettingsViewModel
import com.example.ui.ai_studio.AiStudioScreen
import com.example.ui.camera.CameraScreen
import com.example.ui.editor.EditorScreen
import com.example.ui.gallery.GalleryScreen
import com.example.ui.settings.SettingsScreen

@Composable
fun LuminaNavShell(
    widthSizeClass: WindowWidthSizeClass,
    cameraViewModel: CameraViewModel,
    editorViewModel: EditorViewModel,
    aiStudioViewModel: AiStudioViewModel,
    gallerySettingsViewModel: GalleryAndSettingsViewModel
) {
    var currentSection by rememberSaveable { mutableStateOf(AppSection.CAMERA) }
    val appSettings by gallerySettingsViewModel.settings.collectAsStateWithLifecycle()
    val cameraState by cameraViewModel.uiState.collectAsStateWithLifecycle()

    if (currentSection != AppSection.CAMERA) {
        BackHandler { currentSection = AppSection.CAMERA }
    }

    val useNavRail = widthSizeClass != WindowWidthSizeClass.Compact

    val navItems = listOf(
        Triple(AppSection.CAMERA, Icons.Filled.CameraAlt, Icons.Outlined.CameraAlt),
        Triple(AppSection.GALLERY, Icons.Filled.PhotoLibrary, Icons.Outlined.PhotoLibrary),
        Triple(AppSection.EDITOR, Icons.Filled.Edit, Icons.Outlined.Edit),
        Triple(AppSection.AI_STUDIO, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
        Triple(AppSection.SETTINGS, Icons.Filled.Settings, Icons.Outlined.Settings)
    )

    val openInEditor: (Uri, Uri?) -> Unit = { uri, orig ->
        editorViewModel.loadImage(uri, orig)
        currentSection = AppSection.EDITOR
    }

    val openInAiStudio: (Uri) -> Unit = { uri ->
        aiStudioViewModel.loadSourceImage(uri)
        currentSection = AppSection.AI_STUDIO
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (!useNavRail) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    windowInsets = WindowInsets.navigationBars
                ) {
                    navItems.forEach { (section, filledIcon, outlinedIcon) ->
                        val selected = currentSection == section
                        NavigationBarItem(
                            selected = selected,
                            onClick = { currentSection = section },
                            icon = {
                                Icon(
                                    imageVector = if (selected) filledIcon else outlinedIcon,
                                    contentDescription = section.label
                                )
                            },
                            label = { Text(section.label, fontSize = 10.sp, maxLines = 1) },
                            modifier = Modifier.testTag("nav_${section.name.lowercase()}")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (useNavRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    navItems.forEach { (section, filledIcon, outlinedIcon) ->
                        val selected = currentSection == section
                        NavigationRailItem(
                            selected = selected,
                            onClick = { currentSection = section },
                            icon = {
                                Icon(
                                    imageVector = if (selected) filledIcon else outlinedIcon,
                                    contentDescription = section.label
                                )
                            },
                            label = { Text(section.label, fontSize = 11.sp) },
                            modifier = Modifier.testTag("nav_${section.name.lowercase()}")
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                Crossfade(targetState = currentSection, label = "sectionTransition") { section ->
                    when (section) {
                        AppSection.CAMERA -> CameraScreen(
                            cameraViewModel = cameraViewModel,
                            appSettings = appSettings,
                            onOpenGallery = { currentSection = AppSection.GALLERY },
                            onOpenEditor = { uri ->
                                if (uri != null) {
                                    openInEditor(uri, uri)
                                } else {
                                    currentSection = AppSection.EDITOR
                                }
                            }
                        )
                        AppSection.GALLERY -> GalleryScreen(
                            viewModel = gallerySettingsViewModel,
                            onOpenInEditor = openInEditor,
                            onOpenInAiStudio = openInAiStudio
                        )
                        AppSection.EDITOR -> EditorScreen(
                            viewModel = editorViewModel,
                            appSettings = appSettings,
                            onOpenAiStudioWithUri = openInAiStudio
                        )
                        AppSection.AI_STUDIO -> AiStudioScreen(
                            viewModel = aiStudioViewModel,
                            appSettings = appSettings
                        )
                        AppSection.SETTINGS -> SettingsScreen(
                            viewModel = gallerySettingsViewModel,
                            currentModeName = cameraState.mode.name,
                            currentAspectName = cameraState.aspectRatio.name,
                            currentFilterId = cameraState.activeFilter?.id,
                            onApplyProfile = { profile ->
                                cameraViewModel.applyUserProfile(profile)
                                currentSection = AppSection.CAMERA
                            }
                        )
                    }
                }
            }
        }
    }
}
