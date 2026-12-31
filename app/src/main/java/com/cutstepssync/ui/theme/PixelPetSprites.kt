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
    HAPPY,
    LIFT_A,
    LIFT_B,
    PR,
    SLEEP_A,
    SLEEP_B,
}

internal data class BakedPetAtlas(
    val gridW: Int,
    val gridH: Int,
    val frames: Map<PetSpritePose, ImageBitmap>,
)

/**
 * Hand-authored 20x20 multi-frame pixel-art sprites for all 5 gym companions.
 * Baked once per `(companionId, paletteId)` into tiny ~10 KB ARGB_8888 ImageBitmaps and
 * drawn with `FilterQuality.None` for razor-sharp nearest-neighbor OLED pixel craft.
 *
 * Palette key:
 * `.` transparent   `o` ink outline   `b` main body     `d` body shade   `h` body highlight
 * `w` white/cream   `a` theme accent  `e` eye ink       `p` cheek blush  `g` gold/yuzu/trophy
 * `m` steel bar     `s` slate/screen  `c` cyan visor    `v` vermilion    `r` red/bandana
 */
internal object PixelPetSprites {
    private const val GRID = 20
    private const val MAX_CACHE_ENTRIES = 12
    private val atlasCache = object : LinkedHashMap<Pair<GymCompanionId, RepsPaletteId>, BakedPetAtlas>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<GymCompanionId, RepsPaletteId>, BakedPetAtlas>?): Boolean =
            size > MAX_CACHE_ENTRIES
    }

    fun bakeAtlas(companionId: GymCompanionId, palette: RepsPalette): BakedPetAtlas {
        val key = companionId to palette.id
        synchronized(atlasCache) {
            atlasCache[key]?.let { return it }
        }
        val colorMap = buildPaletteMap(companionId, palette)
        val rawFrames = framesFor(companionId)
        val baked = rawFrames.mapValues { (_, rows) ->
            rasterize(rows, colorMap)
        }
        val atlas = BakedPetAtlas(gridW = GRID, gridH = GRID, frames = baked)
        synchronized(atlasCache) {
            atlasCache[key] = atlas
        }
        return atlas
    }

    private fun buildPaletteMap(id: GymCompanionId, palette: RepsPalette): Map<Char, Int> {
        val ink = Color(0xFF171321).toArgb()
        val warmInk = Color(0xFF231814).toArgb()
        val accent = palette.accent.toArgb()
        val prGold = palette.prAccent.toArgb()
        val blush = Color(0xFFFF94B2).toArgb()
        val steel = Color(0xFFD8DEE9).toArgb()
        val white = Color(0xFFFAF8F5).toArgb()

        return when (id) {
            GymCompanionId.IRON_CAT -> mapOf(
                'o' to ink,
                'b' to Color(0xFF434A60).toArgb(),
                'd' to Color(0xFF2E3346).toArgb(),
                'h' to Color(0xFF66708E).toArgb(),
                'w' to white,
                'a' to accent,
                'e' to Color(0xFF12121A).toArgb(),
                'p' to blush,
                'g' to prGold,
                'm' to steel,
                'r' to Color(0xFFE0526F).toArgb(),
            )
            GymCompanionId.PIXEL_SHIBA -> mapOf(
                'o' to warmInk,
                'b' to Color(0xFFE29B47).toArgb(),
                'd' to Color(0xFFBC742A).toArgb(),
                'h' to Color(0xFFF4BC72).toArgb(),
                'w' to Color(0xFFFFF4E3).toArgb(),
                'a' to accent,
                'e' to Color(0xFF1D1410).toArgb(),
                'p' to blush,
                'g' to prGold,
                'm' to steel,
                'r' to Color(0xFFD94A4A).toArgb(),
            )
            GymCompanionId.MINI_MECH -> mapOf(
                'o' to ink,
                'b' to Color(0xFFD4DAE4).toArgb(),
                'd' to Color(0xFF94A0B4).toArgb(),
                'h' to Color(0xFFF0F4FA).toArgb(),
                'w' to white,
                's' to Color(0xFF151C2B).toArgb(),
                'a' to accent,
                'c' to Color(0xFF5CE0A8).toArgb(),
                'e' to accent,
                'p' to blush,
                'g' to prGold,
                'm' to Color(0xFF68758C).toArgb(),
            )
            GymCompanionId.ZEN_KOI -> mapOf(
                'o' to Color(0xFF182230).toArgb(),
                'b' to Color(0xFFFDF8F2).toArgb(),
                'd' to Color(0xFFD9DCE6).toArgb(),
                'h' to Color(0xFFFFFFFF).toArgb(),
                'v' to Color(0xFFEF5B32).toArgb(),
                'r' to Color(0xFFD13A1F).toArgb(),
                'w' to Color(0xFFFFE5D0).toArgb(),
                'p' to blush,
                'a' to accent,
                'e' to Color(0xFF141821).toArgb(),
                'g' to prGold,
                'm' to steel,
                'c' to Color(0xFF56CCF2).toArgb(),
            )
            GymCompanionId.CAPY_BRO -> mapOf(
                'o' to warmInk,
                'b' to Color(0xFF9D6E49).toArgb(),
                'd' to Color(0xFF764E31).toArgb(),
                'h' to Color(0xFFC29269).toArgb(),
                'w' to Color(0xFFF9F4EB).toArgb(),
                'a' to accent,
                'e' to Color(0xFF1C130E).toArgb(),
                'p' to blush,
                'g' to Color(0xFFFFC233).toArgb(), // bright yuzu citrus!
                'c' to Color(0xFF4CA85A).toArgb(), // tiny yuzu leaf!
                'm' to steel,
                's' to Color(0xFF1A1A22).toArgb(), // cool PR shades!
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
        return bmp.asImageBitmap()
    }

    private fun framesFor(id: GymCompanionId): Map<PetSpritePose, List<String>> = when (id) {
        GymCompanionId.IRON_CAT -> BENTO_CAT_FRAMES
        GymCompanionId.PIXEL_SHIBA -> MOCHI_SHIBA_FRAMES
        GymCompanionId.MINI_MECH -> BYTE_BOT_FRAMES
        GymCompanionId.ZEN_KOI -> SORA_KOI_FRAMES
        GymCompanionId.CAPY_BRO -> YUZU_CAPY_FRAMES
        GymCompanionId.NONE -> emptyMap()
    }

    // ------------------------------------------------------------------------
    // 1. BENTO — Tuxedo Headband Cat (fluttering headband knot + barbell press)
    // ------------------------------------------------------------------------
    private val BENTO_IDLE_A = listOf(
        "....................",
        "....................",
        "....oo......oo......",
        "...opbo....obpo.....",
        "...obbooooobbo......",
        "...oaaaaaaaaaoaa....",
        "..obhbbbbbbbho.aa...",
        "..obbabbbbabbo......",
        "..obpbbwbbbpbo......",
        "...obbbwwbbbo...oo..",
        "....oooooooo...obbo.",
        "...obbbwwbbbo...obo.",
        "..obbbwwwwbbbo..obo.",
        "..odbbwwwwbbdo.obbo.",
        "..odbbwwwwbbdoobbo..",
        "...oddbwwwbddbbo....",
        "....ooww.owwooo.....",
        "....oooo.oooo.......",
        "....................",
        "....................",
    )

    private val BENTO_IDLE_B = listOf(
        "....................",
        "....................",
        "....................",
        "....oo......oo......",
        "...opbo....obpo.....",
        "...obbooooobbo.aa...",
        "...oaaaaaaaaaoa.....",
        "..obhbbbbbbbho......",
        "..obbabbbbabbo......",
        "..obpbbwbbbpbo..oo..",
        "...obbbwwbbbo..obbo.",
        "...oooooooooo..obo..",
        "..obbbwwwwbbbo.obo..",
        "..odbbwwwwbbdoobbo..",
        "..odbbwwwwbbdobbo...",
        "...oddbwwwbddbo.....",
        "....ooww.owwoo......",
        "....oooo.oooo.......",
        "....................",
        "....................",
    )

    private val BENTO_BLINK = listOf(
        "....................",
        "....................",
        "....oo......oo......",
        "...opbo....obpo.....",
        "...obbooooobbo......",
        "...oaaaaaaaaaoaa....",
        "..obhbbbbbbbho.aa...",
        "..obeeebbbeeeo......",
        "..obpbbwbbbpbo......",
        "...obbbwwbbbo...oo..",
        "....oooooooo...obbo.",
        "...obbbwwbbbo...obo.",
        "..obbbwwwwbbbo..obo.",
        "..odbbwwwwbbdo.obbo.",
        "..odbbwwwwbbdoobbo..",
        "...oddbwwwbddbbo....",
        "....ooww.owwooo.....",
        "....oooo.oooo.......",
        "....................",
        "....................",
    )

    private val BENTO_HAPPY = listOf(
        "....................",
        "....oo......oo......",
        "...opbo....obpo.....",
        "...obbooooobbo..aa..",
        "...oaaaaaaaaaoaa....",
        "..obhbbbbbbbho......",
        "..obabbbbbabbo......",
        "..obpbbpbbbpbo......",
        "...obbbwwbbbo..oo...",
        "....oooooooo..obbo..",
        "..owbbwwwwbbwo.obo..",
        "..oobbwwwwbboo.obo..",
        "...odbbwwbbdo.obbo..",
        "...odbbwwbbdoobbo...",
        "....oddbbbddbo......",
        "....ooww.owwo.......",
        "....oooo.oooo.......",
        "....................",
        "....................",
        "....................",
    )

    private val BENTO_LIFT_A = listOf(
        "..aa............aa..",
        "..aammmmmmmmmmmmaa..",
        "..aa............aa..",
        "....o..oo..oo..o....",
        "...owwobboobbwwo....",
        "...o.oaaaaaaaaaoa...",
        ".....obhbbbbbho.a...",
        ".....obbabbbabo.....",
        ".....obpbbwbpbo.....",
        "......obbbwbbo..oo..",
        ".....obbbwwbbbo.obo.",
        ".....odbbwwbbdo.obo.",
        ".....odbbwwbbdoobbo.",
        "......oddbbbddbbo...",
        "......ooww.owwoo....",
        "......oooo.oooo.....",
        "....................",
        "....................",
        "....................",
        "....................",
    )

    private val BENTO_LIFT_B = listOf(
        "....................",
        "....................",
        "..aa............aa..",
        "..aammmmmmmmmmmmaa..",
        "..aa.o.oo..oo.o.aa..",
        "....owobboobbowo....",
        ".....oaaaaaaaaaoa...",
        ".....obhbbbbbho.a...",
        ".....obbabbbabo.....",
        ".....obpbbwbpbo..oo.",
        ".....obbbwwbbbo.obo.",
        "....odbbbwwbbbdoobo.",
        "....odbbbwwbbbdobo..",
        ".....odddbbdddbbo...",
        ".....ooww..owwoo....",
        ".....oooo..oooo.....",
        "....................",
        "....................",
        "....................",
        "....................",
    )

    private val BENTO_PR = listOf(
        "..gg.....gg.....gg..",
        "..ggmmmmggggmmmmgg..",
        "..gg.....oo.....gg..",
        "....o..oo..oo..o....",
        "...owwobboobbwwo....",
        ".....oaaaaaaaaaoa...",
        ".....obhbbbbbho.a...",
        ".....obbgbbbgbo.....",
        ".....obpbbpbpbo.....",
        "......obbbwbbo..oo..",
        ".....obbbwwbbbo.obo.",
        ".....odbbwwbbdoobbo.",
        "......oddbbbddbbo...",
        "......ooww.owwoo....",
        "......oooo.oooo.....",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
    )

    private val BENTO_SLEEP_A = listOf(
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "....oo.....oo.......",
        "...obboooobbo.......",
        "...oaaaaaaaaaoa.....",
        "..obhbbbbbbbbbooo...",
        "..obeeebbbeeeobbbo..",
        "..obpbbwbbbpboobbbo.",
        "..odbbbwwbbbbdobbbo.",
        "...odddwwwwddddbbo..",
        "....ooooooooooooo...",
        "....................",
        "....................",
        "....................",
    )

    private val BENTO_SLEEP_B = listOf(
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "....oo.....oo.......",
        "...obboooobbo.......",
        "...oaaaaaaaaaoa.....",
        "..obhbbbbbbbbbooo...",
        "..obeeebbbeeeobbbo..",
        "..obpbbwbbbpboobbbo.",
        "...odddwwwwddddbbo..",
        "....ooooooooooooo...",
        "....................",
        "....................",
        "....................",
    )

    private val BENTO_CAT_FRAMES = mapOf(
        PetSpritePose.IDLE_A to BENTO_IDLE_A,
        PetSpritePose.IDLE_B to BENTO_IDLE_B,
        PetSpritePose.BLINK to BENTO_BLINK,
        PetSpritePose.HAPPY to BENTO_HAPPY,
        PetSpritePose.LIFT_A to BENTO_LIFT_A,
        PetSpritePose.LIFT_B to BENTO_LIFT_B,
        PetSpritePose.PR to BENTO_PR,
        PetSpritePose.SLEEP_A to BENTO_SLEEP_A,
        PetSpritePose.SLEEP_B to BENTO_SLEEP_B,
    )

    // ------------------------------------------------------------------------
    // 2. MOCHI — Bandana Shiba (golden fur, cream eyebrow pips, curled tail)
    // ------------------------------------------------------------------------
    private val MOCHI_IDLE_A = listOf(
        "....................",
        "....................",
        "...oo........oo.....",
        "..obbo......obbo....",
        "..obhboooooobhbo....",
        "..obbhbbbbbbhbbo....",
        "..obbwbbbbbbwbbo....",
        "..obbebbbbbbebbo....",
        "..owpbbbeebbbpwo....",
        "..owwwwwppwwwwwo.oo.",
        "...owwwwwwwwwwo.obbo",
        "...ooaaaaaaaaao.obho",
        "..obbbaaaaaaabboobo.",
        "..obbbwwaawwbbboobo.",
        "..odbbwwwwwwbbdobbo.",
        "...odbbwwwwbbddbo...",
        "....ooww..owwooo....",
        "....oooo..oooo......",
        "....................",
        "....................",
    )

    private val MOCHI_IDLE_B = listOf(
        "....................",
        "....................",
        "....................",
        "...oo........oo.....",
        "..obbo......obbo....",
        "..obhboooooobhbo....",
        "..obbhbbbbbbhbbo....",
        "..obbwbbbbbbwbbo....",
        "..obbebbbbbbebbo.oo.",
        "..owpbbbeebbbpwoobbo",
        "..owwwwwppwwwwwoobho",
        "...ooaaaaaaaaao.obo.",
        "..obbbaaaaaaabboobo.",
        "..obbbwwaawwbbdobbo.",
        "..odbbwwwwwwbbdbo...",
        "...odbbwwwwbbddo....",
        "....ooww..owwo......",
        "....oooo..oooo......",
        "....................",
        "....................",
    )

    private val MOCHI_BLINK = listOf(
        "....................",
        "....................",
        "...oo........oo.....",
        "..obbo......obbo....",
        "..obhboooooobhbo....",
        "..obbhbbbbbbhbbo....",
        "..obbwbbbbbbwbbo....",
        "..obeeebbbbeeebo....",
        "..owpbbbeebbbpwo....",
        "..owwwwwppwwwwwo.oo.",
        "...owwwwwwwwwwo.obbo",
        "...ooaaaaaaaaao.obho",
        "..obbbaaaaaaabboobo.",
        "..obbbwwaawwbbboobo.",
        "..odbbwwwwwwbbdobbo.",
        "...odbbwwwwbbddbo...",
        "....ooww..owwooo....",
        "....oooo..oooo......",
        "....................",
        "....................",
    )

    private val MOCHI_HAPPY = listOf(
        "....................",
        "...oo........oo.....",
        "..obbo......obbo....",
        "..obhboooooobhbo....",
        "..obbhbbbbbbhbbo....",
        "..obebbbbbbbbebo....",
        "..owpbbbeebbbpwo.oo.",
        "..owwwwwppwwwwwoobbo",
        "...owwwwppwwwwo.obho",
        "...ooaaaaaaaaao.obo.",
        "..owbbaaaaaaabwoobo.",
        "..oobbwwaawwbboobbo.",
        "...odbbwwwwbbddbo...",
        "...odbbwwwwbbddo....",
        "....ooww..owwo......",
        "....oooo..oooo......",
        "....................",
        "....................",
        "....................",
        "....................",
    )

    private val MOCHI_LIFT_A = listOf(
        ".aa..............aa.",
        ".aammmmmmmmmmmmmmaa.",
        ".aa..............aa.",
        "...o.oo....oo.o.....",
        "..owobboooobbowo....",
        "..o.obhbbbbbhbo.....",
        "....obbebbbbebbo....",
        "....owpbbebbwpwo....",
        "....owwwwppwwwwo.oo.",
        "....ooaaaaaaaaaoobbo",
        "....obbbaaaabbbboobo",
        "....odbbwwwwbbddobo.",
        ".....odbbwwbbddbo...",
        ".....ooww..owwoo....",
        ".....oooo..oooo.....",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
    )

    private val MOCHI_LIFT_B = listOf(
        "....................",
        "....................",
        ".aa..............aa.",
        ".aammmmmmmmmmmmmmaa.",
        ".aa.o.oo..oo.o...aa.",
        "...owobboobbowo.....",
        "....obhbbbbbhbo.....",
        "....obbebbbbebbo....",
        "....owpbbebbwpwo.oo.",
        "....owwwwppwwwwoobbo",
        "....ooaaaaaaaaaoobo.",
        "...obbbbaaaabbbbooo.",
        "...odbbbwwwwbbbdo...",
        "....oddbwwwwbddo....",
        "....ooww....owwo....",
        "....oooo....oooo....",
        "....................",
        "....................",
        "....................",
        "....................",
    )

    private val MOCHI_PR = listOf(
        ".gg......gg......gg.",
        ".ggmmmmmggggmmmmmgg.",
        ".gg......oo......gg.",
        "...o.oo....oo.o.....",
        "..owobboooobbowo....",
        "....obhbbbbbhbo.....",
        "....obbgbbbbgbbo....",
        "....owpbbpbbwpwo.oo.",
        "....owwwwppwwwwoobbo",
        "....ooaaaaaaaaaoobo.",
        "....obbbwwwwbbbooo..",
        ".....odbbwwbbddo....",
        ".....ooww..owwo.....",
        ".....oooo..oooo.....",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
    )

    private val MOCHI_SLEEP_A = listOf(
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "...oo......oo.......",
        "..obbooooobbo.......",
        "..obhbbbbbbbbooo....",
        "..obeeebbbeeeobbo...",
        "..owpbbbeebbpwobho..",
        "..owwwwwwwwwwoobbo..",
        "..odaaaaaaaaadobbo..",
        "...odddwwwwddddbo...",
        "....oooooooooooo....",
        "....................",
        "....................",
        "....................",
    )

    private val MOCHI_SLEEP_B = listOf(
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "...oo......oo.......",
        "..obbooooobbo.......",
        "..obhbbbbbbbbooo....",
        "..obeeebbbeeeobbo...",
        "..owpbbbeebbpwobho..",
        "..odaaaaaaaaadobbo..",
        "...odddwwwwddddbo...",
        "....oooooooooooo....",
        "....................",
        "....................",
        "....................",
    )

    private val MOCHI_SHIBA_FRAMES = mapOf(
        PetSpritePose.IDLE_A to MOCHI_IDLE_A,
        PetSpritePose.IDLE_B to MOCHI_IDLE_B,
        PetSpritePose.BLINK to MOCHI_BLINK,
        PetSpritePose.HAPPY to MOCHI_HAPPY,
        PetSpritePose.LIFT_A to MOCHI_LIFT_A,
        PetSpritePose.LIFT_B to MOCHI_LIFT_B,
        PetSpritePose.PR to MOCHI_PR,
        PetSpritePose.SLEEP_A to MOCHI_SLEEP_A,
        PetSpritePose.SLEEP_B to MOCHI_SLEEP_B,
    )

    // ------------------------------------------------------------------------
    // 3. BYTE — Retro CRT Gym Bot (Macintosh/Game Boy bezel + expressive screen)
    // ------------------------------------------------------------------------
    private val BYTE_IDLE_A = listOf(
        "....................",
        ".........aa.........",
        ".........oo.........",
        ".........oo.........",
        "....oooooooooooo....",
        "...ohhhhhhhhhhhho...",
        "...ohssssssssssho...",
        "...ohsaaaaaaaaaho...",
        "...ohsaaasssaaaho...",
        "...ohsaaasssaaaho...",
        "...ohssssssssssho...",
        "...obbbbbbbaabbbo...",
        "...oddddddddddddo...",
        "..oo.oooooooooo.oo..",
        ".ommoobbbbbbbboommo.",
        ".ommoobbbccbbboommo.",
        "..oo.oddddddddo.oo..",
        "......ooo..ooo......",
        "....................",
        "....................",
    )

    private val BYTE_IDLE_B = listOf(
        "....................",
        "....................",
        ".........aa.........",
        ".........oo.........",
        "....oooooooooooo....",
        "...ohhhhhhhhhhhho...",
        "...ohssssssssssho...",
        "...ohsaaaaaaaaaho...",
        "...ohsaaasssaaaho...",
        "...ohsaaasssaaaho...",
        "...ohssssssssssho...",
        "...obbbbbbbaabbbo...",
        "...oddddddddddddo...",
        "..oo.oooooooooo.oo..",
        ".ommoobbbbbbbboommo.",
        ".ommoobbbccbbboommo.",
        "..oo.oddddddddo.oo..",
        "......ooo..ooo......",
        "....................",
        "....................",
    )

    private val BYTE_BLINK = listOf(
        "....................",
        ".........aa.........",
        ".........oo.........",
        ".........oo.........",
        "....oooooooooooo....",
        "...ohhhhhhhhhhhho...",
        "...ohssssssssssho...",
        "...ohssssssssssho...",
        "...ohsaaasssaaaho...",
        "...ohssssssssssho...",
        "...ohssssssssssho...",
        "...obbbbbbbaabbbo...",
        "...oddddddddddddo...",
        "..oo.oooooooooo.oo..",
        ".ommoobbbbbbbboommo.",
        ".ommoobbbccbbboommo.",
        "..oo.oddddddddo.oo..",
        "......ooo..ooo......",
        "....................",
        "....................",
    )

    private val BYTE_HAPPY = listOf(
        ".........aa.........",
        ".........oo.........",
        "....oooooooooooo....",
        "...ohhhhhhhhhhhho...",
        "...ohssssssssssho...",
        "...ohssaasssaasho...",
        "...ohsaaasssaaaho...",
        "...ohsppssssppsho...",
        "...ohssssssssssho...",
        "...obbbbbbbaabbbo...",
        "..oo.oooooooooo.oo..",
        ".ommoobbbbbbbboommo.",
        "..oo.obbbccbbbo.oo..",
        ".....oddddddddo.....",
        "......ooo..ooo......",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
    )

    private val BYTE_LIFT_A = listOf(
        ".aa..............aa.",
        ".aammmmmmmmmmmmmmaa.",
        ".aa..oooooooooo..aa.",
        "..o.ohhhhhhhhhho.o..",
        "..ooohsssssssshooo..",
        "....ohsaaassaaaho...",
        "....ohsaaassaaaho...",
        "....ohssssssssho....",
        "....obbbbbbbbbbo....",
        "....oddddddddddo....",
        ".....obbbbbbbbo.....",
        ".....obbbccbbbo.....",
        ".....oddddddddo.....",
        "......ooo..ooo......",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
    )

    private val BYTE_LIFT_B = listOf(
        "....................",
        ".........aa.........",
        ".aa......oo......aa.",
        ".aammmmmmmmmmmmmmaa.",
        ".aa.oooooooooooo.aa.",
        "..oohhhhhhhhhhhhoo..",
        "...ohssssssssssho...",
        "...ohsaaasssaaaho...",
        "...ohsaaasssaaaho...",
        "...ohssssssssssho...",
        "...obbbbbbbbbbbbo...",
        "...oddddddddddddo...",
        "....obbbbccbbbbo....",
        "....oddddddddddo....",
        ".....ooo....ooo.....",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
    )

    private val BYTE_PR = listOf(
        ".gg......gg......gg.",
        ".ggmmmmmggggmmmmmgg.",
        ".gg..oooooooooo..gg.",
        "..o.ohhhhhhhhhho.o..",
        "..ooohsssssssshooo..",
        "....ohsggsssggsho...",
        "....ohsggsssggsho...",
        "....ohssssssssho....",
        "....obbbbbbbbbbo....",
        "....oddddddddddo....",
        ".....obbbggbbbo.....",
        ".....oddddddddo.....",
        "......aa....aa......",
        "......gg....gg......",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
    )

    private val BYTE_SLEEP_A = listOf(
        "....................",
        "....................",
        "....................",
        "....................",
        ".........oo.........",
        ".........oo.........",
        "....oooooooooooo....",
        "...ohhhhhhhhhhhho...",
        "...ohssssssssssho...",
        "...ohssssssssssho...",
        "...ohsaaasssaaaho...",
        "...ohssssssssssho...",
        "...obbbbbbbbbbbbo...",
        "...oddddddddddddo...",
        "....oooooooooooo....",
        "....obbbbbbbbbbo....",
        "....oddddddddddo....",
        ".....ooo....ooo.....",
        "....................",
        "....................",
    )

    private val BYTE_SLEEP_B = listOf(
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        ".........oo.........",
        "....oooooooooooo....",
        "...ohhhhhhhhhhhho...",
        "...ohssssssssssho...",
        "...ohssssssssssho...",
        "...ohsaaasssaaaho...",
        "...ohssssssssssho...",
        "...obbbbbbbbbbbbo...",
        "...oddddddddddddo...",
        "....oooooooooooo....",
        "....obbbbbbbbbbo....",
        "....oddddddddddo....",
        ".....ooo....ooo.....",
        "....................",
        "....................",
    )

    private val BYTE_BOT_FRAMES = mapOf(
        PetSpritePose.IDLE_A to BYTE_IDLE_A,
        PetSpritePose.IDLE_B to BYTE_IDLE_B,
        PetSpritePose.BLINK to BYTE_BLINK,
        PetSpritePose.HAPPY to BYTE_HAPPY,
        PetSpritePose.LIFT_A to BYTE_LIFT_A,
        PetSpritePose.LIFT_B to BYTE_LIFT_B,
        PetSpritePose.PR to BYTE_PR,
        PetSpritePose.SLEEP_A to BYTE_SLEEP_A,
        PetSpritePose.SLEEP_B to BYTE_SLEEP_B,
    )

    // ------------------------------------------------------------------------
    // 4. SORA — Borderless Side-Profile Kohaku Koi (crisp outline on light & dark!)
    // ------------------------------------------------------------------------
    private val SORA_IDLE_A = listOf(
        "....................",
        "....................",
        "....................",
        "....................",
        ".........ooo........",
        "........ovvvo.......",
        "......ooovvvooo.....",
        ".ooo.obbvvvvbbboo...",
        ".owwobbbvvvvbbbvbo..",
        "..owobbbbbbbbbbebo..",
        "..owobbbbwwwbbbpbo..",
        ".owwobdddwwwddddbo..",
        ".ooo.oodddwddddoo...",
        ".......ooowwooo.....",
        ".........ooo........",
        "....c...........c...",
        "....................",
        "....................",
        "....................",
        "....................",
    )

    private val SORA_IDLE_B = listOf(
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        ".........ooo........",
        ".ooo....ovvvo.......",
        ".owwoo.oovvvooo.....",
        "..owwobbvvvvbbboo...",
        "..owobbbvvvvbbbvbo..",
        ".owwobbbbbbbbbbebo..",
        ".oooobbbbwwwbbbpbo..",
        ".....obddwwwddddbo..",
        "......ooddwddddoo...",
        "........oowwooo.....",
        "....c.....oo....c...",
        "....................",
        "....................",
        "....................",
        "....................",
    )

    private val SORA_BLINK = listOf(
        "....................",
        "....................",
        "....................",
        "....................",
        ".........ooo........",
        "........ovvvo.......",
        "......ooovvvooo.....",
        ".ooo.obbvvvvbbboo...",
        ".owwobbbvvvvbbbvbo..",
        "..owobbbbbbbbboobo..",
        "..owobbbbwwwbbbpbo..",
        ".owwobdddwwwddddbo..",
        ".ooo.oodddwddddoo...",
        ".......ooowwooo.....",
        ".........ooo........",
        "....c...........c...",
        "....................",
        "....................",
        "....................",
        "....................",
    )

    private val SORA_HAPPY = listOf(
        "....................",
        "....................",
        ".........ooo........",
        "........ovvvo.......",
        "......ooovvvooo.....",
        ".ooo.obbvvvvbbboo...",
        ".owwobbbvvvvbbbvbo..",
        "..owobbbbbbbbeeebo..",
        "..owobbbbwwwbbppbo..",
        ".owwobdddwwwddddbo..",
        ".ooo.oodddwddddoo...",
        ".......ooowwooo.....",
        ".........ooo........",
        "...c......c.....c...",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
    )

    private val SORA_LIFT_A = listOf(
        ".aa..............aa.",
        ".aammmmmmmmmmmmmmaa.",
        ".aa..............aa.",
        ".........ooo........",
        "........ovvvo.......",
        "......ooovvvooo.....",
        ".ooo.obbvvvvbbboo...",
        ".owwobbbvvvvbbbvbo..",
        "..owobbbbbbbbbbebo..",
        "..owobbbbwwwbbbpbo..",
        ".owwobdddwwwddddbo..",
        ".ooo.oodddwddddoo...",
        ".......ooowwooo.....",
        "...c.....ooo....c...",
        ".....c........c.....",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
    )

    private val SORA_LIFT_B = listOf(
        "....................",
        ".aa..............aa.",
        ".aammmmmmmmmmmmmmaa.",
        ".aa......ooo.....aa.",
        "........ovvvo.......",
        "......ooovvvooo.....",
        ".ooo.obbvvvvbbboo...",
        ".owwobbbvvvvbbbvbo..",
        "..owobbbbbbbbbbebo..",
        "..owobbbbwwwbbbpbo..",
        ".owwobdddwwwddddbo..",
        ".ooo.oodddwddddoo...",
        ".......ooowwooo.....",
        ".........ooo........",
        "....c.........c.....",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
    )

    private val SORA_PR = listOf(
        "....................",
        "............g.g.g...",
        "............ggggg...",
        ".........ooo........",
        "........ovvvo.......",
        "......ooovvvooo.....",
        ".ooo.obbvvvvbbboo...",
        ".owwobbbvvvvbbbvbo..",
        "..owobbbbbbbbbbgbo..",
        "..owobbbbwwwbbppbo..",
        ".owwobdddwwwddddbo..",
        ".ooo.oodddwddddoo...",
        ".......ooowwooo.....",
        "...g.....ooo....g...",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
    )

    private val SORA_SLEEP_A = listOf(
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        ".........ooo........",
        "........ovvvo.......",
        "......ooovvvooo.....",
        ".ooo.obbvvvvbbboo...",
        ".owwobbbvvvvbbbvbo..",
        "..owobbbbbbbbboobo..",
        "..owobbbbwwwbbbpbo..",
        ".owwobdddwwwddddbo..",
        ".ooo.oodddwddddoo...",
        ".......ooowwooo.....",
        ".........ooo........",
        "....................",
        "....................",
    )

    private val SORA_KOI_FRAMES = mapOf(
        PetSpritePose.IDLE_A to SORA_IDLE_A,
        PetSpritePose.IDLE_B to SORA_IDLE_B,
        PetSpritePose.BLINK to SORA_BLINK,
        PetSpritePose.HAPPY to SORA_HAPPY,
        PetSpritePose.LIFT_A to SORA_LIFT_A,
        PetSpritePose.LIFT_B to SORA_LIFT_B,
        PetSpritePose.PR to SORA_PR,
        PetSpritePose.SLEEP_A to SORA_SLEEP_A,
        PetSpritePose.SLEEP_B to SORA_SLEEP_A,
    )

    // ------------------------------------------------------------------------
    // 5. YUZU — Zen Capybara (folded white gym towel + bright yuzu citrus!)
    // ------------------------------------------------------------------------
    private val YUZU_IDLE_A = listOf(
        "..........cc........",
        "........ogggo.......",
        "........ogggo.......",
        "......oowwwwoo......",
        ".....ooowwwwooo.....",
        "....obboooooobbo....",
        "...obhhbbbbbbhhbo...",
        "...obbbbbbbbbbbbo...",
        "...obeeebbbbeeebo...",
        "...obpbbbbbbbbpbo...",
        "...obbbbbeeebbbbo...",
        "...odbbbbbbbbbddo...",
        "..oobbbbbbbbbbbboo..",
        "..obbbbbbbbbbbbbbo..",
        "..obbbbbbbbbbbbbbo..",
        "..odbbbbbbbbbbbbdo..",
        "...odddbbbbbbdddo...",
        "....ooo......ooo....",
        "....................",
        "....................",
    )

    private val YUZU_IDLE_B = listOf(
        "....................",
        "..........cc........",
        "........ogggo.......",
        "........ogggo.......",
        "......oowwwwoo......",
        ".....ooowwwwooo.....",
        "....obboooooobbo....",
        "...obhhbbbbbbhhbo...",
        "...obbbbbbbbbbbbo...",
        "...obeeebbbbeeebo...",
        "...obpbbbbbbbbpbo...",
        "...obbbbbeeebbbbo...",
        "..oobbbbbbbbbbbboo..",
        "..obbbbbbbbbbbbbbo..",
        "..obbbbbbbbbbbbbbo..",
        "..odbbbbbbbbbbbbdo..",
        "...odddbbbbbbdddo...",
        "....ooo......ooo....",
        "....................",
        "....................",
    )

    private val YUZU_BLINK = listOf(
        "..........cc........",
        "........ogggo.......",
        "........ogggo.......",
        "......oowwwwoo......",
        ".....ooowwwwooo.....",
        "....obboooooobbo....",
        "...obhhbbbbbbhhbo...",
        "...obbbbbbbbbbbbo...",
        "...obdddbbbbdddbo...",
        "...obpbbbbbbbbpbo...",
        "...obbbbbeeebbbbo...",
        "...odbbbbbbbbbddo...",
        "..oobbbbbbbbbbbboo..",
        "..obbbbbbbbbbbbbbo..",
        "..obbbbbbbbbbbbbbo..",
        "..odbbbbbbbbbbbbdo..",
        "...odddbbbbbbdddo...",
        "....ooo......ooo....",
        "....................",
        "....................",
    )

    private val YUZU_HAPPY = listOf(
        "..........cc........",
        "........ogggo.......",
        "........ogggo.......",
        "......oowwwwoo......",
        ".....ooowwwwooo.....",
        "....obboooooobbo....",
        "...obhhbbbbbbhhbo...",
        "...obeebbbbbeeebo...",
        "...obppbbbbbbppbo...",
        "...obbbbbeeebbbbo...",
        "...odbbbbbbbbbddo...",
        "..oobbbbbbbbbbbboo..",
        "..obbbbbbbbbbbbbbo..",
        "..odbbbbbbbbbbbbdo..",
        "...odddbbbbbbdddo...",
        "....ooo......ooo....",
        "....................",
        "....................",
        "....................",
        "....................",
    )

    private val YUZU_LIFT_A = listOf(
        "..........cc........",
        "........ogggo.......",
        "......oowwwwoo......",
        "....obboooooobbo....",
        "...obhhbbbbbbhhbo...",
        "...obeeebbbbeeebo...",
        "...obpbbbbbbbbpbo...",
        "...obbbbbeeebbbbo...",
        ".aaodbbbbbbbbbddoaa.",
        ".aammmmmmmmmmmmmmaa.",
        ".aaobbbbbbbbbbbboaa.",
        "..oobbbbbbbbbbbboo..",
        "..odbbbbbbbbbbbbdo..",
        "...odddbbbbbbdddo...",
        "....ooo......ooo....",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
    )

    private val YUZU_LIFT_B = listOf(
        "....................",
        "..........cc........",
        "........ogggo.......",
        "......oowwwwoo......",
        "....obboooooobbo....",
        "...obhhbbbbbbhhbo...",
        "...obeeebbbbeeebo...",
        "...obpbbbbbbbbpbo...",
        "...obbbbbeeebbbbo...",
        ".aaodbbbbbbbbbddoaa.",
        ".aammmmmmmmmmmmmmaa.",
        ".aaobbbbbbbbbbbboaa.",
        "..odbbbbbbbbbbbbdo..",
        "...odddbbbbbbdddo...",
        "...oooo......oooo...",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
    )

    // Deadpan cool pixel sunglasses slide onto Yuzu on PRs while the yuzu never budges!
    private val YUZU_PR = listOf(
        "..........cc........",
        "........ogggo.......",
        "........ogggo.......",
        "......oowwwwoo......",
        ".....ooowwwwooo.....",
        "....obboooooobbo....",
        "...obhhbbbbbbhhbo...",
        "..osssssosssssssso..",
        "..oswwssoswwssssso..",
        "..osssssosssssssso..",
        "...obbbbbeeebbbbo...",
        "...odbbbbbbbbbddo...",
        "..oobbbbbbbbbbbboo..",
        "..obbbbbbbbbbbbbbo..",
        "..odbbbbbbbbbbbbdo..",
        "...odddbbbbbbdddo...",
        "....ooo......ooo....",
        "....................",
        "....................",
        "....................",
    )

    private val YUZU_SLEEP_A = listOf(
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        ".........cc.........",
        ".......ogggo........",
        ".....oowwwwoo.......",
        "...ooobbbbbboooo....",
        "..obhhbbbbbbbbbbbo..",
        "..obdddbbbbdddbbbbo.",
        "..obpbbbbbbbbbbbbbo.",
        "..odbbbbbbbbbbbbddo.",
        "...oddddddddddddoo..",
        "....oooooooooooo....",
        "....................",
        "....................",
        "....................",
    )

    private val YUZU_CAPY_FRAMES = mapOf(
        PetSpritePose.IDLE_A to YUZU_IDLE_A,
        PetSpritePose.IDLE_B to YUZU_IDLE_B,
        PetSpritePose.BLINK to YUZU_BLINK,
        PetSpritePose.HAPPY to YUZU_HAPPY,
        PetSpritePose.LIFT_A to YUZU_LIFT_A,
        PetSpritePose.LIFT_B to YUZU_LIFT_B,
        PetSpritePose.PR to YUZU_PR,
        PetSpritePose.SLEEP_A to YUZU_SLEEP_A,
        PetSpritePose.SLEEP_B to YUZU_SLEEP_A,
    )
}
