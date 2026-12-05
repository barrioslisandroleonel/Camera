package com.example.filters

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ColorMatrix
import android.net.Uri
import com.example.domain.model.FilterCategory
import com.example.domain.model.FilterDefinition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import kotlin.math.roundToInt

data class CubeLut3D(
    val size: Int,
    val data: FloatArray // size^3 * 3 RGB values in [0,1]
)

object FilterLibrary {

    val builtInFilters: List<FilterDefinition> = listOf(
        // Naturales
        FilterDefinition("nat_natural", "Natural", FilterCategory.NATURAL, contrast = 1.02f, saturation = 1.02f),
        FilterDefinition("nat_warm", "Natural Cálido", FilterCategory.NATURAL, temperature = 0.14f, saturation = 1.05f),
        FilterDefinition("nat_cool", "Natural Frío", FilterCategory.NATURAL, temperature = -0.14f, saturation = 1.02f),
        FilterDefinition("nat_realistic", "Realista", FilterCategory.NATURAL, contrast = 1.05f, shadows = 0.08f, highlights = -0.06f),
        FilterDefinition("nat_soft", "Colores Suaves", FilterCategory.NATURAL, contrast = 0.94f, saturation = 0.88f, highlights = 0.05f),
        FilterDefinition("nat_vivid", "Colores Intensos", FilterCategory.NATURAL, contrast = 1.08f, saturation = 1.24f),
        FilterDefinition("nat_morning", "Luz de Mañana", FilterCategory.NATURAL, exposure = 0.12f, temperature = 0.08f, shadows = 0.12f),
        FilterDefinition("nat_golden", "Luz Dorada", FilterCategory.NATURAL, temperature = 0.28f, tint = 0.05f, saturation = 1.12f, highlights = -0.05f),

        // Cinematográficos
        FilterDefinition("cin_teal_orange", "Cinema Teal & Orange", FilterCategory.CINEMATIC, contrast = 1.14f, splitShadowHue = 195f, splitShadowSat = 0.35f, splitHighlightHue = 32f, splitHighlightSat = 0.35f),
        FilterDefinition("cin_hollywood", "Hollywood", FilterCategory.CINEMATIC, contrast = 1.18f, saturation = 0.92f, vignette = 0.25f, splitShadowHue = 215f, splitShadowSat = 0.22f),
        FilterDefinition("cin_filmic", "Filmic", FilterCategory.CINEMATIC, contrast = 1.08f, fade = 0.12f, grain = 0.12f, saturation = 0.94f),
        FilterDefinition("cin_blue", "Cinematic Blue", FilterCategory.CINEMATIC, temperature = -0.22f, contrast = 1.12f, splitShadowHue = 220f, splitShadowSat = 0.30f),
        FilterDefinition("cin_warm", "Warm Cinema", FilterCategory.CINEMATIC, temperature = 0.20f, contrast = 1.10f, fade = 0.08f, vignette = 0.18f),
        FilterDefinition("cin_drama", "Drama", FilterCategory.CINEMATIC, contrast = 1.26f, saturation = 0.82f, shadows = -0.15f, vignette = 0.32f),
        FilterDefinition("cin_moody", "Moody", FilterCategory.CINEMATIC, exposure = -0.15f, contrast = 1.16f, saturation = 0.78f, fade = 0.14f, vignette = 0.30f),
        FilterDefinition("cin_epic", "Epic", FilterCategory.CINEMATIC, contrast = 1.22f, saturation = 1.08f, highlights = -0.15f, shadows = 0.15f, vignette = 0.22f),

        // Analógicos y Vintage
        FilterDefinition("ana_kodak", "Kodak-inspired", FilterCategory.ANALOG, temperature = 0.12f, contrast = 1.10f, saturation = 1.12f, grain = 0.16f),
        FilterDefinition("ana_portra", "Portra-inspired", FilterCategory.ANALOG, temperature = 0.08f, saturation = 0.95f, shadows = 0.14f, fade = 0.10f, grain = 0.12f),
        FilterDefinition("ana_fuji", "Fuji-inspired", FilterCategory.ANALOG, tint = -0.10f, contrast = 1.08f, saturation = 1.08f, splitShadowHue = 165f, splitShadowSat = 0.18f, grain = 0.14f),
        FilterDefinition("ana_70s", "Vintage 70s", FilterCategory.ANALOG, temperature = 0.24f, fade = 0.20f, saturation = 0.86f, grain = 0.24f, vignette = 0.20f),
        FilterDefinition("ana_80s", "Retro 80s", FilterCategory.ANALOG, tint = 0.16f, contrast = 1.12f, saturation = 1.18f, fade = 0.14f, grain = 0.20f),
        FilterDefinition("ana_grain", "Film Grain", FilterCategory.ANALOG, contrast = 1.06f, grain = 0.34f, fade = 0.08f),
        FilterDefinition("ana_polaroid", "Instantánea", FilterCategory.ANALOG, temperature = 0.10f, tint = -0.06f, fade = 0.22f, contrast = 0.96f, vignette = 0.25f),
        FilterDefinition("ana_classic", "Classic Analog", FilterCategory.ANALOG, contrast = 1.08f, saturation = 0.90f, grain = 0.22f, splitShadowHue = 45f, splitShadowSat = 0.12f),
        FilterDefinition("ana_faded", "Faded Film", FilterCategory.ANALOG, fade = 0.28f, contrast = 0.92f, saturation = 0.84f, grain = 0.18f),
        FilterDefinition("ana_warm_vintage", "Warm Vintage", FilterCategory.ANALOG, temperature = 0.26f, fade = 0.18f, vignette = 0.24f, grain = 0.18f),

        // Retratos
        FilterDefinition("por_soft", "Portrait Soft", FilterCategory.PORTRAIT, contrast = 0.95f, shadows = 0.16f, highlights = -0.10f, temperature = 0.05f),
        FilterDefinition("por_skin", "Skin Natural", FilterCategory.PORTRAIT, temperature = 0.06f, saturation = 0.96f, shadows = 0.12f),
        FilterDefinition("por_golden", "Golden Skin", FilterCategory.PORTRAIT, temperature = 0.18f, saturation = 1.04f, shadows = 0.14f),
        FilterDefinition("por_glow", "Soft Glow", FilterCategory.PORTRAIT, exposure = 0.10f, contrast = 0.92f, highlights = 0.12f, shadows = 0.18f),
        FilterDefinition("por_studio", "Studio", FilterCategory.PORTRAIT, contrast = 1.12f, saturation = 0.95f, vignette = 0.16f),
        FilterDefinition("por_fashion", "Fashion", FilterCategory.PORTRAIT, contrast = 1.18f, saturation = 0.88f, highlights = -0.10f),
        FilterDefinition("por_editorial", "Editorial", FilterCategory.PORTRAIT, contrast = 1.15f, saturation = 0.82f, fade = 0.10f),
        FilterDefinition("por_beauty", "Beauty Natural", FilterCategory.PORTRAIT, exposure = 0.08f, contrast = 0.98f, temperature = 0.04f, shadows = 0.14f),

        // Blanco y Negro
        FilterDefinition("bw_classic", "Classic B&W", FilterCategory.BW, isMonochrome = true, contrast = 1.12f),
        FilterDefinition("bw_high", "High Contrast B&W", FilterCategory.BW, isMonochrome = true, contrast = 1.42f, shadows = -0.12f),
        FilterDefinition("bw_soft", "Soft Monochrome", FilterCategory.BW, isMonochrome = true, contrast = 0.94f, fade = 0.16f),
        FilterDefinition("bw_noir", "Film Noir", FilterCategory.BW, isMonochrome = true, contrast = 1.48f, vignette = 0.40f, grain = 0.22f),
        FilterDefinition("bw_silver", "Silver", FilterCategory.BW, isMonochrome = true, contrast = 1.18f, highlights = 0.12f),
        FilterDefinition("bw_dramatic", "Dramatic Mono", FilterCategory.BW, isMonochrome = true, contrast = 1.35f, vignette = 0.28f),

        // Paisajes
        FilterDefinition("lan_pro", "Landscape Pro", FilterCategory.LANDSCAPE, contrast = 1.12f, saturation = 1.16f, shadows = 0.18f, highlights = -0.14f),
        FilterDefinition("lan_forest", "Forest", FilterCategory.LANDSCAPE, tint = -0.14f, saturation = 1.12f, contrast = 1.08f),
        FilterDefinition("lan_ocean", "Ocean", FilterCategory.LANDSCAPE, temperature = -0.18f, saturation = 1.18f, contrast = 1.10f),
        FilterDefinition("lan_sunset", "Sunset", FilterCategory.LANDSCAPE, temperature = 0.30f, tint = 0.10f, saturation = 1.24f, contrast = 1.12f),
        FilterDefinition("lan_sunrise", "Sunrise", FilterCategory.LANDSCAPE, temperature = 0.22f, exposure = 0.10f, saturation = 1.16f),
        FilterDefinition("lan_deep_green", "Deep Green", FilterCategory.LANDSCAPE, tint = -0.18f, contrast = 1.14f, shadows = -0.06f),
        FilterDefinition("lan_vivid", "Vivid Nature", FilterCategory.LANDSCAPE, saturation = 1.32f, contrast = 1.10f),
        FilterDefinition("lan_blue_sky", "Blue Sky", FilterCategory.LANDSCAPE, temperature = -0.14f, contrast = 1.12f, saturation = 1.18f),

        // Nocturnos
        FilterDefinition("nig_clean", "Night Clean", FilterCategory.NIGHT, shadows = 0.24f, highlights = -0.18f, contrast = 1.06f),
        FilterDefinition("nig_neon", "Neon City", FilterCategory.NIGHT, saturation = 1.30f, contrast = 1.20f, splitShadowHue = 265f, splitShadowSat = 0.25f),
        FilterDefinition("nig_midnight", "Midnight", FilterCategory.NIGHT, exposure = -0.12f, temperature = -0.22f, contrast = 1.18f, vignette = 0.28f),
        FilterDefinition("nig_blue", "Blue Night", FilterCategory.NIGHT, temperature = -0.28f, shadows = 0.16f, contrast = 1.12f),
        FilterDefinition("nig_cinema", "Night Cinema", FilterCategory.NIGHT, contrast = 1.20f, splitShadowHue = 200f, splitShadowSat = 0.28f, splitHighlightHue = 42f, splitHighlightSat = 0.20f),

        // Creativos
        FilterDefinition("cre_cyberpunk", "Cyberpunk", FilterCategory.CREATIVE, tint = 0.26f, temperature = -0.22f, saturation = 1.35f, contrast = 1.24f),
        FilterDefinition("cre_dreamy", "Dreamy", FilterCategory.CREATIVE, exposure = 0.14f, fade = 0.22f, contrast = 0.88f, splitHighlightHue = 310f, splitHighlightSat = 0.18f),
        FilterDefinition("cre_matte", "Matte", FilterCategory.CREATIVE, fade = 0.30f, contrast = 0.94f, saturation = 0.88f),
        FilterDefinition("cre_pastel", "Pastel", FilterCategory.CREATIVE, exposure = 0.15f, saturation = 0.78f, fade = 0.20f, contrast = 0.90f),
        FilterDefinition("cre_neon", "Neon", FilterCategory.CREATIVE, saturation = 1.45f, contrast = 1.25f),
        FilterDefinition("cre_vintage_gold", "Vintage Gold", FilterCategory.CREATIVE, temperature = 0.30f, fade = 0.16f, splitHighlightHue = 45f, splitHighlightSat = 0.30f)
    )

