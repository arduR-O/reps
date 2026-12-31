package com.cutstepssync.ui.theme

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb

internal enum class PetSpritePose {
    IDLE_A,
    IDLE_B,
    BLINK,
    WALK_A,
    WALK_B,
    HAPPY,
    LIFT_A,
    LIFT_B,
    CELEBRATE_A,
    CELEBRATE_B,
    WORKING_A,
    WORKING_B,
    SURPRISED,
    SLEEP_A,
    SLEEP_B,
}

/**
 * Normalized pixel coordinates (`0..24` grid units) where dynamic equipment, cosmetics, world
 * accessories, and emote bubbles attach so crowns never float above sleeping pets and barbells
 * snap directly to paw/tractor-beam/nose anchors.
 */
internal data class PetAnchors(
    val headTopY: Float,
    val eyeY: Float,
    val waistY: Float,
    val handY: Float,
    val emoteCenterX: Float = 17.5f,
    val emoteBottomY: Float = 4.5f,
)

internal data class BakedPetAtlas(
    val gridW: Int,
    val gridH: Int,
    val frames: Map<PetSpritePose, ImageBitmap>,
)

private data class KoiWorldColors(
    val ink: Color,
    val body: Color,
    val hi: Color,
    val shade: Color,
    val saddle: Color,
    val saddleShade: Color,
    val fin: Color,
    val glow: Color,
)

private data class PetAtlasCacheKey(
    val companionId: GymCompanionId,
    val paletteId: RepsPaletteId,
    val worldStyle: AmbientThemeStyle,
    val accentArgb: Int,
    val prAccentArgb: Int,
    val isLight: Boolean,
)

/**
 * Hand-authored `24×24` multi-pose pixel-art sprites for all 5 distinct gym companions:
 * 1. **Bento** (`IRON_CAT`) — Tuxedo Acrobat Cat (glossy `2×2` catchlight eyes, headband tails, swishing tail)
 * 2. **Kip** (`EMBER_DRAKE`) — Winged Pocket Ember-Dragon (flapping bat-wings, cream belly, live flame tail)
 * 3. **Byte** (`MINI_MECH`) — Playdate/Mac Hover CRT Bot (`10×6` recessed screen, twin thrusters, roof LED)
 * 4. **Sora** (`ZEN_KOI`) — World-Chameleon Celestial Spirit Koi (9-world elemental palette morph + chiffon fins)
 * 5. **Yuzu** (`CAPY_BRO`) — Deadpan Zen Capybara (half-lidded eyes, onsen towel + golden yuzu, cruiser skateboard)
 *
 * Every pose is strictly `24×24` with zero baked barbells (equipment snaps dynamically to [PetAnchors]),
 * unbroken chromatic dark outlines (`o`) for dual OLED + Daylight Paper contrast, and exact integer
 * scaling (`32dp = 4x`, `40dp = 5x`, `48dp = 6x`, `56dp = 7x` at 3x xxhdpi).
 */
internal object PixelPetSprites {
    const val GRID = 24
    private const val MAX_CACHE_ENTRIES = 24

