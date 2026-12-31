package com.cutstepssync.ui.theme

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb

internal enum class PetEmoteKind {
    NONE,
    HEART,
    STAR,
    TROPHY,
    DUMBBELL,
    CHECK,
    SYNC_A,
    SYNC_B,
    PARCEL,
    MOON,
    SCALE,
    SWEAT_BANG,
    CAMERA,
    SPARK,
}

/**
 * Hand-authored `11×10` dark-outlined pixel speech bubbles containing crisp `7×7` icon glyphs
 * (zero text noise) that stay 100% legible over both pure `#000000` OLED and `Daylight Paper`.
 *
 * Legend: `.` transparent, `o` ink outline, `w` cream bubble fill, `s` bubble inner shade,
 * `r` heart pink/red, `g` PR gold, `e` emerald check, `c` cyan sync/sweat, `a` accent, `k` dark ink
 */
internal object PixelEmoteSprites {
    const val W = 11
    const val H = 10

    private val cache = mutableMapOf<Pair<PetEmoteKind, Int>, ImageBitmap>()

    internal val RAW_GLYPHS: Map<PetEmoteKind, List<String>> = mapOf(
        PetEmoteKind.HEART to listOf(
            ".ooooooooo.",
            "owwwwwwwwwo",
            "owwrrwrrwwo",
            "owrrrrrrrwo",
            "owwrrrrrwwo",
            "owwwrrrwwwo",
            "oswwwrwwwso",
            ".oooosoooo.",
            "....owo....",
            ".....o.....",
        ),
        PetEmoteKind.STAR to listOf(
            ".ooooooooo.",
            "owwwwgwwwwo",
            "owwwwgwwwwo",
            "owwgggggwwo",
            "owwwgggwwwo",
            "owwggwggwwo",
            "oswwwwwwwso",
            ".oooosoooo.",
            "....owo....",
            ".....o.....",
        ),
        PetEmoteKind.TROPHY to listOf(
            ".ooooooooo.",
            "owwgggggwwo",
            "owgwgggwgwo",
            "owwgggggwwo",
            "owwwwgwwwwo",
            "owwwgggwwwo",
            "oswwwwwwwso",
            ".oooosoooo.",
            "....owo....",
            ".....o.....",
        ),
        PetEmoteKind.DUMBBELL to listOf(
            ".ooooooooo.",
            "owwwwwwwwwo",
            "owkwwwwwkwo",
            "owkaaaaakwo",
            "owkwwwwwkwo",
            "owwwwwwwwwo",
            "oswwwwwwwso",
            ".oooosoooo.",
            "....owo....",
            ".....o.....",
        ),
        PetEmoteKind.CHECK to listOf(
            ".ooooooooo.",
            "owwwwwwwwwo",
            "owwwwwwwewo",
            "owwwwwweewo",
            "owewwweewwo",
            "owweeeewwwo",
            "oswwweewwso",
            ".oooosoooo.",
            "....owo....",
            ".....o.....",
        ),
        PetEmoteKind.SYNC_A to listOf(
            ".ooooooooo.",
            "owwwcccwwwo",
            "owwcwwwcwwo",
            "owcwwwwwcwo",
            "owwwwwwcwwo",
            "owwwcccwwwo",
            "oswwwwwwwso",
            ".oooosoooo.",
            "....owo....",
            ".....o.....",
        ),
        PetEmoteKind.SYNC_B to listOf(
            ".ooooooooo.",
            "owwwwcwwwwo",
            "owwccwccwwo",
            "owwwwwwwwwo",
            "owwccwccwwo",
            "owwwwcwwwwo",
            "oswwwwwwwso",
            ".oooosoooo.",
            "....owo....",
            ".....o.....",
        ),
        PetEmoteKind.PARCEL to listOf(
            ".ooooooooo.",
            "owwgggggwwo",
            "owgwwkwwgwo",
            "owgggggggwo",
            "owgwwkwwgwo",
            "owwgggggwwo",
            "oswwwwwwwso",
            ".oooosoooo.",
            "....owo....",
            ".....o.....",
        ),
        PetEmoteKind.MOON to listOf(
            ".ooooooooo.",
            "owwwwggwwwo",
            "owwwggwwwwo",
            "owwwggwwwwo",
            "owwwgggwwwo",
            "owwwwggwwwo",
            "oswwwwwwwso",
            ".oooosoooo.",
            "....owo....",
            ".....o.....",
        ),
        PetEmoteKind.SCALE to listOf(
            ".ooooooooo.",
            "owwwkkkwwwo",
            "owwkcwckwwo",
            "owwkccckwwo",
            "owwkkkkkwwo",
            "owwwwwwwwwo",
            "oswwwwwwwso",
            ".oooosoooo.",
            "....owo....",
            ".....o.....",
        ),
        PetEmoteKind.SWEAT_BANG to listOf(
            ".ooooooooo.",
            "owwwrwwcwwo",
            "owwwrwwccwo",
            "owwwrwwccwo",
            "owwwwwwwwwo",
            "owwwrwwwwwo",
            "oswwwwwwwso",
            ".oooosoooo.",
            "....owo....",
            ".....o.....",
        ),
        PetEmoteKind.CAMERA to listOf(
            ".ooooooooo.",
            "owwwkkkwwwo",
            "owkkkkkkkwo",
            "owkkcwkckwo",
            "owkkccckkwo",
            "owkkkkkkkwo",
            "oswwwwwwwso",
            ".oooosoooo.",
            "....owo....",
            ".....o.....",
        ),
        PetEmoteKind.SPARK to listOf(
            ".ooooooooo.",
            "owwwwawwwwo",
            "owwwwawwwwo",
            "owwaaaaawwo",
            "owwwwawwwwo",
            "owwwwawwwwo",
            "oswwwwwwwso",
            ".oooosoooo.",
            "....owo....",
            ".....o.....",
        ),
    )

    fun getBitmap(kind: PetEmoteKind, accentColor: Color): ImageBitmap? {
        if (kind == PetEmoteKind.NONE) return null
        val accentArgb = accentColor.toArgb()
        val key = kind to accentArgb
        synchronized(cache) {
            cache[key]?.let { return it }
            if (cache.size > 48) cache.clear()
        }
        val rows = RAW_GLYPHS[kind] ?: return null
        val colors = mapOf(
            'o' to Color(0xFF1A1626).toArgb(),
            'w' to Color(0xFFFFFDF8).toArgb(),
            's' to Color(0xFFE6DFD3).toArgb(),
            'r' to Color(0xFFEA4C74).toArgb(),
            'g' to Color(0xFFE6A21E).toArgb(),
            'e' to Color(0xFF1FA86B).toArgb(),
            'c' to Color(0xFF1B9ED9).toArgb(),
            'a' to accentArgb,
            'k' to Color(0xFF2B2F40).toArgb(),
        )
        val pixels = IntArray(W * H)
        for (y in 0 until H) {
            val row = rows[y]
            for (x in 0 until W) {
                val ch = row[x]
                if (ch != '.') {
                    pixels[y * W + x] = colors[ch] ?: 0
                }
            }
        }
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        bmp.setPixels(pixels, 0, W, 0, 0, W, H)
        bmp.prepareToDraw()
        val img = bmp.asImageBitmap()
        synchronized(cache) { cache[key] = img }
        return img
    }
}
