package com.manedev.turfcontrol.render

import kotlin.math.pow

/** Colori del gioco in sRGB (0..255), convertiti in lineare per gli shader. */
internal object Palette {

    /** Indici della palette dei personaggi: 0 neutrali, 1..10 gang, 11 polizia, 12 corpo speciale. */
    const val NEUTRAL_RGB = 0xF2F2F2
    const val POLICE_BODY = 0x1D4ED8
    const val POLICE_HEAD = 0x93C5FD // testa azzurra: divisa riconoscibile, nessuna gang la usa
    const val SPECIAL_BODY = 0x1B2559
    const val SPECIAL_HEAD = 0x0A0A12
    const val PALETTE_SIZE = 13

    const val POLICE_COLOR = 11
    const val SPECIAL_COLOR = 12
    const val MONEY_GREEN = 0x2FBF5B
    const val LAMP_RED = 0xFF2D2D
    const val LAMP_BLUE = 0x2D6BFF

    /** Facciate Art Déco nella luce del tramonto, come nelle illustrazioni. */
    val buildings = intArrayOf(0xF0A0C4, 0x86CFC6, 0xF9BE80, 0xB99BE8, 0x93B8EC, 0xF6DDA8)

    const val ASPHALT = 0x544A66
    const val SIDEWALK = 0xCDBBCB
    const val SAND = 0xF1DDB0
    const val OCEAN = 0x2BB5C9
    const val SKY = 0xFF9A7A
    const val SUN = 0xFFDDBB

    // Oggetti di scena: tinte pastello smorzate, in armonia con gli edifici.
    val carPaints = intArrayOf(0xE58AB8, 0x8FD0C8, 0xF4C95F, 0x8FB0E8, 0xF4F1EC, 0xEE9468)
    const val GLASS = 0x3A4A5C
    const val TIRE = 0x2B2B2E
    const val HEADLIGHT = 0xFFF4D6
    const val TAILLIGHT = 0xC4545A
    const val PALM_TRUNK = 0x9C7B5B
    const val PALM_LEAF = 0x4C9A48
    const val PALM_LEAF_LIGHT = 0x6DB552
    const val COCONUT = 0x6B4A2E
    const val LOUNGER_FRAME = 0xF4F1EC
    val loungerCushions = intArrayOf(0x8FC1D4, 0xE9B7C4, 0xF2D7A0)

    fun linear(rgb: Int): FloatArray = floatArrayOf(
        toLinear((rgb shr 16) and 0xFF),
        toLinear((rgb shr 8) and 0xFF),
        toLinear(rgb and 0xFF),
    )

    /** Palette lineari RGBA (corpo, testa) per i personaggi, con le gang della partita. */
    fun teamPalettesLinearRgba(gangs: List<Gang>): Pair<FloatArray, FloatArray> {
        val body = IntArray(PALETTE_SIZE) { NEUTRAL_RGB }
        val head = IntArray(PALETTE_SIZE) { NEUTRAL_RGB }
        gangs.take(PALETTE_SIZE - 3).forEachIndexed { p, g -> body[p + 1] = g.body; head[p + 1] = g.head }
        body[POLICE_COLOR] = POLICE_BODY
        head[POLICE_COLOR] = POLICE_HEAD
        body[SPECIAL_COLOR] = SPECIAL_BODY
        head[SPECIAL_COLOR] = SPECIAL_HEAD
        fun rgba(colors: IntArray) = FloatArray(colors.size * 4).also { out ->
            colors.forEachIndexed { i, c ->
                val l = linear(c)
                out[i * 4] = l[0]; out[i * 4 + 1] = l[1]; out[i * 4 + 2] = l[2]; out[i * 4 + 3] = 1f
            }
        }
        return rgba(body) to rgba(head)
    }

    private fun toLinear(c: Int): Float {
        val s = c / 255f
        return if (s <= 0.04045f) s / 12.92f else ((s + 0.055f) / 1.055f).pow(2.4f)
    }
}