    fun buildComposeColorMatrix(filter: FilterDefinition?, intensity: Float): FloatArray {
        val m = ColorMatrix()
        if (filter == null || intensity <= 0.01f) return m.array

        val effSat = 1f + ((if (filter.isMonochrome) 0f else filter.saturation) - 1f) * intensity
        val effContrast = 1f + (filter.contrast - 1f) * intensity
        val effTemp = filter.temperature * intensity
        val effTint = filter.tint * intensity
        val effExp = filter.exposure * intensity
        val effFade = filter.fade * intensity

        m.setSaturation(effSat)
        val translate = ((-0.5f * effContrast + 0.5f) + effExp * 0.18f + effFade * 0.12f) * 255f
        val rShift = effTemp * 36f + effTint * 12f
        val gShift = -effTint * 24f
        val bShift = -effTemp * 36f + effTint * 12f

        val cMat = ColorMatrix(
            floatArrayOf(
                effContrast, 0f, 0f, 0f, translate + rShift,
                0f, effContrast, 0f, 0f, translate + gShift,
                0f, 0f, effContrast, 0f, translate + bShift,
                0f, 0f, 0f, 1f, 0f
            )
        )
        m.postConcat(cMat)
        return m.array
    }

    suspend fun parseCubeLut(context: Context, uri: Uri): CubeLut3D? = withContext(Dispatchers.IO) {
        try {
            var lutSize = 0
            val values = ArrayList<Float>()
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream)).useLines { lines ->
                    lines.forEach { raw ->
                        val line = raw.trim()
                        if (line.isEmpty() || line.startsWith("#")) return@forEach
                        if (line.startsWith("LUT_3D_SIZE")) {
                            lutSize = line.substringAfter("LUT_3D_SIZE").trim().toIntOrNull() ?: 0
                        } else if (!line.startsWith("TITLE") && !line.startsWith("DOMAIN")) {
                            val parts = line.split(Regex("\\s+"))
                            if (parts.size >= 3) {
                                val r = parts[0].toFloatOrNull()
                                val g = parts[1].toFloatOrNull()
                                val b = parts[2].toFloatOrNull()
                                if (r != null && g != null && b != null) {
                                    values.add(r.coerceIn(0f, 1f))
                                    values.add(g.coerceIn(0f, 1f))
                                    values.add(b.coerceIn(0f, 1f))
                                }
                            }
                        }
                    }
                }
            }
            if (lutSize in 2..65 && values.size >= lutSize * lutSize * lutSize * 3) {
                CubeLut3D(lutSize, values.toFloatArray())
            } else null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun applyCubeLut(bitmap: Bitmap, lut: CubeLut3D, intensity: Float): Bitmap =
        withContext(Dispatchers.Default) {
            val w = bitmap.width
            val h = bitmap.height
            val px = IntArray(w * h)
            bitmap.getPixels(px, 0, w, 0, 0, w, h)
            val s = lut.size
            val maxIdx = s - 1
            val mix = intensity.coerceIn(0f, 1f)

            for (i in px.indices) {
                val p = px[i]
                val r = ((p shr 16) and 0xFF) / 255f
                val g = ((p shr 8) and 0xFF) / 255f
                val b = (p and 0xFF) / 255f

                val ri = (r * maxIdx).roundToInt().coerceIn(0, maxIdx)
                val gi = (g * maxIdx).roundToInt().coerceIn(0, maxIdx)
                val bi = (b * maxIdx).roundToInt().coerceIn(0, maxIdx)

                val lutOffset = ((bi * s * s) + (gi * s) + ri) * 3
                val lr = lut.data[lutOffset]
                val lg = lut.data[lutOffset + 1]
                val lb = lut.data[lutOffset + 2]

                val outR = ((r * (1f - mix) + lr * mix) * 255f).roundToInt().coerceIn(0, 255)
                val outG = ((g * (1f - mix) + lg * mix) * 255f).roundToInt().coerceIn(0, 255)
                val outB = ((b * (1f - mix) + lb * mix) * 255f).roundToInt().coerceIn(0, 255)
                px[i] = (p and 0xFF000000.toInt()) or (outR shl 16) or (outG shl 8) or outB
            }
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            out.setPixels(px, 0, w, 0, 0, w, h)
            out
        }
}
