package com.example.domain.model

import android.util.Range
import android.util.Size

enum class AppSection(val label: String) {
    CAMERA("Cámara"),
    GALLERY("Galería"),
    EDITOR("Editor"),
    AI_STUDIO("AI Studio"),
    SETTINGS("Ajustes")
}

enum class CaptureMode(
    val label: String,
    val shortLabel: String,
    val description: String,
    val requiresExtensionCheck: Boolean = false
) {
    SMART_AUTO("Automático Inteligente", "AUTO", "Escena inteligente con HDR y tono adaptativo"),
    PRO("Profesional (PRO)", "PRO", "Control manual de ISO, obturador, enfoque, WB y RAW"),
    RAW("RAW (DNG)", "RAW", "Negativo digital sin comprimir (solo si el sensor lo soporta)"),
    VIDEO("Vídeo Pro", "VÍDEO", "Grabación Full HD / 4K, FPS variables y estabilización"),
    PORTRAIT("Retrato", "RETRATO", "Segmentación de sujeto y bokeh regulable", true),
    NIGHT("Noche", "NOCHE", "Fusión nocturna multifotograma y baja luminosidad", true),
    HDR("HDR", "HDR", "Alto rango dinámico en luces y sombras", true),
    LANDSCAPE("Paisaje", "PAISAJE", "Claridad micro-contraste y color natural"),
    MACRO("Macro", "MACRO", "Enfoque cercano de alta definición"),
    FOOD("Alimentos", "COMIDA", "Realce cálido de texturas y saturación apetitosa"),
    PETS("Mascotas", "MASCOTAS", "Obturador rápido para seguimiento de movimiento"),
    SPORTS("Deportes", "DEPORTE", "Alta velocidad de obturación y ráfaga rápida"),
    DOCUMENT("Documentos", "DOCS", "Contraste nítido y corrección de texto"),
    PRODUCT("Productos", "PRODUCTO", "Iluminación limpia y nitidez de bordes"),
    MONOCHROME("Blanco y Negro", "B&N", "Monocromo tonal de alto contraste"),
    PANORAMA("Panorámica", "PANO", "Captura panorámica multipaso con unión horizontal"),
    BURST("Ráfaga", "RÁFAGA", "Secuencia rápida de fotogramas"),
    MULTI_EXPOSURE("Exposición Múltiple", "MULTI", "Fusión creativa de dos exposiciones"),
    LONG_EXPOSURE("Larga Exposición", "LARGA", "Promediado temporal de movimiento y estelas"),
    MIRROR("Modo Espejo", "ESPEJO", "Vista simétrica invertida en tiempo real"),
    PRO_SELFIE("Selfie Pro", "SELFIE", "Retrato frontal con luz facial y tono de piel"),
    NIGHT_TRIPOD("Noche Trípode", "TRÍPODE", "Larga exposición nocturna estabilizada")
}

enum class FlashModeOption(val label: String) {
    OFF("Apagado"),
    AUTO("Automático"),
    ON("Encendido"),
    TORCH("Linterna")
}

enum class AspectRatioOption(val label: String, val ratio: Float) {
    RATIO_4_3("4:3", 4f / 3f),
    RATIO_16_9("16:9", 16f / 9f),
    RATIO_1_1("1:1", 1f),
    FULL("Full", 0f),
    CUSTOM("Recorte", 3f / 2f)
}

enum class GridOverlayType(val label: String) {
    NONE("Sin rejilla"),
    RULE_OF_THIRDS("Tercios"),
    GOLDEN_RATIO("Proporción áurea"),
    DIAGONAL("Diagonales"),
    SQUARE("Cuadrícula")
}

enum class WhiteBalancePreset(val label: String, val kelvin: Int) {
    AUTO("Auto", 0),
    DAYLIGHT("Luz día", 5500),
    CLOUDY("Nublado", 6500),
    SHADE("Sombra", 7500),
    TUNGSTEN("Tungsteno", 3200),
    FLUORESCENT("Fluorescente", 4200),
    CUSTOM("Kelvin", 5000)
}

