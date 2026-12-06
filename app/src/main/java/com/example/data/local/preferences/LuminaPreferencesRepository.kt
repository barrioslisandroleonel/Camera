package com.example.data.local.preferences

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.OutputImageFormat
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.GridOverlayType
import com.example.domain.model.PerformanceProfile
import com.example.domain.model.VideoCodecOption
import com.example.domain.model.VideoQualityOption
import com.example.domain.model.VolumeButtonAction
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.luminaDataStore by preferencesDataStore(name = "lumina_settings")

data class LuminaAppSettings(
    // Photo settings
    val outputFormat: OutputImageFormat = OutputImageFormat.JPEG,
    val jpegQuality: Int = 95,
    val hdrAuto: Boolean = true,
    val rawDngEnabled: Boolean = false,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_4_3,
    val captureSharpnessBoost: Float = 0.2f,
    val captureDenoiseEnabled: Boolean = true,
    val watermarkEnabled: Boolean = false,
    val watermarkText: String = "LUMINA PRO",
    val telemetryWatermark: Boolean = false,
    val dateStampEnabled: Boolean = false,
    val shutterSoundEnabled: Boolean = true,
    val gridOverlay: GridOverlayType = GridOverlayType.RULE_OF_THIRDS,
    val horizonLevelEnabled: Boolean = true,
    val mirrorFrontCamera: Boolean = true,
    val selectedResolutionIndex: Int = 0,
    val volumeButtonAction: VolumeButtonAction = VolumeButtonAction.SHUTTER,
    val preserveLastCameraMode: Boolean = false,
    val lastSavedCameraMode: String = "SMART_AUTO",
    val burstMaxShots: Int = 8,
    // Video settings
    val videoQuality: VideoQualityOption = VideoQualityOption.FHD,
    val videoFps: Int = 30,
    val videoBitrateMbps: Int = 24,
    val videoCodec: VideoCodecOption = VideoCodecOption.H264,
    val videoStabilization: Boolean = true,
    val videoAudioEnabled: Boolean = true,
    val videoMaxClipSeconds: Int = 0,
    val videoGridWhileRecording: Boolean = true,
    // Visual / Theme settings
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val accentPreset: AccentPreset = AccentPreset.TITANIUM_GOLD,
    val performanceProfile: PerformanceProfile = PerformanceProfile.AUTO,
    val liquidGlassEnabled: Boolean = true,
    val animationIntensity: Float = 1.0f,
    val minimalistUi: Boolean = false,
    val advancedProPanels: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    val histogramDefaultVisible: Boolean = true,
    val viewfinderCornerGuides: Boolean = true,
    // AI settings
    val aiAutoEnhanceOnCapture: Boolean = false,
    val aiPreferLocalWhenPossible: Boolean = true,
    val aiHighQualityOutput: Boolean = true,
    val aiAllowMobileData: Boolean = true,
    val aiWifiOnly: Boolean = false,
    val aiConfirmBeforeCloudUpload: Boolean = true,
    val aiPreserveOriginals: Boolean = true,
    // Storage
    val photoFolderName: String = "LuminaPro",
    val videoFolderName: String = "LuminaProVideo",
    val exportFormat: OutputImageFormat = OutputImageFormat.JPEG,
    val exportQuality: Int = 95
)

class LuminaPreferencesRepository(private val context: Context) {

