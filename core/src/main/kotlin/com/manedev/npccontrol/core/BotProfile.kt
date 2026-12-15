package com.manedev.npccontrol.core

enum class Difficulty { EASY, NORMAL, HARD }

/**
 * Comportamento e vantaggi dei bot per un livello di difficoltà.
 *
 * @property speedBoost moltiplica la velocità dei leader bot (oltre a [BotController.BASE_SPEED_FACTOR]).
 * @property eatBoost moltiplica la distanza a cui le folle dei bot catturano e rubano e la
 *   frequenza dei loro furti. 1 = stesse regole del giocatore.
 * @property chaseRadius distanza massima a cui un bot insegue una folla più piccola.
 * @property fleeRadius distanza entro cui un bot scappa da una minaccia.
 * @property threatRatio una folla è una minaccia se è più grande di questo fattore.
 * @property replanSeconds ogni quanto il bot ricalcola il bersaglio.
 * @property neutralSamples neutrali esaminati per trovare il più vicino.
 */
data class BotProfile(
    val speedBoost: Float,
    val eatBoost: Float,
    val chaseRadius: Float,
    val fleeRadius: Float,
    val threatRatio: Float,
    val replanSeconds: Float,
    val neutralSamples: Int,
) {
    init {
        require(speedBoost > 0f && eatBoost > 0f) { "i boost devono essere > 0" }
        require(replanSeconds > 0f) { "replanSeconds deve essere > 0" }
    }

    companion object {
        /** I valori della prima versione: bot prudenti e lenti. */
        val EASY = BotProfile(
            speedBoost = 1f, eatBoost = 1f, chaseRadius = 22f, fleeRadius = 14f,
            threatRatio = 1.15f, replanSeconds = 0.4f, neutralSamples = 48,
        )

        val NORMAL = BotProfile(
            speedBoost = 1.2f, eatBoost = 1.2f, chaseRadius = 26.4f, fleeRadius = 11.2f,
            threatRatio = 1.38f, replanSeconds = 0.33f, neutralSamples = 58,
        )

        /**
         * La velocità resta sotto quella dei seguaci (followerSpeed), altrimenti le folle dei
         * bot si sfilaccerebbero; il vantaggio in più sta nel mangiare e nel cacciare.
         */
        val HARD = BotProfile(
            speedBoost = 1.3f, eatBoost = 1.45f, chaseRadius = 32f, fleeRadius = 9f,
            threatRatio = 1.65f, replanSeconds = 0.27f, neutralSamples = 70,
        )

        fun of(difficulty: Difficulty): BotProfile = when (difficulty) {
            Difficulty.EASY -> EASY
            Difficulty.NORMAL -> NORMAL
            Difficulty.HARD -> HARD
        }
    }
}