enum class MeteringMode(val label: String) {
    MATRIX("Matricial"),
    CENTER("Ponderado al centro"),
    SPOT("Puntual")
}

enum class NightProfile(val label: String, val frameCount: Int, val shadowLift: Float) {
    AUTO_NIGHT("Noche Auto", 4, 0.25f),
    URBAN_NIGHT("Noche Urbana", 4, 0.22f),
    NIGHT_SKY("Cielo Nocturno", 6, 0.35f),
    NIGHT_LANDSCAPE("Paisaje Nocturno", 5, 0.30f),
    NIGHT_PORTRAIT("Retrato Nocturno", 3, 0.20f),
    CITY_LIGHTS("Luces de Ciudad", 4, 0.18f),
    TRIPOD_NIGHT("Trípode", 8, 0.40f)
}

enum class TimerOption(val label: String, val seconds: Int) {
    OFF("0s", 0),
    SEC_2("2s", 2),
    SEC_5("5s", 5),
    SEC_10("10s", 10)
}

enum class ZoomType {
    OPTICAL,
    DIGITAL,
    AI_SUPER_RES
}

data class CameraLensInfo(
    val cameraId: String,
    val label: String,
    val isFront: Boolean,
    val zoomEquivalent: Float,
    val focalLengthMm: Float,
    val aperture: Float,
    val minFocusDistanceDiopters: Float,
    val isOpticalLens: Boolean
)

data class HardwareCapabilities(
    val cameraId: String = "0",
    val isFront: Boolean = false,
    val hasFlash: Boolean = false,
    val isoRange: Range<Int>? = null,
    val exposureTimeRangeNs: Range<Long>? = null,
    val supportedShutterSpeedsNs: List<Pair<String, Long>> = emptyList(),
    val evRange: Range<Int> = Range(0, 0),
    val evStep: Float = 0.333f,
    val minFocusDistance: Float = 0f,
    val supportsManualFocus: Boolean = false,
    val supportsManualSensor: Boolean = false,
    val supportsRawDng: Boolean = false,
    val availableApertures: List<Float> = emptyList(),
    val supportsAeLock: Boolean = false,
    val supportsAwbLock: Boolean = false,
    val maxAeRegions: Int = 0,
    val supportsOpticalStabilization: Boolean = false,
    val supportsVideoStabilization: Boolean = false,
    val minZoomRatio: Float = 1f,
    val maxZoomRatio: Float = 1f,
    val supportedJpegSizes: List<Size> = emptyList(),
    val supportedVideoQualities: List<VideoQualityOption> = emptyList(),
    val supportedHighSpeedFps: List<Int> = emptyList(),
    val supportsNightExtension: Boolean = false,
    val supportsHdrExtension: Boolean = false,
    val supportsBokehExtension: Boolean = false,
    val supportsFaceRetouchExtension: Boolean = false
)

enum class PhotoQualityPreset(val label: String, val jpegQuality: Int, val badge: String) {
    MAX("Máxima", 98, "MAX"),
    HIGH("Alta", 90, "ALTA"),
    STANDARD("Estándar", 78, "STD"),
    LOW("Baja · Ligera", 60, "BAJA")
}

enum class VideoQualityOption(val label: String, val width: Int, val height: Int, val suggestedBitrateMbps: Int) {
    SD("480p Baja", 720, 480, 4),
    HD("720p HD", 1280, 720, 10),
    FHD("1080p Full HD", 1920, 1080, 24),
    UHD("4K UHD", 3840, 2160, 45)
}

enum class VideoCodecOption(val label: String) {
    H264("H.264 / AVC"),
    HEVC("H.265 / HEVC")
}

enum class VolumeButtonAction(val label: String) {
    SHUTTER("Disparo / Grabar"),
    ZOOM("Zoom"),
    SYSTEM("Volumen sistema")
}