    private object Keys {
        val OUTPUT_FORMAT = stringPreferencesKey("output_format")
        val JPEG_QUALITY = intPreferencesKey("jpeg_quality")
        val HDR_AUTO = booleanPreferencesKey("hdr_auto")
        val RAW_DNG = booleanPreferencesKey("raw_dng")
        val ASPECT_RATIO = stringPreferencesKey("aspect_ratio")
        val SHARPNESS_BOOST = floatPreferencesKey("sharpness_boost")
        val DENOISE = booleanPreferencesKey("denoise")
        val WATERMARK_ENABLED = booleanPreferencesKey("watermark_enabled")
        val WATERMARK_TEXT = stringPreferencesKey("watermark_text")
        val TELEMETRY_WATERMARK = booleanPreferencesKey("telemetry_watermark")
        val DATE_STAMP = booleanPreferencesKey("date_stamp")
        val SHUTTER_SOUND = booleanPreferencesKey("shutter_sound")
        val GRID_OVERLAY = stringPreferencesKey("grid_overlay")
        val HORIZON_LEVEL = booleanPreferencesKey("horizon_level")
        val MIRROR_FRONT = booleanPreferencesKey("mirror_front")
        val RES_INDEX = intPreferencesKey("res_index")
        val VOLUME_ACTION = stringPreferencesKey("volume_action")
        val PRESERVE_LAST_MODE = booleanPreferencesKey("preserve_last_mode")
        val LAST_MODE = stringPreferencesKey("last_mode")
        val BURST_MAX_SHOTS = intPreferencesKey("burst_max_shots")
        val VIDEO_QUALITY = stringPreferencesKey("video_quality")
        val VIDEO_FPS = intPreferencesKey("video_fps")
        val VIDEO_BITRATE = intPreferencesKey("video_bitrate")
        val VIDEO_CODEC = stringPreferencesKey("video_codec")
        val VIDEO_STAB = booleanPreferencesKey("video_stab")
        val VIDEO_AUDIO = booleanPreferencesKey("video_audio")
        val VIDEO_MAX_SECONDS = intPreferencesKey("video_max_seconds")
        val VIDEO_GRID_REC = booleanPreferencesKey("video_grid_rec")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val PERFORMANCE_PROFILE = stringPreferencesKey("performance_profile")
        val LIQUID_GLASS = booleanPreferencesKey("liquid_glass_enabled")
        val ANIM_INTENSITY = floatPreferencesKey("anim_intensity")
        val MINIMALIST_UI = booleanPreferencesKey("minimalist_ui")
        val ADVANCED_PRO = booleanPreferencesKey("advanced_pro")
        val HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")
        val HISTOGRAM_DEFAULT = booleanPreferencesKey("histogram_default")
        val VIEWFINDER_CORNERS = booleanPreferencesKey("viewfinder_corners")
        val AI_AUTO_CAPTURE = booleanPreferencesKey("ai_auto_capture")
        val AI_PREFER_LOCAL = booleanPreferencesKey("ai_prefer_local")
        val AI_HIGH_QUALITY = booleanPreferencesKey("ai_high_quality")
        val AI_MOBILE_DATA = booleanPreferencesKey("ai_mobile_data")
        val AI_WIFI_ONLY = booleanPreferencesKey("ai_wifi_only")
        val AI_CONFIRM_CLOUD = booleanPreferencesKey("ai_confirm_cloud")
        val AI_PRESERVE_ORIG = booleanPreferencesKey("ai_preserve_orig")
        val PHOTO_FOLDER = stringPreferencesKey("photo_folder")
        val VIDEO_FOLDER = stringPreferencesKey("video_folder")
        val EXPORT_FORMAT = stringPreferencesKey("export_format")
        val EXPORT_QUALITY = intPreferencesKey("export_quality")
    }

