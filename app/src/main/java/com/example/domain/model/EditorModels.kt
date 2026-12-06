package com.example.domain.model

enum class FilterCategory(val label: String) {
    ALL("Todos"),
    FAVORITES("Favoritos"),
    NATURAL("Naturales"),
    CINEMATIC("Cinematográficos"),
    ANALOG("Analógicos"),
    PORTRAIT("Retratos"),
    BW("Blanco y Negro"),
    LANDSCAPE("Paisajes"),
    NIGHT("Nocturnos"),
    CREATIVE("Creativos"),
    CUSTOM("Personalizados & LUT")
}

data class FilterDefinition(
    val id: String,
    val name: String,
    val category: FilterCategory,
    val exposure: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val temperature: Float = 0f,
    val tint: Float = 0f,
    val shadows: Float = 0f,
    val highlights: Float = 0f,
    val fade: Float = 0f,
    val grain: Float = 0f,
    val vignette: Float = 0f,
    val splitShadowHue: Float = 0f,
    val splitShadowSat: Float = 0f,
    val splitHighlightHue: Float = 0f,
    val splitHighlightSat: Float = 0f,
    val isMonochrome: Boolean = false,
    val isFavorite: Boolean = false,
    val isCustom: Boolean = false,
    val cubeLutPath: String? = null
)

data class CurvePoint(
    val x: Float,
    val y: Float
)

data class HslBandAdjustment(
    val bandName: String,
    val centerHueDeg: Float,
    val hueShift: Float = 0f,
    val saturation: Float = 0f,
    val luminance: Float = 0f
)

data class LocalMaskAdjustment(
    val id: String,
    val isRadial: Boolean = true,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    val radius: Float = 0.35f,
    val feather: Float = 0.4f,
    val exposure: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val clarity: Float = 0f
)

data class SpotRetouchAction(
    val x: Float,
    val y: Float,
    val radiusNorm: Float = 0.03f,
    val isRedEye: Boolean = false
)

data class TextOverlayItem(
    val id: String,
    val text: String,
    val xNorm: Float = 0.5f,
    val yNorm: Float = 0.85f,
    val sizeSp: Float = 26f,
    val colorArgb: Long = 0xFFFFFFFF
)

enum class FrameStyle(val label: String) {
    NONE("Sin marco"),
    POLAROID("Instantánea"),
    GALLERY_WHITE("Galería Blanca"),
    CINEMA_BARS("Bandas Cine"),
    OBSIDIAN_PRO("Marco Oscuro")
}

enum class BlendLayerMode(val label: String) {
    LIGHTEN("Aclarar"),
    SCREEN("Trama"),
    OVERLAY("Superponer"),
    MULTIPLY("Multiplicar"),
    NORMAL("Normal")
}

data class EditorAdjustments(
    val exposure: Float = 0f,          // -2f..+2f
    val brightness: Float = 0f,        // -0.5f..+0.5f
    val contrast: Float = 1f,          // 0.5f..1.8f
    val saturation: Float = 1f,        // 0f..2f
    val vibrance: Float = 0f,          // -1f..+1f
    val temperature: Float = 0f,       // -1f..+1f
    val tint: Float = 0f,              // -1f..+1f
    val highlights: Float = 0f,        // -1f..+1f
    val shadows: Float = 0f,           // -1f..+1f
    val whites: Float = 0f,            // -1f..+1f
    val blacks: Float = 0f,            // -1f..+1f
    val sharpness: Float = 0f,         // 0f..1f
    val clarity: Float = 0f,           // 0f..1f
    val texture: Float = 0f,           // -0.5f..+1f
    val dehaze: Float = 0f,            // 0f..1f
    val vignette: Float = 0f,          // 0f..1f
    val grain: Float = 0f,             // 0f..1f
    val blur: Float = 0f,              // 0f..1f
    val noiseReduction: Float = 0f,    // 0f..1f
    val skinSmoothing: Float = 0f,     // 0f..1f
    val faceLighting: Float = 0f,      // 0f..1f
    val portraitBokeh: Float = 0f,     // 0f..1f
    val rotation90Steps: Int = 0,
    val straightenDegrees: Float = 0f, // -15f..+15f
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val perspectiveVertical: Float = 0f, // -0.35f..+0.35f
    val lensDistortion: Float = 0f,      // -0.35f..+0.35f (barrel/pincushion fix)
    val colorBalanceCyanRed: Float = 0f, // -0.4f..+0.4f
    val colorBalanceMagentaGreen: Float = 0f, // -0.4f..+0.4f
    val colorBalanceYellowBlue: Float = 0f,   // -0.4f..+0.4f
    val cropAspectRatio: Float? = null,
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f,
    val splitShadowHue: Float = 210f,
    val splitShadowSat: Float = 0f,
    val splitHighlightHue: Float = 40f,
    val splitHighlightSat: Float = 0f,
    val rgbCurveMidY: Float = 0.5f,
    val redCurveMidY: Float = 0.5f,
    val greenCurveMidY: Float = 0.5f,
    val blueCurveMidY: Float = 0.5f,
    val hslBands: List<HslBandAdjustment> = defaultHslBands(),
    val localMasks: List<LocalMaskAdjustment> = emptyList(),
    val spotRetouches: List<SpotRetouchAction> = emptyList(),
    val textOverlays: List<TextOverlayItem> = emptyList(),
    val watermarkText: String = "",
    val frameStyle: FrameStyle = FrameStyle.NONE,
    val activeFilterId: String? = null,
    val activeFilterIntensity: Float = 1f,
    val secondaryFilterId: String? = null,
    val secondaryFilterIntensity: Float = 0.5f,
    val backgroundEffect: BackgroundStudioEffect = BackgroundStudioEffect.NONE
)

enum class BackgroundStudioEffect(val label: String) {
    NONE("Original"),
    BOKEH_BLUR("Desenfoque Óptico"),
    STUDIO_DARK("Fondo Estudio Oscuro"),
    TRANSPARENT_CUTOUT("Recorte Transparente")
}

fun defaultHslBands(): List<HslBandAdjustment> = listOf(
    HslBandAdjustment("Rojos", 0f),
    HslBandAdjustment("Naranjas", 30f),
    HslBandAdjustment("Amarillos", 60f),
    HslBandAdjustment("Verdes", 120f),
    HslBandAdjustment("Cianes", 180f),
    HslBandAdjustment("Azules", 240f),
    HslBandAdjustment("Violetas", 280f),
    HslBandAdjustment("Magentas", 320f)
)