    private val atlasCache = object : LinkedHashMap<PetAtlasCacheKey, BakedPetAtlas>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<PetAtlasCacheKey, BakedPetAtlas>?): Boolean =
            size > MAX_CACHE_ENTRIES
    }

    fun anchorsFor(companionId: GymCompanionId, isSleeping: Boolean): PetAnchors = when (companionId) {
        GymCompanionId.IRON_CAT -> if (isSleeping) {
            PetAnchors(headTopY = 12.0f, eyeY = 16.0f, waistY = 18.5f, handY = 19.0f, emoteBottomY = 10.5f)
        } else {
            PetAnchors(headTopY = 3.2f, eyeY = 9.2f, waistY = 16.2f, handY = 13.5f, emoteBottomY = 4.2f)
        }
        GymCompanionId.EMBER_DRAKE -> if (isSleeping) {
            PetAnchors(headTopY = 11.5f, eyeY = 15.8f, waistY = 18.5f, handY = 18.5f, emoteBottomY = 10.0f)
        } else {
            PetAnchors(headTopY = 3.0f, eyeY = 9.0f, waistY = 16.0f, handY = 13.2f, emoteBottomY = 4.0f)
        }
        GymCompanionId.MINI_MECH -> if (isSleeping) {
            PetAnchors(headTopY = 7.5f, eyeY = 11.0f, waistY = 17.5f, handY = 4.0f, emoteBottomY = 6.2f)
        } else {
            PetAnchors(headTopY = 4.2f, eyeY = 9.5f, waistY = 16.5f, handY = 4.2f, emoteBottomY = 3.5f)
        }
        GymCompanionId.ZEN_KOI -> if (isSleeping) {
            PetAnchors(headTopY = 9.0f, eyeY = 13.5f, waistY = 15.0f, handY = 12.0f, emoteBottomY = 8.0f)
        } else {
            PetAnchors(headTopY = 6.2f, eyeY = 11.0f, waistY = 13.0f, handY = 11.0f, emoteBottomY = 5.5f)
        }
        GymCompanionId.CAPY_BRO -> if (isSleeping) {
            PetAnchors(headTopY = 10.5f, eyeY = 15.8f, waistY = 18.5f, handY = 16.0f, emoteBottomY = 8.5f)
        } else {
            PetAnchors(headTopY = 2.0f, eyeY = 11.2f, waistY = 17.0f, handY = 13.5f, emoteBottomY = 3.2f)
        }
        GymCompanionId.NONE -> PetAnchors(4f, 10f, 16f, 13f)
    }

    fun bakeAtlas(
        companionId: GymCompanionId,
        palette: RepsPalette,
        worldStyle: AmbientThemeStyle = palette.id.ambientStyle,
    ): BakedPetAtlas {
        val key = PetAtlasCacheKey(
            companionId = companionId,
            paletteId = palette.id,
            worldStyle = worldStyle,
            accentArgb = palette.accent.toArgb(),
            prAccentArgb = palette.prAccent.toArgb(),
            isLight = palette.isLight,
        )
        synchronized(atlasCache) {
            atlasCache[key]?.let { return it }
        }
        val colorMap = buildPaletteMap(companionId, palette, worldStyle)
        val rawFrames = framesFor(companionId)
        val baked = rawFrames.mapValues { (_, rows) -> rasterize(rows, colorMap) }
        val atlas = BakedPetAtlas(gridW = GRID, gridH = GRID, frames = baked)
        synchronized(atlasCache) {
            atlasCache[key] = atlas
        }
        return atlas
    }

    internal fun rawFramesFor(companionId: GymCompanionId): Map<PetSpritePose, List<String>> = framesFor(companionId)

    internal fun paletteMapFor(
        companionId: GymCompanionId,
        palette: RepsPalette,
        worldStyle: AmbientThemeStyle = palette.id.ambientStyle,
    ): Map<Char, Int> = buildPaletteMap(companionId, palette, worldStyle)

    private fun buildPaletteMap(
        id: GymCompanionId,
        palette: RepsPalette,
        worldStyle: AmbientThemeStyle,
    ): Map<Char, Int> {
        val coolInk = Color(0xFF1A1628).toArgb()
        val warmInk = Color(0xFF281912).toArgb()
        val accent = palette.accent.toArgb()
        val prGold = palette.prAccent.toArgb()
        val blush = Color(0xFFFF96B6).toArgb()
        val white = Color(0xFFFFFBF7).toArgb()

        return when (id) {
            GymCompanionId.IRON_CAT -> mapOf(
                'o' to coolInk,
                'b' to Color(0xFF525E7C).toArgb(), // lifted slate-indigo so Bento pops cleanly on #000000 OLED
                'h' to Color(0xFF8898C0).toArgb(), // crisp upper rim light
                'd' to Color(0xFF363E56).toArgb(),
                'w' to white,
                'a' to accent,
                'e' to Color(0xFF12101C).toArgb(),
                'p' to blush,
                'r' to Color(0xFFE86A84).toArgb(),
                'g' to prGold,
                'c' to Color(0xFF66E8D8).toArgb(),
            )

            GymCompanionId.EMBER_DRAKE -> {
                // Dragon scales & flame subtly adapt to magical worlds (cyan hydrothermal in Abyssal, plasma in Synthwave, prism in Liquid Prism!)
                val (body, hi, shade, flameCore, flameTip) = when (worldStyle) {
                    AmbientThemeStyle.ABYSSAL_DRIFT -> listOf(
                        Color(0xFF2A8A9C), Color(0xFF6CE6EC), Color(0xFF185668), Color(0xFF7CFDF4), Color(0xFF34B8E8),
                    )
                    AmbientThemeStyle.SYNTHWAVE -> listOf(
                        Color(0xFFD63B7E), Color(0xFFFF7EB8), Color(0xFF881F52), Color(0xFF56F0FF), Color(0xFFFF5CA8),
                    )
                    AmbientThemeStyle.STARFIELD -> listOf(
                        Color(0xFF6E58B8), Color(0xFFA996F5), Color(0xFF453482), Color(0xFFFFF2A6), Color(0xFF88D4FF),
                    )
                    AmbientThemeStyle.AURORA_FJORD -> listOf(
                        Color(0xFF2D9C82), Color(0xFF7BF2CE), Color(0xFF1A6356), Color(0xFF9EFFE8), Color(0xFF6BE8A8),
                    )
                    AmbientThemeStyle.LIQUID_PRISM -> listOf(
                        Color(0xFF7B93C8), Color(0xFFD4E6FF), Color(0xFF475A85), Color(0xFF5CEAF5), Color(0xFFFF925C),
                    )
                    else -> listOf(
                        Color(0xFFE04F48), Color(0xFFFF8875), Color(0xFF9C2930), Color(0xFFFFD859), Color(0xFFFF7B33),
                    )
                }
                mapOf(
                    'o' to warmInk,
                    'b' to body.toArgb(),
                    'h' to hi.toArgb(),
                    'd' to shade.toArgb(),
                    'w' to Color(0xFFFFF2D8).toArgb(),
                    'a' to accent,
                    'e' to Color(0xFF181112).toArgb(),
                    'p' to blush,
                    'g' to flameCore.toArgb(),
                    'f' to flameTip.toArgb(),
                    'c' to Color(0xFF56D8C0).toArgb(),
                    'r' to Color(0xFFFFC857).toArgb(), // baby golden horns
                )
            }

            GymCompanionId.MINI_MECH -> {
                // Byte adapts hardware casing: olive Game Boy LCD on Daylight Paper, Vectrex dark CRT on Synthwave!
                when {
                    palette.isLight && worldStyle == AmbientThemeStyle.SUNLIGHT -> mapOf(
                        'o' to Color(0xFF1E221B).toArgb(),
                        'b' to Color(0xFFD5D2C6).toArgb(),
                        'h' to Color(0xFFF2EFE4).toArgb(),
                        'd' to Color(0xFF9A9689).toArgb(),
                        's' to Color(0xFF8FA368).toArgb(), // authentic Game Boy olive-green LCD!
                        'e' to Color(0xFF1F3019).toArgb(),
                        'a' to accent,
                        'w' to Color(0xFFCADC9F).toArgb(),
                        'c' to Color(0xFF2D4822).toArgb(),
                        'p' to Color(0xFFD9647A).toArgb(),
                        'g' to Color(0xFFD49218).toArgb(),
                        'k' to Color(0xFF5E5B52).toArgb(),
                    )
                    worldStyle == AmbientThemeStyle.SYNTHWAVE -> mapOf(
                        'o' to Color(0xFF0E0A1C).toArgb(),
                        'b' to Color(0xFF2C2648).toArgb(),
                        'h' to Color(0xFF584E8A).toArgb(),
                        'd' to Color(0xFF1B1630).toArgb(),
                        's' to Color(0xFF0B0E1A).toArgb(),
                        'e' to Color(0xFF52F4FF).toArgb(),
                        'a' to Color(0xFFFF5EA8).toArgb(),
                        'w' to white,
                        'c' to Color(0xFF52F4FF).toArgb(),
                        'p' to Color(0xFFFF6BA8).toArgb(),
                        'g' to Color(0xFFFFD85A).toArgb(),
                        'k' to Color(0xFF3E3664).toArgb(),
                    )
                    else -> mapOf(
                        'o' to coolInk,
                        'b' to Color(0xFFDCE3EE).toArgb(),
                        'h' to Color(0xFFF7FAFF).toArgb(),
                        'd' to Color(0xFF95A3BA).toArgb(),
                        's' to Color(0xFF131B2B).toArgb(),
                        'e' to accent,
                        'a' to accent,
                        'w' to white,
                        'c' to Color(0xFF5EE8B8).toArgb(),
                        'p' to blush,
                        'g' to prGold,
                        'k' to Color(0xFF66748C).toArgb(),
                    )
                }
            }

            GymCompanionId.ZEN_KOI -> {
                // Full 9-World Elemental Metamorphosis for Sora Spirit Koi!
                val c = when (worldStyle) {
                    AmbientThemeStyle.ABYSSAL_DRIFT -> KoiWorldColors(
                        Color(0xFF091B26), Color(0xFF133A4F), Color(0xFF5CF9EC), Color(0xFF0C2636),
                        Color(0xFF3BF5E6), Color(0xFF14B4C8), Color(0xFF9BFFF8), Color(0xFF64FFF0),
                    )
                    AmbientThemeStyle.STARFIELD -> KoiWorldColors(
                        Color(0xFF13102B), Color(0xFF282458), Color(0xFF9E98E8), Color(0xFF1B173D),
                        Color(0xFFFFDF7A), Color(0xFFE0A838), Color(0xFFC8C2FF), Color(0xFFFFEA99),
                    )
                    AmbientThemeStyle.SYNTHWAVE -> KoiWorldColors(
                        Color(0xFF140A24), Color(0xFF24143D), Color(0xFFFF7EC8), Color(0xFF180C2B),
                        Color(0xFFFF4B9E), Color(0xFF50E8FF), Color(0xFF7AF2FF), Color(0xFFFFD866),
                    )
                    AmbientThemeStyle.TOKYO_RAIN -> KoiWorldColors(
                        Color(0xFF10192A), Color(0xFFE8F4FF), Color(0xFFFFFFFF), Color(0xFFA8C6E8),
                        Color(0xFF38D4F5), Color(0xFFEA4C9A), Color(0xFFC2ECFF), Color(0xFF66F0FF),
                    )
                    AmbientThemeStyle.SUNLIT_DUNES -> KoiWorldColors(
                        Color(0xFF2E1A0E), Color(0xFFFFE7B8), Color(0xFFFFF6E0), Color(0xFFD9AE6E),
                        Color(0xFFD85B2A), Color(0xFFA63A18), Color(0xFFFFE0A0), Color(0xFFFFC854),
                    )
                    AmbientThemeStyle.AERIAL_TIDE -> KoiWorldColors(
                        Color(0xFF122836), Color(0xFFF6FDFF), Color(0xFFFFFFFF), Color(0xFFAEDCE6),
                        Color(0xFF14A8B8), Color(0xFF0D7A8A), Color(0xFFD4F8FF), Color(0xFF6CECF5),
                    )
                    AmbientThemeStyle.AURORA_FJORD -> KoiWorldColors(
                        Color(0xFF0E2028), Color(0xFFEAFBF8), Color(0xFFFFFFFF), Color(0xFF9ED4CE),
                        Color(0xFF42E6B8), Color(0xFF9A7BFF), Color(0xFFC6FFF0), Color(0xFF7BFCE0),
                    )
                    AmbientThemeStyle.LIQUID_PRISM -> KoiWorldColors(
                        Color(0xFF121622), Color(0xFFDCE4F2), Color(0xFFFFFFFF), Color(0xFF8C9AB8),
                        Color(0xFF5CE8F8), Color(0xFFE8984C), Color(0xFFEAF0FF), Color(0xFFB48CFF),
                    )
                    AmbientThemeStyle.SUNLIGHT -> KoiWorldColors(
                        Color(0xFF1B2432), Color(0xFFFFFBF4), Color(0xFFFFFFFF), Color(0xFFC5D0DE),
                        Color(0xFFE84C2C), Color(0xFFC23218), Color(0xFFFFE6D6), Color(0xFF38A8D8),
                    )
                    AmbientThemeStyle.NONE -> if (palette.id == RepsPaletteId.PITCH) {
                        KoiWorldColors(
                            Color(0xFF0E131C), Color(0xFF1F2636), Color(0xFF5C6880), Color(0xFF141824),
                            Color(0xFFF2C94C), Color(0xFFC49218), Color(0xFFFFE58A), Color(0xFF38E8D6),
                        )
                    } else {
                        KoiWorldColors(
                            Color(0xFF182230), Color(0xFFFDF8F2), Color(0xFFFFFFFF), Color(0xFFD4D8E2),
                            Color(0xFFEF5B32), Color(0xFFC9391A), Color(0xFFFFE8D6), Color(0xFF56CCF2),
                        )
                    }
                    AmbientThemeStyle.SAKURA -> KoiWorldColors(
                        Color(0xFF182230), Color(0xFFFDF8F2), Color(0xFFFFFFFF), Color(0xFFD8DCE6),
                        Color(0xFFF25532), Color(0xFFC9381D), Color(0xFFFFDDE8), Color(0xFFFF9EC0),
                    )
                }
                mapOf(
                    'o' to c.ink.toArgb(),
                    'b' to c.body.toArgb(),
                    'h' to c.hi.toArgb(),
                    'd' to c.shade.toArgb(),
                    'v' to c.saddle.toArgb(),
                    'r' to c.saddleShade.toArgb(),
                    'w' to c.fin.toArgb(),
                    'e' to Color(0xFF121620).toArgb(),
                    'p' to blush,
                    'g' to prGold,
                    'c' to c.glow.toArgb(),
                    'a' to accent,
                )
            }

            GymCompanionId.CAPY_BRO -> mapOf(
                'o' to warmInk,
                'b' to Color(0xFFA87852).toArgb(),
                'h' to Color(0xFFD0A076).toArgb(),
                'd' to Color(0xFF784F32).toArgb(),
                'w' to Color(0xFFFFFBF4).toArgb(),
                'e' to Color(0xFF1B120D).toArgb(),
                'p' to blush,
                'g' to Color(0xFFFFC629).toArgb(), // bright yuzu citrus
                'f' to Color(0xFFFFE37A).toArgb(), // yuzu glint
                'c' to Color(0xFF45B85B).toArgb(), // crisp emerald yuzu leaf
                'a' to accent,
                's' to Color(0xFF2B344D).toArgb(), // reflective indigo-slate Deal-With-It sunglasses
                'k' to Color(0xFFC68A4B).toArgb(), // wooden cruiser skateboard deck
                'r' to Color(0xFF3E4452).toArgb(), // skateboard wheels
            )

            GymCompanionId.NONE -> emptyMap()
        }
    }

    private fun rasterize(rows: List<String>, colorMap: Map<Char, Int>): ImageBitmap {
        val pixels = IntArray(GRID * GRID)
        for (y in 0 until minOf(GRID, rows.size)) {
            val row = rows[y]
            for (x in 0 until minOf(GRID, row.length)) {
                val ch = row[x]
                if (ch != '.') {
                    pixels[y * GRID + x] = colorMap[ch] ?: 0
                }
            }
        }
        val bmp = Bitmap.createBitmap(GRID, GRID, Bitmap.Config.ARGB_8888)
        bmp.setPixels(pixels, 0, GRID, 0, 0, GRID, GRID)
        bmp.prepareToDraw()
        return bmp.asImageBitmap()
    }

    private fun framesFor(id: GymCompanionId): Map<PetSpritePose, List<String>> = when (id) {
        GymCompanionId.IRON_CAT -> BENTO_FRAMES
        GymCompanionId.EMBER_DRAKE -> KIP_FRAMES
        GymCompanionId.MINI_MECH -> BYTE_FRAMES
        GymCompanionId.ZEN_KOI -> SORA_FRAMES
        GymCompanionId.CAPY_BRO -> YUZU_FRAMES
        GymCompanionId.NONE -> emptyMap()
    }

    // Helper: validates row width at init if needed; all literals below are exact 24 chars x 24 rows.

    // ========================================================================
    // 1. BENTO — Chibi Tuxedo Acrobat Cat (24x24, 2x2 white-catchlight eyes!)
    // ========================================================================
    private val BENTO_IDLE_A = listOf(
        "........................",
        "........................",
        "........................",
        ".....oo..........oo.....",
        "....opbo........obpo....",
        "....oppboooooooobppo....",
        "....obbhhhhhhhhhhbbo....",
        "....oaaaaaaaaaaaaaaoaa..",
        "...obhbbbbbbbbbbbbhboaa.",
        "...obbbwebbbbbwebbbbo...",
        "...obbbeebbwwbeebbbbo...",
        "...obppbbwwrwwbbppbo.oo.",
        "....obbbbwwwwwbbbbo.obho",
        ".....ooooooooooooo..obbo",
        "....obbbbwwwwwbbbbo.obbo",
        "...owwbbwwwwwwwbbwwoobbo",
        "...owwbbwwwwwwwbbwwoobo.",
        "....odbbwwwwwwwbbddobo..",
        "....oddbbwwwwwbbddobo...",
        ".....odddbbbbbdddboo....",
        "......oowwo.oowwooo.....",
        "......ooooo.ooooo.......",
        "........................",
        "........................",
    )

    private val BENTO_IDLE_B = listOf(
        "........................",
        "........................",
        "........................",
        "........................",
        ".....oo..........oo.....",
        "....opbo........obpo....",
        "....oppboooooooobppoaa..",
        "....obbhhhhhhhhhhbboa...",
        "....oaaaaaaaaaaaaaao....",
        "...obhbbbbbbbbbbbbhbo...",
        "...obbbwebbbbbwebbbbooo.",
        "...obbbeebbwwbeebbbbobho",
        "...obppbbwwrwwbbppboobbo",
        "....obbbbwwwwwbbbbo.obbo",
        "...oowbbbwwwwwbbbwwoobbo",
        "...owwbbwwwwwwwbbwwoobo.",
        "...odbbbwwwwwwwbbbdobo..",
        "....oddbbwwwwwbbddobo...",
        ".....odddbbbbbdddboo....",
        "......oowwo.oowwooo.....",
        "......ooooo.ooooo.......",
        "........................",
        "........................",
        "........................",
    )

    private val BENTO_BLINK = listOf(
        "........................",
        "........................",
        "........................",
        ".....oo..........oo.....",
        "....opbo........obpo....",
        "....oppboooooooobppo....",
        "....obbhhhhhhhhhhbbo....",
        "....oaaaaaaaaaaaaaaoaa..",
        "...obhbbbbbbbbbbbbhboaa.",
        "...obbbbbbbbbbbbbbbbo...",
        "...obbbeeebwwbeeebbbo...",
        "...obppbbwwrwwbbppbo.oo.",
        "....obbbbwwwwwbbbbo.obho",
        ".....ooooooooooooo..obbo",
        "....obbbbwwwwwbbbbo.obbo",
        "...owwbbwwwwwwwbbwwoobbo",
        "...owwbbwwwwwwwbbwwoobo.",
        "....odbbwwwwwwwbbddobo..",
        "....oddbbwwwwwbbddobo...",
        ".....odddbbbbbdddboo....",
        "......oowwo.oowwooo.....",
        "......ooooo.ooooo.......",
        "........................",
        "........................",
    )

    private val BENTO_WALK_A = listOf(
        "........................",
        "........................",
        "......oo........oo......",
        ".....opbo......obpo.....",
        ".....oppboooooobppo.....",
        ".....obbhhhhhhhhbbo.....",
        "....oaaaaaaaaaaaaaaoaaa.",
        "....obhbbbbbbbbbbhbo.aa.",
        "....obbbwebbbbwebbbo....",
        "....obbbeebbwwbeebbo....",
        "....obppbbwwrwwbppbo....",
        ".....obbbbwwwwbbbbo.....",
        "..oo..oooooooooooo......",
        ".obhoobbbbwwwwbbbbo.....",
        ".obbboobbbwwwwbbbwwo....",
        "..oobbodbbwwwwbbdwwo....",
        "....ooooddbbwwbbddo.....",
        ".......oodddbbdddo......",
        "......oowwo...oowwo.....",
        "......oooo.....oooo.....",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val BENTO_WALK_B = listOf(
        "........................",
        "........................",
        "........................",
        "......oo........oo......",
        ".....opbo......obpo.....",
        ".....oppboooooobppo.aa..",
        ".....obbhhhhhhhhbboaa...",
        "....oaaaaaaaaaaaaaao....",
        "....obhbbbbbbbbbbhbo....",
        "....obbbwebbbbwebbbo....",
        "....obbbeebbwwbeebbo....",
        "....obppbbwwrwwbppbo....",
        "...oo.obbbwwwwbbbbo.....",
        "..obhooooooooooooo......",
        "..obbboobbwwwwbbbwwo....",
        "...oobboobwwwwbbdwwo....",
        ".....oooodbbwwbbddo.....",
        "........ooddbbddd.......",
        "........oowwoowwo.......",
        "........ooooooooo.......",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val BENTO_HAPPY = listOf(
        "........................",
        "........................",
        ".....oo..........oo.....",
        "....opbo........obpo....",
        "....oppboooooooobppo.aa.",
        "....obbhhhhhhhhhhbboaa..",
        "....oaaaaaaaaaaaaaao....",
        "...obhbbbbbbbbbbbbhbo...",
        "...obbbeebbbbbeebbbbo...",
        "...obbebebbwwbebebbbo...",
        "...obppbbwwrwwbbppbo.oo.",
        "....obbbbwwwwwbbbbo.obho",
        "..oo.ooooooooooooo..obbo",
        ".owwobbbbwwwwwbbbwwoobbo",
        ".owwoobbwwwwwwwbbwwoobo.",
        "..oo.odbbwwwwwbbddoobo..",
        ".....oddbbwwwbbddoobo...",
        "......odddbbbdddbooo....",
        "......oowwo.oowwo.......",
        "......ooooo.ooooo.......",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    // Clean athletic brace & lockout poses (zero baked barbells — dynamic equipment snaps to paws!)
    private val BENTO_LIFT_A = listOf(
        "........................",
        "........................",
        "........................",
        ".....oo..........oo.....",
        "....opbo........obpo....",
        "....oppboooooooobppo....",
        "....obbhhhhhhhhhhbboaa..",
        "....oaaaaaaaaaaaaaao.aa.",
        "...obhbbbbbbbbbbbbhbo...",
        "...obbeebbbbbbbeeebbo...",
        "...obbbwebbbbbwebbbbo...",
        "...obppbbwwrwwbbppbo.oo.",
        "..ooobbbbwwwwwbbbbooobho",
        ".owwobbbbwwwwwbbbwwoobbo",
        ".owwobbbwwwwwwwbbwwoobo.",
        "..oo.odbbwwwwwbbddoobo..",
        ".....oddbbwwwbbddoobo...",
        ".....odddbbbbbdddboo....",
        ".....oowwo...oowwo......",
        ".....ooooo...ooooo......",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val BENTO_LIFT_B = listOf(
        "........................",
        ".....oo..........oo.....",
        "....opbo........obpo....",
        "....oppboooooooobppo.aa.",
        "....obbhhhhhhhhhhbboaa..",
        "....oaaaaaaaaaaaaaao....",
        "...obhbbbbbbbbbbbbhbo...",
        "...obbbwebbbbbwebbbbo...",
        "...obbbeebbwwbeebbbbo...",
        "...obppbbwwrwwbbppbo....",
        "..oo.obbbwwwwwbbbbo..oo.",
        ".oww.ooooooooooooo..obho",
        ".owwobbbbwwwwwbbbwwoobbo",
        "..ooobbbwwwwwwwbbwwoobo.",
        "....odbbwwwwwwwbbddobo..",
        ".....oddbbwwwbbddoobo...",
        "......odddbbbdddbooo....",
        "......oowwo.oowwo.......",
        "......ooooo.ooooo.......",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val BENTO_CELEBRATE_A = listOf(
        "........................",
        ".....oo..........oo.....",
        "....opbo........obpo....",
        "....oppboooooooobppoaa..",
        "....obbhhhhhhhhhhbbo.aa.",
        "....oaaaaaaaaaaaaaao....",
        "...obhbbbbbbbbbbbbhbo...",
        "...obbgwbbbbbbbgwbbbo...",
        "...obbggbbbwwbbggbbbo...",
        "...obppbbwwrwwbbppbo.oo.",
        ".oo..obbbwwwwwbbbbo.obho",
        "owwo.ooooooooooooo..obbo",
        "owwobbbbbwwwwwbbbwwoobbo",
        ".oo.odbbwwwwwwwbbwwoobo.",
        "....oddbbwwwwwbbddoobo..",
        ".....odddbbbbbdddbooo...",
        ".....oowwo...oowwo......",
        ".....ooooo...ooooo......",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val BENTO_CELEBRATE_B = listOf(
        ".....oo..........oo.....",
        "....opbo........obpo....",
        "....oppboooooooobppo.aa.",
        "....obbhhhhhhhhhhbboaa..",
        "....oaaaaaaaaaaaaaao....",
        "...obhbbbbbbbbbbbbhbo...",
        "...obbbeebbbbbeebbbbo...",
        "...obbebebbwwbebebbbo...",
        "...obppbbwwrwwbbppbo.oo.",
        ".oo..obbbwwwwwbbbbo.obho",
        "owwo.ooooooooooooo..obbo",
        "owwobbbbbwwwwwbbbwwoobbo",
        ".oo.odbbwwwwwwwbbwwoobo.",
        "....oddbbwwwwwbbddoobo..",
        ".....odddbbbbbdddbooo...",
        "......oowwo.oowwo.......",
        "......ooooo.ooooo.......",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val BENTO_SURPRISED = listOf(
        "........................",
        "........................",
        "....oo............oo....",
        "...opbo..........obpo...",
        "...oppboooooooooobppo...",
        "....obbhhhhhhhhhhbboaa..",
        "....oaaaaaaaaaaaaaao.aa.",
        "...obhbbbbbbbbbbbbhbo...",
        "...obbwwebbbbbwwebbbo...",
        "...obbweebbwwbweebbbo...",
        "...obppbbwwowwbbppbo.oo.",
        "....obbbbwwwwwbbbbo.obho",
        ".....ooooooooooooo..obbo",
        "...owwbbbwwwwwbbbwwoobbo",
        "...owwbbwwwwwwwbbwwoobo.",
        "....odbbwwwwwwwbbddobo..",
        ".....oddbbwwwbbddoobo...",
        ".....oowwo...oowwo......",
        ".....ooooo...ooooo......",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val BENTO_SLEEP_A = listOf(
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        ".....oo.......oo........",
        "....opboooooobpo........",
        "....obbhhhhhhbboooo.....",
        "...oaaaaaaaaaaabbbboo...",
        "..obhbbbbbbbbbbbbhbbbo..",
        "..obbbeeebbbbeeebbbbbbo.",
        "..obppbbwwrwwbbppbbbbbo.",
        "..odbbbbwwwwwwbbbbddbbo.",
        "...oddddwwwwwwddddbbbo..",
        "....ooooooooooooooooo...",
        "........................",
        "........................",
    )

    private val BENTO_SLEEP_B = listOf(
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        ".....oo.......oo........",
        "....opboooooobpoooo.....",
        "....obbhhhhhhbbbbbbbo...",
        "...oaaaaaaaaaaabbhbbbo..",
        "..obhbbbbbbbbbbbbbbbbbo.",
        "..obbbeeebbbbeeebbbbbbo.",
        "..obppbbwwrwwbbppbddbbo.",
        "...oddddwwwwwwddddbbbo..",
        "....ooooooooooooooooo...",
        "........................",
        "........................",
    )

    private val BENTO_FRAMES = mapOf(
        PetSpritePose.IDLE_A to BENTO_IDLE_A,
        PetSpritePose.IDLE_B to BENTO_IDLE_B,
        PetSpritePose.BLINK to BENTO_BLINK,
        PetSpritePose.WALK_A to BENTO_WALK_A,
        PetSpritePose.WALK_B to BENTO_WALK_B,
        PetSpritePose.HAPPY to BENTO_HAPPY,
        PetSpritePose.LIFT_A to BENTO_LIFT_A,
        PetSpritePose.LIFT_B to BENTO_LIFT_B,
        PetSpritePose.CELEBRATE_A to BENTO_CELEBRATE_A,
        PetSpritePose.CELEBRATE_B to BENTO_CELEBRATE_B,
        PetSpritePose.WORKING_A to BENTO_WALK_A,
        PetSpritePose.WORKING_B to BENTO_IDLE_B,
        PetSpritePose.SURPRISED to BENTO_SURPRISED,
        PetSpritePose.SLEEP_A to BENTO_SLEEP_A,
        PetSpritePose.SLEEP_B to BENTO_SLEEP_B,
    )

    // ========================================================================
    // 2. KIP — Pocket Winged Ember-Dragon (24x24, flapping wings + tail flame!)
    // ========================================================================
    private val KIP_IDLE_A = listOf(
        "........................",
        "........................",
        "......oo........oo......",
        ".....orro......orro.....",
        "......orboooooobro......",
        ".....obhhhhhhhhhbbo.....",
        "..oo.obhbbbbbbbbhbo.oo..",
        ".oaaobbbwebbbbwebbboaao.",
        "oaaaoobbeebbbbeebboaaao.",
        "oaaaoobppbbhhbbppboaaao.",
        ".ooao.obbbbbbbbbbo.oao..",
        "...oo.oobbbwwbbboo.oo.f.",
        ".....obbbwwwwwwbbbo..fgf",
        "....obbbbwwwwwwbbbbo.gg.",
        "....odbbbwwwwwwbbbdoobo.",
        "....odbbbwwwwwwbbbdoobo.",
        ".....oddbbwwwwbbddobbo..",
        "......odddbbbbdddbboo...",
        ".......oobo..oobooo.....",
        ".......oooo..oooo.......",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val KIP_IDLE_B = listOf(
        "........................",
        "........................",
        "........................",
        "......oo........oo......",
        ".....orro......orro.....",
        "......orboooooobro......",
        ".....obhhhhhhhhhbbo.....",
        "....obbhbbbbbbbbhbbo....",
        "....obbbwebbbbwebbbo....",
        "...oobbbeebbbbeebbboo...",
        "..oaaobppbbhhbbppboaao..",
        ".oaaa.obbbbbbbbbbo.aaao.",
        ".oaaaooobbbwwbbboooaaao.",
        "..oo.obbbwwwwwwbbbo.oo..",
        "....obbbbwwwwwwbbbbo.ff.",
        "....odbbbwwwwwwbbbdooggf",
        ".....oddbbwwwwbbddobgg..",
        "......odddbbbbdddbboo...",
        ".......oobo..oobooo.....",
        ".......oooo..oooo.......",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val KIP_BLINK = listOf(
        "........................",
        "........................",
        "......oo........oo......",
        ".....orro......orro.....",
        "......orboooooobro......",
        ".....obhhhhhhhhhbbo.....",
        "..oo.obhbbbbbbbbhbo.oo..",
        ".oaaobbbbbbbbbbbbboaao..",
        "oaaaoobbeeebbeeebboaaao.",
        "oaaaoobppbbhhbbppboaaao.",
        ".ooao.obbbbbbbbbbo.oao..",
        "...oo.oobbbwwbbboo.oo.f.",
        ".....obbbwwwwwwbbbo..fgf",
        "....obbbbwwwwwwbbbbo.gg.",
        "....odbbbwwwwwwbbbdoobo.",
        "....odbbbwwwwwwbbbdoobo.",
        ".....oddbbwwwwbbddobbo..",
        "......odddbbbbdddbboo...",
        ".......oobo..oobooo.....",
        ".......oooo..oooo.......",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val KIP_WALK_A = listOf(
        "........................",
        "..oo....................",
        ".oaaao....oo....oo......",
        "oaaaaao..orro..orro.....",
        ".oaaaaao..orbooobro.....",
        "..ooaaao.obhhhhhhbbo....",
        "....ooaoobhbbbbbbhbbo...",
        "......ooobbbwebbwebbo...",
        "........obbbeebbeebbo...",
        "....f...obppbbhhbppbo...",
        "...fgf...obbbbbbbbbo....",
        "..oogg..obbbbwwbbbbbo...",
        "...oobboobbbwwwwbbbbo...",
        "....oobbodbbwwwwbbbdo...",
        "......oooddbbwwbbddo....",
        "........oodddbbdddo.....",
        ".........oobo..oobo.....",
        ".........oooo..oooo.....",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val KIP_WALK_B = listOf(
        "........................",
        "........................",
        "..........oo....oo......",
        ".........orro..orro.....",
        "..........orbooobro.....",
        ".........obhhhhhhbbo....",
        "........obhbbbbbbhbbo...",
        "........obbbwebbwebbo...",
        "...ff...obbbeebbeebbo...",
        "..oggf..obppbbhhbppbo...",
        "...ggo..oobbbbbbbboo....",
        "..oobb.oaobbbwwbbbo.....",
        "...ooboaaobbbwwwwbbbo...",
        "....oooaaodbbwwwwbbdo...",
        ".....oaaaodbbwwwwbdo....",
        "......oooodddbbdddo.....",
        ".........oobo..oobo.....",
        ".........oooo..oooo.....",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val KIP_HAPPY = listOf(
        "........................",
        "......oo........oo......",
        ".....orro......orro.....",
        "......orboooooobro......",
        "..oo.obhhhhhhhhhbbo.oo..",
        ".oaaobbhbbbbbbbbhbboaao.",
        "oaaaoobbeebbbbeebboaaao.",
        "oaaaoobbebbbbbebbboaaao.",
        ".ooaoobppbbhhbbppbooao..",
        "...oo.obbbbbbbbbbo.oo.f.",
        ".....oobbbbwwbbbboo..fgf",
        "....obbbbwwwwwwbbbbo.gg.",
        "....odbbbwwwwwwbbbdoobo.",
        ".....oddbbwwwwbbddobbo..",
        "......odddbbbbdddbboo...",
        ".......oobo..oobooo.....",
        ".......oooo..oooo.......",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val KIP_LIFT_A = listOf(
        "........................",
        "........................",
        "......oo........oo......",
        ".....orro......orro.....",
        "......orboooooobro......",
        ".....obhhhhhhhhhbbo.....",
        "..oo.obhbbbbbbbbhbo.oo..",
        ".oaaobbeebbbbbbeeboaao..",
        "oaaaoobbbwebbbwebboaaao.",
        ".ooaoobppbbhhbbppbooao..",
        "...oo.obbbbbbbbbbo.oo.f.",
        "....oobbbbbwwbbbbboo.fgf",
        "...obbbbbwwwwwwbbbbbofg.",
        "...odbbbbwwwwwwbbbbdobo.",
        "....oddbbwwwwwwbbddobbo.",
        ".....odddbbbbbbdddbboo..",
        "......oobo....oobooo....",
        "......oooo....oooo......",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val KIP_LIFT_B = listOf(
        "........................",
        "......oo........oo......",
        ".....orro......orro.....",
        "......orboooooobro......",
        "..oo.obhhhhhhhhhbbo.oo..",
        ".oaaobbhbbbbbbbbhbboaao.",
        "oaaaoobbbwebbbwebboaaao.",
        "oaaaoobbeebbbbeebboaaao.",
        ".ooaoobppbbhhbbppbooao..",
        "...oo.obbbbbbbbbbo.oo.f.",
        "....oobbbbwwwwbbbboo.fgf",
        "....obbbbwwwwwwbbbbo.gg.",
        "....odbbbwwwwwwbbbdoobo.",
        ".....oddbbwwwwbbddobbo..",
        "......odddbbbbdddbboo...",
        ".......oobo..oobooo.....",
        ".......oooo..oooo.......",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val KIP_CELEBRATE_A = listOf(
        "........................",
        "......oo........oo......",
        ".....orro......orro.....",
        "..oo..orboooooobro..oo..",
        ".oaaaoobhhhhhhhhbboaaao.",
        "oaaaaobhbbbbbbbbhboaaaao",
        "oaaaaoobbgwbbbgwbboaaaao",
        ".ooaaobbbggbbbggbboaaoo.",
        "...ooobppbbhhbbppbooo.f.",
        ".....oobbbbwwbbbboo..fgf",
        "....obbbbwwwwwwbbbbofggf",
        "....odbbbwwwwwwbbbdoogg.",
        ".....oddbbwwwwbbddobbo..",
        "......odddbbbbdddbboo...",
        "......oobo....oobo......",
        "......oooo....oooo......",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val KIP_CELEBRATE_B = listOf(
        "......oo........oo......",
        ".....orro......orro.....",
        "..oo..orboooooobro..oo..",
        ".oaaaoobhhhhhhhhbboaaao.",
        "oaaaaobhbbbbbbbbhboaaaao",
        "oaaaaoobbeebbbeebboaaaao",
        ".ooaaobbebbbbbebbboaaoo.",
        "...ooobppbbhhbbppbooo.ff",
        ".....oobbbbwwbbbboo..fgf",
        "....obbbbwwwwwwbbbbo.gg.",
        "....odbbbwwwwwwbbbdoobo.",
        ".....oddbbwwwwbbddobbo..",
        "......odddbbbbdddbboo...",
        ".......oobo..oobo.......",
        ".......oooo..oooo.......",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val KIP_SURPRISED = listOf(
        "........................",
        "........................",
        ".....oo..........oo.....",
        "....orro........orro....",
        ".....orboooooooobro.....",
        ".....obhhhhhhhhhbbo.....",
        "..oo.obhbbbbbbbbhbo.oo..",
        ".oaaobbbwwebbwwebboaao..",
        "oaaaoobbweebbweebboaaao.",
        ".ooaoobppbbbobbbppboao..",
        "...oo.obbbbbbbbbbo.oo...",
        ".....oobbbbwwbbbboo..f..",
        "....obbbbwwwwwwbbbbo.gf.",
        "....odbbbwwwwwwbbbdoobo.",
        ".....oddbbwwwwbbddobbo..",
        "......odddbbbbdddbboo...",
        "......oobo....oobo......",
        "......oooo....oooo......",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val KIP_SLEEP_A = listOf(
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "......oo.....oo.........",
        ".....orrooooorro........",
        ".....obhhhhhhbboooo.....",
        "....obhbbbbbbbbbbbboo...",
        "...obbbbeeebbeeebbbbbo..",
        "..oaaobppbbhhbbppbbbbbo.",
        "..oaaobbbwwwwwwbbbdbggo.",
        "...oo.odddwwwwddddbbgf..",
        ".....ooooooooooooooo.f..",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val KIP_SLEEP_B = listOf(
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "......oo.....oo.........",
        ".....orrooooorroooo.....",
        ".....obhhhhhhbbbbbboo...",
        "....obhbbbbbbbbbbbbbbbo.",
        "...obbbbeeebbeeebbbbbbo.",
        "..oaaobppbbhhbbppbdbggo.",
        "...oo.odddwwwwddddbbgf..",
        ".....ooooooooooooooo....",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val KIP_FRAMES = mapOf(
        PetSpritePose.IDLE_A to KIP_IDLE_A,
        PetSpritePose.IDLE_B to KIP_IDLE_B,
        PetSpritePose.BLINK to KIP_BLINK,
        PetSpritePose.WALK_A to KIP_WALK_A,
        PetSpritePose.WALK_B to KIP_WALK_B,
        PetSpritePose.HAPPY to KIP_HAPPY,
        PetSpritePose.LIFT_A to KIP_LIFT_A,
        PetSpritePose.LIFT_B to KIP_LIFT_B,
        PetSpritePose.CELEBRATE_A to KIP_CELEBRATE_A,
        PetSpritePose.CELEBRATE_B to KIP_CELEBRATE_B,
        PetSpritePose.WORKING_A to KIP_IDLE_A,
        PetSpritePose.WORKING_B to KIP_IDLE_B,
        PetSpritePose.SURPRISED to KIP_SURPRISED,
        PetSpritePose.SLEEP_A to KIP_SLEEP_A,
        PetSpritePose.SLEEP_B to KIP_SLEEP_B,
    )

    // ========================================================================
    // 3. BYTE — Playdate/Mac Hover CRT Telemetry Bot (24x24, 10x6 OLED screen!)
    // ========================================================================
    private val BYTE_IDLE_A = listOf(
        "........................",
        "..........oooo..........",
        ".........oawao..........",
        "..........oooo..........",
        "...........oo...........",
        ".....oooooooooooooo.....",
        "....ohhhhhhhhhhhhhho....",
        "....ohboooooooooobho....",
        "....ohbossssssssobho....",
        "....ohboswesswesobho....",
        "....ohboseesseesobho....",
        "....ohbossssssssobho....",
        "....ohbosspcsspsobho....",
        "....ohbossssssssobho....",
        "....ohboooooooooobho....",
        "....obbbbbbbbbbaabbo....",
        "....oddddddddddddddo....",
        ".....oooooooooooooo.....",
        ".......okk....okk.......",
        ".......okko..okko.......",
        "........cc....cc........",
        "........................",
        "........................",
        "........................",
    )

    private val BYTE_IDLE_B = listOf(
        "........................",
        "........................",
        "..........oooo..........",
        ".........oawao..........",
        "..........oooo..........",
        "...........oo...........",
        ".....oooooooooooooo.....",
        "....ohhhhhhhhhhhhhho....",
        "....ohboooooooooobho....",
        "....ohbossssssssobho....",
        "....ohboswesswesobho....",
        "....ohboseesseesobho....",
        "....ohbossssssssobho....",
        "....ohbosspcsspsobho....",
        "....ohbossssssssobho....",
        "....ohboooooooooobho....",
        "....obbbbbbbbbbaabbo....",
        "....oddddddddddddddo....",
        ".....oooooooooooooo.....",
        ".......okk....okk.......",
        "........cc....cc........",
        "........................",
        "........................",
        "........................",
    )

    private val BYTE_BLINK = listOf(
        "........................",
        "..........oooo..........",
        ".........oawao..........",
        "..........oooo..........",
        "...........oo...........",
        ".....oooooooooooooo.....",
        "....ohhhhhhhhhhhhhho....",
        "....ohboooooooooobho....",
        "....ohbossssssssobho....",
        "....ohbossssssssobho....",
        "....ohboseesseesobho....",
        "....ohbossssssssobho....",
        "....ohbosspcsspsobho....",
        "....ohbossssssssobho....",
        "....ohboooooooooobho....",
        "....obbbbbbbbbbaabbo....",
        "....oddddddddddddddo....",
        ".....oooooooooooooo.....",
        ".......okk....okk.......",
        ".......okko..okko.......",
        "........cc....cc........",
        "........................",
        "........................",
        "........................",
    )

    private val BYTE_WALK_A = listOf(
        "........................",
        "...........oooo.........",
        "..........oawao.........",
        "...........oooo.........",
        "............oo..........",
        "......oooooooooooooo....",
        ".....ohhhhhhhhhhhhhho...",
        ".....ohboooooooooobho...",
        ".....ohbossssssssobho...",
        ".....ohbossweesweobho...",
        ".....ohbosseesseoobho...",
        ".....ohbossssssssobho...",
        ".....ohbossspcspoobho...",
        ".....ohbossssssssobho...",
        ".....ohboooooooooobho...",
        ".....obbbbbbbbbbaabbo...",
        ".....oddddddddddddddo...",
        "......oooooooooooooo....",
        "........okk....okk......",
        ".......okko...okko......",
        "......aa.....aa.........",
        "........................",
        "........................",
        "........................",
    )

    private val BYTE_WALK_B = listOf(
        "........................",
        "........................",
        "...........oooo.........",
        "..........oawao.........",
        "...........oooo.........",
        "............oo..........",
        "......oooooooooooooo....",
        ".....ohhhhhhhhhhhhhho...",
        ".....ohboooooooooobho...",
        ".....ohbossssssssobho...",
        ".....ohbossweesweobho...",
        ".....ohbosseesseoobho...",
        ".....ohbossssssssobho...",
        ".....ohbossspcspoobho...",
        ".....ohbossssssssobho...",
        ".....ohboooooooooobho...",
        ".....obbbbbbbbbbaabbo...",
        ".....oddddddddddddddo...",
        "......oooooooooooooo....",
        "........okk....okk......",
        ".......aa.....aa........",
        "........................",
        "........................",
        "........................",
    )

    private val BYTE_HAPPY = listOf(
        "..........oooo..........",
        ".........oawao..........",
        "..........oooo..........",
        "...........oo...........",
        ".....oooooooooooooo.....",
        "....ohhhhhhhhhhhhhho....",
        "....ohboooooooooobho....",
        "....ohbossssssssobho....",
        "....ohbosesessseobho....",
        "....ohboseessseeobho....",
        "....ohbossssssssobho....",
        "....ohbosppsssppobho....",
        "....ohbossssssssobho....",
        "....ohboooooooooobho....",
        "....obbbbbbbbbbaabbo....",
        "....oddddddddddddddo....",
        ".....oooooooooooooo.....",
        ".......okk....okk.......",
        "........cc....cc........",
        "........cc....cc........",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val BYTE_LIFT_A = listOf(
        "........................",
        "..........oooo..........",
        ".........oawao..........",
        "..........oooo..........",
        "...........oo...........",
        ".....oooooooooooooo.....",
        "....ohhhhhhhhhhhhhho....",
        "....ohboooooooooobho....",
        "....ohbossssssssobho....",
        "....ohboesesseseobho....",
        "....ohboseesseesobho....",
        "....ohboesesseseobho....",
        "....ohbosspcsspsobho....",
        "....ohbossssssssobho....",
        "....ohboooooooooobho....",
        "....obbbbbbbbbbaabbo....",
        "....oddddddddddddddo....",
        ".....oooooooooooooo.....",
        ".......okk....okk.......",
        ".......okko..okko.......",
        "........aa....aa........",
        "........................",
        "........................",
        "........................",
    )

    private val BYTE_CELEBRATE_A = listOf(
        "..........oooo..........",
        ".........ogwgo..........",
        "..........oooo..........",
        "...........oo...........",
        ".....oooooooooooooo.....",
        "....ohhhhhhhhhhhhhho....",
        "....ohboooooooooobho....",
        "....ohbossssssssobho....",
        "....ohbosggssggsobho....",
        "....ohbosggssggsobho....",
        "....ohbossssssssobho....",
        "....ohbosscggcssobho....",
        "....ohbossssssssobho....",
        "....ohboooooooooobho....",
        "....obbbbbbbbbggbbbo....",
        "....oddddddddddddddo....",
        ".....oooooooooooooo.....",
        ".......okk....okk.......",
        "........gg....gg........",
        "........aa....aa........",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val BYTE_SURPRISED = listOf(
        "........................",
        "..........oooo..........",
        ".........ogwgo..........",
        "..........oooo..........",
        "...........oo...........",
        ".....oooooooooooooo.....",
        "....ohhhhhhhhhhhhhho....",
        "....ohboooooooooobho....",
        "....ohbossssssssobho....",
        "....ohboesesseseobho....",
        "....ohbosesssesoobho....",
        "....ohboesesseseobho....",
        "....ohbosssccsssobho....",
        "....ohbossssssssobho....",
        "....ohboooooooooobho....",
        "....obbbbbbbbbppbbbo....",
        "....oddddddddddddddo....",
        ".....oooooooooooooo.....",
        ".......okk....okk.......",
        ".......okko..okko.......",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val BYTE_SLEEP_A = listOf(
        "........................",
        "........................",
        "........................",
        "........................",
        "...........oo...........",
        "...........oo...........",
        ".....oooooooooooooo.....",
        "....ohhhhhhhhhhhhhho....",
        "....ohboooooooooobho....",
        "....ohbossssssssobho....",
        "....ohbossssssssobho....",
        "....ohboseesseesobho....",
        "....ohbossssssssobho....",
        "....ohbossssssssobho....",
        "....ohbossssssssobho....",
        "....ohboooooooooobho....",
        "....obbbbbbbbbbbbbbo....",
        "....oddddddddddddddo....",
        ".....oooooooooooooo.....",
        ".......okk....okk.......",
        ".......okko..okko.......",
        "........................",
        "........................",
        "........................",
    )

    private val BYTE_SLEEP_B = listOf(
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "...........oo...........",
        ".....oooooooooooooo.....",
        "....ohhhhhhhhhhhhhho....",
        "....ohboooooooooobho....",
        "....ohbossssssssobho....",
        "....ohbossssssssobho....",
        "....ohboseesseesobho....",
        "....ohbossssssssobho....",
        "....ohbossssssssobho....",
        "....ohbossssssssobho....",
        "....ohboooooooooobho....",
        "....obbbbbbbbbbbbbbo....",
        "....oddddddddddddddo....",
        ".....oooooooooooooo.....",
        ".......okk....okk.......",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val BYTE_FRAMES = mapOf(
        PetSpritePose.IDLE_A to BYTE_IDLE_A,
        PetSpritePose.IDLE_B to BYTE_IDLE_B,
        PetSpritePose.BLINK to BYTE_BLINK,
        PetSpritePose.WALK_A to BYTE_WALK_A,
        PetSpritePose.WALK_B to BYTE_WALK_B,
        PetSpritePose.HAPPY to BYTE_HAPPY,
        PetSpritePose.LIFT_A to BYTE_LIFT_A,
        PetSpritePose.LIFT_B to BYTE_HAPPY,
        PetSpritePose.CELEBRATE_A to BYTE_CELEBRATE_A,
        PetSpritePose.CELEBRATE_B to BYTE_HAPPY,
        PetSpritePose.WORKING_A to BYTE_IDLE_A,
        PetSpritePose.WORKING_B to BYTE_IDLE_B,
        PetSpritePose.SURPRISED to BYTE_SURPRISED,
        PetSpritePose.SLEEP_A to BYTE_SLEEP_A,
        PetSpritePose.SLEEP_B to BYTE_SLEEP_B,
    )

    // ========================================================================
    // 4. SORA — World-Chameleon Celestial Spirit Koi (24x24, glossy eye + fins!)
    // ========================================================================
    private val SORA_IDLE_A = listOf(
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "..........oooo..........",
        ".........ovvvvo.........",
        ".......ooovrvvoooo......",
        ".oooo.obhvvvvvbbhboo....",
        ".owwwobbvvvvvvvbbvvbo...",
        "..owwobbbbbbbbbbbwebo...",
        "..owwobbbbbbbbbbbeebog..",
        "..owwobbbbwwwwbbbppbog..",
        ".owwwobdddwwwwddddbbo...",
        ".oooo.oodddwwddddboo....",
        "........ooowwwwooo......",
        "..........oooooo........",
        ".....c.............c....",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val SORA_IDLE_B = listOf(
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "..........oooo..........",
        ".oooo....ovvvvo.........",
        ".owwwo.ooovrvvoooo......",
        "..owwwobhvvvvvbbhboo....",
        "..owwobbvvvvvvvbbvvbo...",
        ".owwwobbbbbbbbbbbwebo...",
        ".ooooobbbbbbbbbbbeebog..",
        ".....obbbbwwwwbbbppbog..",
        ".....obdddwwwwddddbbo...",
        "......oodddwwddddboo....",
        "........ooowwwwooo......",
        "....c.....oooooo....c...",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val SORA_BLINK = listOf(
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "..........oooo..........",
        ".........ovvvvo.........",
        ".......ooovrvvoooo......",
        ".oooo.obhvvvvvbbhboo....",
        ".owwwobbvvvvvvvbbvvbo...",
        "..owwobbbbbbbbbbbbbbo...",
        "..owwobbbbbbbbbbbeebog..",
        "..owwobbbbwwwwbbbppbog..",
        ".owwwobdddwwwwddddbbo...",
        ".oooo.oodddwwddddboo....",
        "........ooowwwwooo......",
        "..........oooooo........",
        ".....c.............c....",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val SORA_HAPPY = listOf(
        "........................",
        "........................",
        "........................",
        "..........oooo..........",
        ".........ovvvvo.........",
        ".......ooovrvvoooo......",
        ".oooo.obhvvvvvbbhboo....",
        ".owwwobbvvvvvvvbbvvbo...",
        "..owwobbbbbbbbbbeeebo...",
        "..owwobbbbbbbbbbppebog..",
        "..owwobbbbwwwwbbbppbog..",
        ".owwwobdddwwwwddddbbo...",
        ".oooo.oodddwwddddboo....",
        "........ooowwwwooo......",
        "..........oooooo........",
        "....c......c......c.....",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val SORA_CELEBRATE_A = listOf(
        "........................",
        "........................",
        "..............gg..gg....",
        "..........oooo.gggg.....",
        ".........ovvvvo.........",
        ".......ooovrvvoooo......",
        ".oooo.obhvvvvvbbhboo....",
        ".owwwobbvvvvvvvbbvvbo...",
        "..owwobbbbbbbbbbbwgbo...",
        "..owwobbbbbbbbbbbggbog..",
        "..owwobbbbwwwwbbbppbog..",
        ".owwwobdddwwwwddddbbo...",
        ".oooo.oodddwwddddboo....",
        "........ooowwwwooo......",
        "....g.....oooooo....g...",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val SORA_SURPRISED = listOf(
        "........................",
        "........................",
        "........................",
        "........................",
        "..........oooo..........",
        ".........ovvvvo.........",
        ".......ooovrvvoooo......",
        ".oooo.obhvvvvvbbhboo....",
        ".owwwobbvvvvvvvbbvvbo...",
        "..owwobbbbbbbbbbwwebo...",
        "..owwobbbbbbbbbbwwebog..",
        "..owwobbbbwwwwbbbppbog..",
        ".owwwobdddwwwwddddbbo...",
        ".oooo.oodddwwddddboo....",
        "........ooowwwwooo......",
        "..........oooooo........",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val SORA_SLEEP_A = listOf(
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "..........oooo..........",
        ".........ovvvvo.........",
        ".......ooovrvvoooo......",
        ".oooo.obhvvvvvbbhboo....",
        ".owwwobbvvvvvvvbbvvbo...",
        "..owwobbbbbbbbbbbbbbo...",
        "..owwobbbbbbbbbbbeebog..",
        "..owwobbbbwwwwbbbppbo...",
        ".owwwobdddwwwwddddbbo...",
        ".oooo.oodddwwddddboo....",
        "........ooowwwwooo......",
        "..........oooooo........",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val SORA_SLEEP_B = listOf(
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "..........oooo..........",
        ".........ovvvvo.........",
        ".......ooovrvvoooo......",
        ".oooo.obhvvvvvbbhboo....",
        ".owwwobbvvvvvvvbbvvbo...",
        "..owwobbbbbbbbbbbbbbo...",
        "..owwobbbbbbbbbbbeebog..",
        "..owwobbbbwwwwbbbppbo...",
        ".owwwobdddwwwwddddbbo...",
        ".oooo.oodddwwddddboo....",
        "........ooowwwwooo......",
        "..........oooooo........",
        "........................",
        "........................",
        "........................",
    )

    private val SORA_SWIM_A = listOf(
        "........................",
        "........................",
        "........................",
        "........................",
        "...........oooo.........",
        ".oooo.....ovvvvo........",
        ".owwwo..ooovrvvoooo.....",
        "..owww.obhvvvvvbbhboo...",
        "...owwobbvvvvvvvbbvvbo..",
        "..owwobbbbbbbbbbbwebo...",
        "..owwobbbbbbbbbbbeebog..",
        ".ooooobbbbwwwwbbbppbog..",
        ".....obdddwwwwddddbbo...",
        "......oodddwwddddboo....",
        "....c...ooowwwwooo..c...",
        "..c.......oooooo........",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val SORA_FRAMES = mapOf(
        PetSpritePose.IDLE_A to SORA_IDLE_A,
        PetSpritePose.IDLE_B to SORA_IDLE_B,
        PetSpritePose.BLINK to SORA_BLINK,
        PetSpritePose.WALK_A to SORA_SWIM_A,
        PetSpritePose.WALK_B to SORA_IDLE_B,
        PetSpritePose.HAPPY to SORA_HAPPY,
        PetSpritePose.LIFT_A to SORA_HAPPY,
        PetSpritePose.LIFT_B to SORA_IDLE_B,
        PetSpritePose.CELEBRATE_A to SORA_CELEBRATE_A,
        PetSpritePose.CELEBRATE_B to SORA_HAPPY,
        PetSpritePose.WORKING_A to SORA_IDLE_A,
        PetSpritePose.WORKING_B to SORA_IDLE_B,
        PetSpritePose.SURPRISED to SORA_SURPRISED,
        PetSpritePose.SLEEP_A to SORA_SLEEP_A,
        PetSpritePose.SLEEP_B to SORA_SLEEP_B,
    )

    // ========================================================================
    // 5. YUZU — Deadpan Zen Capybara Legend (24x24, yuzu + skateboard cruiser!)
    // ========================================================================
    private val YUZU_IDLE_A = listOf(
        "........................",
        "............cc..........",
        "..........ooggoo........",
        ".........ogfgggo........",
        ".........ogggggo........",
        "....ooo.oowwwwoo.ooo....",
        "...obhoooowwwwoooohbo...",
        "...obboobbbbbbbboobbo...",
        "....ooobhbbbbbbhbooo....",
        "....obbbbbbbbbbbbbbo....",
        "....obbbddbbbbddbbbo....",
        "....obbbwebhhhwebbbo....",
        "....obppbbheehbbppbo....",
        "....obbbbbheehbbbbbo....",
        "....odbbbhhhhhhbbbdo....",
        "...oobbbbbbbbbbbbbboo...",
        "...obbbbbbbbbbbbbbbbo...",
        "...obbbbbbbbbbbbbbbbo...",
        "...odbbbbbbbbbbbbbbdo...",
        "....odddbbbbbbbbdddo....",
        ".....oooo......oooo.....",
        "........................",
        "........................",
        "........................",
    )

    private val YUZU_IDLE_B = listOf(
        "........................",
        "........................",
        "............cc..........",
        "..........ooggoo........",
        ".........ogfgggo........",
        ".........ogggggo........",
        "....ooo.oowwwwoo.ooo....",
        "...obhoooowwwwoooohbo...",
        "...obboobbbbbbbboobbo...",
        "....ooobhbbbbbbhbooo....",
        "....obbbbbbbbbbbbbbo....",
        "....obbbddbbbbddbbbo....",
        "....obbbwebhhhwebbbo....",
        "....obppbbheehbbppbo....",
        "....obbbbbheehbbbbbo....",
        "...oobbbbhhhhhhbbbboo...",
        "...obbbbbbbbbbbbbbbbo...",
        "...obbbbbbbbbbbbbbbbo...",
        "...odbbbbbbbbbbbbbbdo...",
        "....odddbbbbbbbbdddo....",
        ".....oooo......oooo.....",
        "........................",
        "........................",
        "........................",
    )

    private val YUZU_BLINK = listOf(
        "........................",
        "............cc..........",
        "..........ooggoo........",
        ".........ogfgggo........",
        ".........ogggggo........",
        ".......ooowwwwooo.......",
        "......oowwwwwwwwoo......",
        ".....ooboooooooooboo....",
        "....obhhbbbbbbbbhhbo....",
        "....obbbbbbbbbbbbbbo....",
        "....obbbbbbbbbbbbbbo....",
        "....obbbddbbbbddbbbo....",
        "....obppbbbeeeebbppo....",
        "....obbbbbbeeebbbbbo....",
        "....odbbbbbbbbbbbbdo....",
        "...oobbbbbbbbbbbbbboo...",
        "...obbbbbbbbbbbbbbbbo...",
        "...obbbbbbbbbbbbbbbbo...",
        "...odbbbbbbbbbbbbbbdo...",
        "....odddbbbbbbbbdddo....",
        ".....oooo......oooo.....",
        "........................",
        "........................",
        "........................",
    )

    // Yuzu NEVER runs — cruises deadpan across tabs on a crisp wooden pixel cruiser skateboard!
    private val YUZU_WALK_A = listOf(
        "........................",
        "............cc..........",
        "..........ooggoo........",
        ".........ogfgggo........",
        ".........ogggggo........",
        ".......ooowwwwooo.......",
        "......oowwwwwwwwoo......",
        ".....ooboooooooooboo....",
        "....obhhbbbbbbbbhhbo....",
        "....obbbbbbbbbbbbbbo....",
        "....obbbddbbbbddbbbo....",
        "....obbbwebbbbwebbbo....",
        "....obppbbbeeeebbppo....",
        "....obbbbbbeeebbbbbo....",
        "...oobbbbbbbbbbbbbboo...",
        "...obbbbbbbbbbbbbbbbo...",
        "...odbbbbbbbbbbbbbbdo...",
        "....odddbbbbbbbbdddo....",
        ".....oooo......oooo.....",
        "..oooooooooooooooooooo..",
        "..okkkkkkkkkkkkkkkkkko..",
        "....oorro......oorro....",
        ".....ooo........ooo.....",
        "........................",
    )

    private val YUZU_WALK_B = listOf(
        "........................",
        "...........cc...........",
        ".........ooggoo.........",
        "........ogfgggo.........",
        "........ogggggo.........",
        ".......ooowwwwooo.......",
        "......oowwwwwwwwoo......",
        ".....ooboooooooooboo....",
        "....obhhbbbbbbbbhhbo....",
        "....obbbbbbbbbbbbbbo....",
        "....obbbddbbbbddbbbo....",
        "....obbbwebbbbwebbbo....",
        "....obppbbbeeeebbppo....",
        "....obbbbbbeeebbbbbo....",
        "...oobbbbbbbbbbbbbboo...",
        "...obbbbbbbbbbbbbbbbo...",
        "...odbbbbbbbbbbbbbbdo...",
        "....odddbbbbbbbbdddo....",
        ".....oooo......oooo.....",
        "..oooooooooooooooooooo..",
        "..okkkkkkkkkkkkkkkkkko..",
        "....oorwo......oorwo....",
        ".....ooo........ooo.....",
        "........................",
    )

    private val YUZU_HAPPY = listOf(
        "........................",
        "............cc..........",
        "..........ooggoo........",
        ".........ogfgggo........",
        ".........ogggggo........",
        ".......ooowwwwooo.......",
        "......oowwwwwwwwoo......",
        ".....ooboooooooooboo....",
        "....obhhbbbbbbbbhhbo....",
        "....obbeebbbbbeebbbo....",
        "....obppbbbeeeebbppo....",
        "....obbbbbbeeebbbbbo....",
        "....odbbbbbbbbbbbbdo....",
        "...oobbbbbbbbbbbbbboo...",
        "...obbbbbbbbbbbbbbbbo...",
        "...obbbbbbbbbbbbbbbbo...",
        "...odbbbbbbbbbbbbbbdo...",
        "....odddbbbbbbbbdddo....",
        ".....oooo......oooo.....",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    // Deadpan Deal-With-It pixel sunglasses on PR / Celebrate while the yuzu never budges!
    private val YUZU_CELEBRATE_A = listOf(
        "........................",
        "............cc..........",
        "..........ooggoo........",
        ".........ogfgggo........",
        ".........ogggggo........",
        ".......ooowwwwooo.......",
        "......oowwwwwwwwoo......",
        ".....ooboooooooooboo....",
        "....obhhbbbbbbbbhhbo....",
        "...ossssssosssssssso....",
        "...oswwsssoswwssssso....",
        "...ossssssosssssssso....",
        "....obppbbbeeeebbppo....",
        "....obbbbbbeeebbbbbo....",
        "...oobbbbbbbbbbbbbboo...",
        "...obbbbbbbbbbbbbbbbo...",
        "...odbbbbbbbbbbbbbbdo...",
        "....odddbbbbbbbbdddo....",
        ".....oooo......oooo.....",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val YUZU_SURPRISED = listOf(
        "........................",
        "............cc..........",
        "..........ooggoo........",
        ".........ogfgggo........",
        ".........ogggggo........",
        "........................",
        ".......ooowwwwooo.......",
        ".....ooboooooooooboo....",
        "....obhhbbbbbbbbhhbo....",
        "....obbbwebbbbwebbbo....",
        "....obbbeebbbbeebbbo....",
        "....obppbbbeeeebbppo....",
        "....obbbbbbeeebbbbbo....",
        "...oobbbbbbbbbbbbbboo...",
        "...obbbbbbbbbbbbbbbbo...",
        "...odbbbbbbbbbbbbbbdo...",
        "....odddbbbbbbbbdddo....",
        ".....oooo......oooo.....",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val YUZU_SLEEP_A = listOf(
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "...........cc...........",
        ".........ooggoo.........",
        "........ogfgggo.........",
        ".....oo.owwwwoo.oo......",
        "...oobhoohhhhhhooboo....",
        "..oobhbbbbhhhhbbbbboo...",
        "..obbbddbbhhhhbbddbbbo..",
        "..obppbbhheeeehhbbppbo..",
        "..odbbbbhhhhhhhhbbbbdo..",
        "...odddddbbbbbbdddddo...",
        "....oooooooooooooooo....",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val YUZU_SLEEP_B = listOf(
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "........................",
        "...........cc...........",
        ".........ooggoo.........",
        "........ogfgggo.........",
        ".....oo.owwwwoo.oo......",
        "...oobhoohhhhhhooboo....",
        "..oobhbbbbhhhhbbbbboo...",
        "..obbbddbbhhhhbbddbbbo..",
        "..obppbbhheeeehhbbppbo..",
        "...odddddhhhhhhdddddo...",
        "....oooooooooooooooo....",
        "........................",
        "........................",
        "........................",
        "........................",
    )

    private val YUZU_FRAMES = mapOf(
        PetSpritePose.IDLE_A to YUZU_IDLE_A,
        PetSpritePose.IDLE_B to YUZU_IDLE_B,
        PetSpritePose.BLINK to YUZU_BLINK,
        PetSpritePose.WALK_A to YUZU_WALK_A,
        PetSpritePose.WALK_B to YUZU_WALK_B,
        PetSpritePose.HAPPY to YUZU_HAPPY,
        PetSpritePose.LIFT_A to YUZU_IDLE_A,
        PetSpritePose.LIFT_B to YUZU_IDLE_B,
        PetSpritePose.CELEBRATE_A to YUZU_CELEBRATE_A,
        PetSpritePose.CELEBRATE_B to YUZU_CELEBRATE_A,
        PetSpritePose.WORKING_A to YUZU_WALK_A,
        PetSpritePose.WORKING_B to YUZU_WALK_B,
        PetSpritePose.SURPRISED to YUZU_SURPRISED,
        PetSpritePose.SLEEP_A to YUZU_SLEEP_A,
        PetSpritePose.SLEEP_B to YUZU_SLEEP_B,
    )
}
