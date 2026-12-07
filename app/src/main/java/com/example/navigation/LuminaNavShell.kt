package com.example.navigation

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai_studio.AiStudioViewModel
import com.example.camera.CameraViewModel
import com.example.domain.model.AppSection
import com.example.domain.model.EditorAdjustments
import com.example.editor.EditorViewModel
import com.example.gallery.GalleryAndSettingsViewModel
import com.example.ui.ai_studio.AiStudioScreen
import com.example.ui.camera.CameraScreen
import com.example.ui.editor.EditorScreen
import com.example.ui.gallery.GalleryScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.LocalLuminaGlass

@Composable
fun LuminaNavShell(
    widthSizeClass: WindowWidthSizeClass,
    cameraViewModel: CameraViewModel,
    editorViewModel: EditorViewModel,
    aiStudioViewModel: AiStudioViewModel,
    gallerySettingsViewModel: GalleryAndSettingsViewModel,
    onRegisterVolumeHandler: (((Boolean) -> Boolean)?) -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current
    var currentSection by rememberSaveable { mutableStateOf(AppSection.CAMERA) }
    val appSettings by gallerySettingsViewModel.settings.collectAsStateWithLifecycle()
    val cameraState by cameraViewModel.uiState.collectAsStateWithLifecycle()

    DisposableEffect(currentSection, appSettings) {
        if (currentSection == AppSection.CAMERA) {
            onRegisterVolumeHandler { isUp -> cameraViewModel.handleVolumeKey(isUp, appSettings) }
        } else {
            cameraViewModel.stopActiveCaptureOrRecording()
            onRegisterVolumeHandler(null)
        }
        onDispose { onRegisterVolumeHandler(null) }
    }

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

    val openInEditorWithPreset: (Uri, Uri?, EditorAdjustments, String) -> Unit = { uri, orig, adj, summary ->
        editorViewModel.loadImage(uri, orig, adj, summary)
        currentSection = AppSection.EDITOR
    }

    val openInAiStudio: (Uri) -> Unit = { uri ->
        aiStudioViewModel.loadSourceImage(uri)
        currentSection = AppSection.AI_STUDIO
    }

    val glass = LocalLuminaGlass.current

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (!useNavRail) {
                Column(
                    modifier = Modifier.background(
                        if (glass.enabled) {
                            Brush.verticalGradient(listOf(glass.surfaceTop.copy(alpha = 0.92f), glass.surfaceBottom.copy(alpha = 0.97f)))
                        } else {
                            Brush.verticalGradient(listOf(glass.surfaceSolid, glass.surfaceSolid))
                        }
                    )
                ) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = glass.hairlineBorder.copy(alpha = 0.65f)
                    )
                    NavigationBar(
                        containerColor = Color.Transparent,
                        tonalElevation = 0.dp,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        navItems.forEach { (section, filledIcon, outlinedIcon) ->
                            val selected = currentSection == section
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (appSettings.hapticFeedbackEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    currentSection = section
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) filledIcon else outlinedIcon,
                                        contentDescription = section.label
                                    )
                                },
                                label = {
                                    Text(
                                        section.label,
                                        fontSize = 10.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_${section.name.lowercase()}")
                            )
                        }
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
                            onClick = {
                                if (appSettings.hapticFeedbackEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                currentSection = section
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) filledIcon else outlinedIcon,
                                    contentDescription = section.label
                                )
                            },
                            label = {
                                Text(
                                    section.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            ),
                            modifier = Modifier.testTag("nav_${section.name.lowercase()}")
                        )
                    }
                }
                VerticalDivider(
                    thickness = 0.75.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                Crossfade(
                    targetState = currentSection,
                    animationSpec = tween(durationMillis = glass.animDurationMs(220)),
                    label = "sectionTransition"
                ) { section ->
                    when (section) {
                        AppSection.CAMERA -> CameraScreen(
                            cameraViewModel = cameraViewModel,
                            appSettings = appSettings,
                            onOpenGallery = { currentSection = AppSection.GALLERY },
                            onOpenSettings = { currentSection = AppSection.SETTINGS },
                            onOpenEditor = { uri ->
                                if (uri != null) {
                                    openInEditor(uri, uri)
                                } else {
                                    currentSection = AppSection.EDITOR
                                }
                            },
                            onToggleSimpleMode = {
                                gallerySettingsViewModel.updateSettings { it.copy(minimalistUi = !it.minimalistUi) }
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
                            appSettings = appSettings,
                            onOpenInEditor = openInEditor,
                            onApplyDiagnosticToEditor = openInEditorWithPreset
                        )
                        AppSection.SETTINGS -> SettingsScreen(
                            viewModel = gallerySettingsViewModel,
                            currentModeName = cameraState.mode.name,
                            currentAspectName = cameraState.aspectRatio.name,
                            currentFilterId = cameraState.activeFilter?.id,
                            currentProSettings = cameraState.proSettings,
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
