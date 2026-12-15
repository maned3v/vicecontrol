package com.manedev.npccontrol.render

import kotlin.math.pow

/** Colori del gioco in sRGB (0..255), convertiti in lineare per gli shader. */
internal object Palette {

    /** Indice 0 = NPC neutrali, 1..8 = giocatori. Palette neon anni '80. */
    val crowd = intArrayOf(
        0xF2F2F2, // neutrale
        0xFF3EA5, // rosa neon (giocatore)
        0x22D3EE, // ciano
        0xFF8A1F, // arancio
        0x9B5CFF, // viola
        0x7CF03A, // lime
        0xFFD60A, // giallo
        0xFF3B30, // rosso
        0x2F6BFF, // blu
        0xFFFFFF, // riserva
    )

    /** Facciate Art Déco pastello. */
    val buildings = intArrayOf(0xF7C6D9, 0xBDEBE3, 0xFFE3B3, 0xD9C8F5, 0xC8E6F7, 0xFAF3DD)

    const val ASPHALT = 0x5A5566
    const val SIDEWALK = 0xD8D2CC
    const val SAND = 0xF1DDB0
    const val OCEAN = 0x2BB5C9
    const val SKY = 0xFFC9B0
    const val SUN = 0xFFE9D6

    // Oggetti di scena: tinte pastello smorzate, in armonia con gli edifici.
    val carPaints = intArrayOf(0xE9C6C6, 0xBFDCD4, 0xF2E3C2, 0xB9CBE4, 0xF4F1EC, 0xE7B49A)
    const val GLASS = 0x3A4A5C
    const val TIRE = 0x2B2B2E
    const val HEADLIGHT = 0xFFF4D6
    const val TAILLIGHT = 0xC4545A
    const val PALM_TRUNK = 0x9C7B5B
    const val PALM_LEAF = 0x5E9C5A
    const val PALM_LEAF_LIGHT = 0x76B06A
    const val COCONUT = 0x6B4A2E
    const val LOUNGER_FRAME = 0xF4F1EC
    val loungerCushions = intArrayOf(0x8FC1D4, 0xE9B7C4, 0xF2D7A0)

    fun linear(rgb: Int): FloatArray = floatArrayOf(
        toLinear((rgb shr 16) and 0xFF),
        toLinear((rgb shr 8) and 0xFF),
        toLinear(rgb and 0xFF),
    )

    fun crowdPaletteLinearRgba(): FloatArray {
        val out = FloatArray(crowd.size * 4)
        crowd.forEachIndexed { i, c ->
            val l = linear(c)
            out[i * 4] = l[0]; out[i * 4 + 1] = l[1]; out[i * 4 + 2] = l[2]; out[i * 4 + 3] = 1f
        }
        return out
    }

    private fun toLinear(c: Int): Float {
        val s = c / 255f
        return if (s <= 0.04045f) s / 12.92f else ((s + 0.055f) / 1.055f).pow(2.4f)
    }
}