    private fun readFromPreferences(prefs: Preferences): LuminaAppSettings = LuminaAppSettings(
        outputFormat = prefs[Keys.OUTPUT_FORMAT]?.let { runCatching { OutputImageFormat.valueOf(it) }.getOrNull() } ?: OutputImageFormat.JPEG,
        jpegQuality = prefs[Keys.JPEG_QUALITY] ?: 95,
        hdrAuto = prefs[Keys.HDR_AUTO] ?: true,
        rawDngEnabled = prefs[Keys.RAW_DNG] ?: false,
        aspectRatio = prefs[Keys.ASPECT_RATIO]?.let { runCatching { AspectRatioOption.valueOf(it) }.getOrNull() } ?: AspectRatioOption.RATIO_4_3,
        captureSharpnessBoost = prefs[Keys.SHARPNESS_BOOST] ?: 0.2f,
        captureDenoiseEnabled = prefs[Keys.DENOISE] ?: true,
        watermarkEnabled = prefs[Keys.WATERMARK_ENABLED] ?: false,
        watermarkText = prefs[Keys.WATERMARK_TEXT] ?: "LUMINA PRO",
        telemetryWatermark = prefs[Keys.TELEMETRY_WATERMARK] ?: false,
        dateStampEnabled = prefs[Keys.DATE_STAMP] ?: false,
        shutterSoundEnabled = prefs[Keys.SHUTTER_SOUND] ?: true,
        gridOverlay = prefs[Keys.GRID_OVERLAY]?.let { runCatching { GridOverlayType.valueOf(it) }.getOrNull() } ?: GridOverlayType.RULE_OF_THIRDS,
        horizonLevelEnabled = prefs[Keys.HORIZON_LEVEL] ?: true,
        mirrorFrontCamera = prefs[Keys.MIRROR_FRONT] ?: true,
        selectedResolutionIndex = prefs[Keys.RES_INDEX] ?: 0,
        volumeButtonAction = prefs[Keys.VOLUME_ACTION]?.let { runCatching { VolumeButtonAction.valueOf(it) }.getOrNull() } ?: VolumeButtonAction.SHUTTER,
        preserveLastCameraMode = prefs[Keys.PRESERVE_LAST_MODE] ?: false,
        lastSavedCameraMode = prefs[Keys.LAST_MODE] ?: "SMART_AUTO",
        burstMaxShots = prefs[Keys.BURST_MAX_SHOTS] ?: 8,
        videoQuality = prefs[Keys.VIDEO_QUALITY]?.let { runCatching { VideoQualityOption.valueOf(it) }.getOrNull() } ?: VideoQualityOption.FHD,
        videoFps = prefs[Keys.VIDEO_FPS] ?: 30,
        videoBitrateMbps = prefs[Keys.VIDEO_BITRATE] ?: 24,
        videoCodec = prefs[Keys.VIDEO_CODEC]?.let { runCatching { VideoCodecOption.valueOf(it) }.getOrNull() } ?: VideoCodecOption.H264,
        videoStabilization = prefs[Keys.VIDEO_STAB] ?: true,
        videoAudioEnabled = prefs[Keys.VIDEO_AUDIO] ?: true,
        videoMaxClipSeconds = prefs[Keys.VIDEO_MAX_SECONDS] ?: 0,
        videoGridWhileRecording = prefs[Keys.VIDEO_GRID_REC] ?: true,
        themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() } ?: AppThemeMode.DARK,
        accentPreset = prefs[Keys.ACCENT_PRESET]?.let { runCatching { AccentPreset.valueOf(it) }.getOrNull() } ?: AccentPreset.TITANIUM_GOLD,
        performanceProfile = prefs[Keys.PERFORMANCE_PROFILE]?.let { runCatching { PerformanceProfile.valueOf(it) }.getOrNull() } ?: PerformanceProfile.AUTO,
        liquidGlassEnabled = prefs[Keys.LIQUID_GLASS] ?: true,
        animationIntensity = prefs[Keys.ANIM_INTENSITY] ?: 1.0f,
        minimalistUi = prefs[Keys.MINIMALIST_UI] ?: false,
        advancedProPanels = prefs[Keys.ADVANCED_PRO] ?: true,
        hapticFeedbackEnabled = prefs[Keys.HAPTIC_ENABLED] ?: true,
        histogramDefaultVisible = prefs[Keys.HISTOGRAM_DEFAULT] ?: true,
        viewfinderCornerGuides = prefs[Keys.VIEWFINDER_CORNERS] ?: true,
        aiAutoEnhanceOnCapture = prefs[Keys.AI_AUTO_CAPTURE] ?: false,
        aiPreferLocalWhenPossible = prefs[Keys.AI_PREFER_LOCAL] ?: true,
        aiHighQualityOutput = prefs[Keys.AI_HIGH_QUALITY] ?: true,
        aiAllowMobileData = prefs[Keys.AI_MOBILE_DATA] ?: true,
        aiWifiOnly = prefs[Keys.AI_WIFI_ONLY] ?: false,
        aiConfirmBeforeCloudUpload = prefs[Keys.AI_CONFIRM_CLOUD] ?: true,
        aiPreserveOriginals = prefs[Keys.AI_PRESERVE_ORIG] ?: true,
        photoFolderName = prefs[Keys.PHOTO_FOLDER] ?: "LuminaPro",
        videoFolderName = prefs[Keys.VIDEO_FOLDER] ?: "LuminaProVideo",
        exportFormat = prefs[Keys.EXPORT_FORMAT]?.let { runCatching { OutputImageFormat.valueOf(it) }.getOrNull() } ?: OutputImageFormat.JPEG,
        exportQuality = prefs[Keys.EXPORT_QUALITY] ?: 95
    )

    private fun writeToPreferences(prefs: MutablePreferences, updated: LuminaAppSettings) {
        prefs[Keys.OUTPUT_FORMAT] = updated.outputFormat.name
        prefs[Keys.JPEG_QUALITY] = updated.jpegQuality
        prefs[Keys.HDR_AUTO] = updated.hdrAuto
        prefs[Keys.RAW_DNG] = updated.rawDngEnabled
        prefs[Keys.ASPECT_RATIO] = updated.aspectRatio.name
        prefs[Keys.SHARPNESS_BOOST] = updated.captureSharpnessBoost
        prefs[Keys.DENOISE] = updated.captureDenoiseEnabled
        prefs[Keys.WATERMARK_ENABLED] = updated.watermarkEnabled
        prefs[Keys.WATERMARK_TEXT] = updated.watermarkText
        prefs[Keys.TELEMETRY_WATERMARK] = updated.telemetryWatermark
        prefs[Keys.DATE_STAMP] = updated.dateStampEnabled
        prefs[Keys.SHUTTER_SOUND] = updated.shutterSoundEnabled
        prefs[Keys.GRID_OVERLAY] = updated.gridOverlay.name
        prefs[Keys.HORIZON_LEVEL] = updated.horizonLevelEnabled
        prefs[Keys.MIRROR_FRONT] = updated.mirrorFrontCamera
        prefs[Keys.RES_INDEX] = updated.selectedResolutionIndex
        prefs[Keys.VOLUME_ACTION] = updated.volumeButtonAction.name
        prefs[Keys.PRESERVE_LAST_MODE] = updated.preserveLastCameraMode
        prefs[Keys.LAST_MODE] = updated.lastSavedCameraMode
        prefs[Keys.BURST_MAX_SHOTS] = updated.burstMaxShots
        prefs[Keys.VIDEO_QUALITY] = updated.videoQuality.name
        prefs[Keys.VIDEO_FPS] = updated.videoFps
        prefs[Keys.VIDEO_BITRATE] = updated.videoBitrateMbps
        prefs[Keys.VIDEO_CODEC] = updated.videoCodec.name
        prefs[Keys.VIDEO_STAB] = updated.videoStabilization
        prefs[Keys.VIDEO_AUDIO] = updated.videoAudioEnabled
        prefs[Keys.VIDEO_MAX_SECONDS] = updated.videoMaxClipSeconds
        prefs[Keys.VIDEO_GRID_REC] = updated.videoGridWhileRecording
        prefs[Keys.THEME_MODE] = updated.themeMode.name
        prefs[Keys.ACCENT_PRESET] = updated.accentPreset.name
        prefs[Keys.PERFORMANCE_PROFILE] = updated.performanceProfile.name
        prefs[Keys.LIQUID_GLASS] = updated.liquidGlassEnabled
        prefs[Keys.ANIM_INTENSITY] = updated.animationIntensity
        prefs[Keys.MINIMALIST_UI] = updated.minimalistUi
        prefs[Keys.ADVANCED_PRO] = updated.advancedProPanels
        prefs[Keys.HAPTIC_ENABLED] = updated.hapticFeedbackEnabled
        prefs[Keys.HISTOGRAM_DEFAULT] = updated.histogramDefaultVisible
        prefs[Keys.VIEWFINDER_CORNERS] = updated.viewfinderCornerGuides
        prefs[Keys.AI_AUTO_CAPTURE] = updated.aiAutoEnhanceOnCapture
        prefs[Keys.AI_PREFER_LOCAL] = updated.aiPreferLocalWhenPossible
        prefs[Keys.AI_HIGH_QUALITY] = updated.aiHighQualityOutput
        prefs[Keys.AI_MOBILE_DATA] = updated.aiAllowMobileData
        prefs[Keys.AI_WIFI_ONLY] = updated.aiWifiOnly
        prefs[Keys.AI_CONFIRM_CLOUD] = updated.aiConfirmBeforeCloudUpload
        prefs[Keys.AI_PRESERVE_ORIG] = updated.aiPreserveOriginals
        prefs[Keys.PHOTO_FOLDER] = updated.photoFolderName
        prefs[Keys.VIDEO_FOLDER] = updated.videoFolderName
        prefs[Keys.EXPORT_FORMAT] = updated.exportFormat.name
        prefs[Keys.EXPORT_QUALITY] = updated.exportQuality
    }

    val settingsFlow: Flow<LuminaAppSettings> = context.luminaDataStore.data.map(::readFromPreferences)

    suspend fun updateSettings(transform: (LuminaAppSettings) -> LuminaAppSettings) {
        context.luminaDataStore.edit { prefs ->
            val current = readFromPreferences(prefs)
            writeToPreferences(prefs, transform(current))
        }
    }

    suspend fun resetToDefaults() {
        context.luminaDataStore.edit { prefs ->
            writeToPreferences(prefs, LuminaAppSettings())
        }
    }
}