enum class PerformanceProfile(val label: String, val badge: String, val description: String) {
    AUTO("Auto", "AUTO", "Ajusta Liquid Glass, HDR y memoria según RAM y temperatura"),
    LOW("Gama Baja", "BAJA", "Desactiva blur GPU costoso, reduce búferes y protege fluidez"),
    BALANCED("Equilibrado", "MED", "Efectos translúcidos ligeros y procesamiento equilibrado"),
    HIGH("Máximo", "ALTA", "Liquid Glass completo, HDR multi-frame y máxima resolución")
}

enum class HardwareSupportStatus(val label: String) {
    COMPATIBLE("Compatible"),
    PARTIAL("Compatible parcial"),
    NOT_COMPATIBLE("No compatible"),
    UNVERIFIED_HW("No verificado físicamente")
}

data class VideoSettingsState(
    val quality: VideoQualityOption = VideoQualityOption.FHD,
    val fps: Int = 30,
    val bitrateMbps: Int = 24,
    val codec: VideoCodecOption = VideoCodecOption.H264,
    val stabilizationEnabled: Boolean = true,
    val audioEnabled: Boolean = true,
    val micSourceLabel: String = "Micrófono del dispositivo",
    val isSlowMotion: Boolean = false,
    val isTimeLapse: Boolean = false,
    val timeLapseIntervalSec: Int = 2,
    val speedMultiplier: Float = 1f
)

data class ProManualSettings(
    val autoIso: Boolean = true,
    val iso: Int = 200,
    val autoShutter: Boolean = true,
    val shutterTimeNs: Long = 8_333_333L,
    val autoFocus: Boolean = true,
    val focusDistance: Float = 0f,
    val focusPeakingEnabled: Boolean = false,
    val focusMagnifyEnabled: Boolean = false,
    val whiteBalancePreset: WhiteBalancePreset = WhiteBalancePreset.AUTO,
    val kelvinTemp: Int = 5500,
    val wbTint: Int = 0,
    val evIndex: Int = 0,
    val meteringMode: MeteringMode = MeteringMode.MATRIX,
    val aeLocked: Boolean = false,
    val awbLocked: Boolean = false,
    val afLocked: Boolean = false,
    val selectedAperture: Float? = null,
    val zebrasEnabled: Boolean = false,
    val histogramEnabled: Boolean = true,
    val rgbHistogramEnabled: Boolean = false,
    val intervalometerEnabled: Boolean = false,
    val intervalSeconds: Int = 3,
    val intervalShotCount: Int = 5,
    val bracketingEnabled: Boolean = false,
    val bracketingStepEv: Int = 2
)

data class LiveTelemetry(
    val lumaHistogram: FloatArray = FloatArray(32),
    val redHistogram: FloatArray = FloatArray(32),
    val greenHistogram: FloatArray = FloatArray(32),
    val blueHistogram: FloatArray = FloatArray(32),
    val averageLuma: Float = 0.5f,
    val overexposedPercent: Float = 0f,
    val underexposedPercent: Float = 0f,
    val focusSharpnessScore: Float = 0f,
    val peakingGrid: FloatArray = FloatArray(48),
    val isLowLightScene: Boolean = false,
    val stabilityScore: Float = 1f,
    val horizonRollDegrees: Float = 0f,
    val horizonPitchDegrees: Float = 0f,
    val recommendedIso: Int = 100
) {
    override fun equals(other: Any?): Boolean = other is LiveTelemetry &&
        averageLuma == other.averageLuma &&
        focusSharpnessScore == other.focusSharpnessScore &&
        horizonRollDegrees == other.horizonRollDegrees &&
        stabilityScore == other.stabilityScore &&
        peakingGrid.contentEquals(other.peakingGrid)

    override fun hashCode(): Int {
        var result = averageLuma.hashCode()
        result = 31 * result + focusSharpnessScore.hashCode()
        result = 31 * result + horizonRollDegrees.hashCode()
        result = 31 * result + peakingGrid.contentHashCode()
        return result
    }
}
