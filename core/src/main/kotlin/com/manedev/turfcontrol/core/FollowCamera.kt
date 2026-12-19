package com.manedev.turfcontrol.core

import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Telecamera dall'alto che segue il giocatore. Tiene posizione e mira usate dal renderer e
 * proietta gli stessi punti del mondo sullo schermo, così l'interfaccia può agganciarsi ai personaggi.
 */
class FollowCamera {
    var x = 0f
        private set
    var z = 0f
        private set

    /** Più la folla cresce, più la telecamera si allontana. */
    var zoom = 1f
        private set

    val eyeY: Float get() = HEIGHT * zoom
    val eyeZ: Float get() = z + BACK * zoom

    /** Il punto di mira è un po' davanti al giocatore: la folla appare sotto l'HUD in alto. */
    val targetZ: Float get() = z - AHEAD * zoom

    fun follow(px: Float, pz: Float, crowd: Int, dt: Float) {
        val k = min(1f, dt * 5f)
        x += (px - x) * k
        z += (pz - z) * k
        zoom = 1f + sqrt(crowd.toFloat()) * 0.04f
    }

    /**
     * Proietta un punto del mondo: scrive in [out] (a partire da [at]) x e y normalizzate, da 0 in
     * alto a sinistra a 1 in basso a destra. Restituisce false se il punto è dietro la telecamera.
     */
    fun project(wx: Float, wy: Float, wz: Float, aspect: Float, out: FloatArray, at: Int = 0): Boolean {
        val len = sqrt(eyeY * eyeY + (eyeZ - targetZ) * (eyeZ - targetZ))
        val fy = -eyeY / len
        val fz = (targetZ - eyeZ) / len
        val dx = wx - x
        val dy = wy - eyeY
        val dz = wz - eyeZ
        val depth = dy * fy + dz * fz
        if (depth <= NEAR) return false
        val half = depth * HALF_FOV_TAN
        out[at] = 0.5f + dx / (half * aspect) / 2f
        out[at + 1] = 0.5f - (dz * fy - dy * fz) / half / 2f
        return true
    }

    companion object {
        /** Campo visivo verticale, in gradi. */
        const val FOV_DEGREES = 45.0
        const val NEAR = 1f
        private const val HEIGHT = 22f
        private const val BACK = 17f
        private const val AHEAD = 4f
        private val HALF_FOV_TAN = tan(Math.toRadians(FOV_DEGREES / 2)).toFloat()
    }
}
