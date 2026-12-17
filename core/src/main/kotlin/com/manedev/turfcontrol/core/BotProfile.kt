package com.manedev.turfcontrol.core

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
 * @property policeSize agenti del Poliziotto (fissi) a questo livello: 25/50/100 aumentati del 25%.
 */
data class BotProfile(
    val speedBoost: Float,
    val eatBoost: Float,
    val chaseRadius: Float,
    val fleeRadius: Float,
    val threatRatio: Float,
    val replanSeconds: Float,
    val neutralSamples: Int,
    val policeSize: Int,
) {
    init {
        require(speedBoost > 0f && eatBoost > 0f) { "i boost devono essere > 0" }
        require(replanSeconds > 0f) { "replanSeconds deve essere > 0" }
    }

    /**
     * Profilo con la forza dei bot moltiplicata per [factor] (adattamento automatico): cambiano
     * la velocità e la capacità di assorbire membri. La velocità resta sotto [MAX_SPEED_BOOST].
     */
    fun adapted(factor: Float): BotProfile {
        require(factor > 0f) { "factor deve essere > 0" }
        if (factor == 1f) return this
        return copy(
            speedBoost = (speedBoost * factor).coerceAtMost(maxOf(speedBoost, MAX_SPEED_BOOST)),
            eatBoost = eatBoost * factor,
        )
    }

    companion object {
        /**
         * Limite della velocità dei leader bot: oltre, i seguaci (followerSpeed 9) non stanno
         * più dietro al leader (7.2 × 0.92 × 1.29 ≈ 8.5) e la folla si sfilaccia.
         */
        const val MAX_SPEED_BOOST = 1.29f

        // Tutti i livelli hanno il vantaggio dei bot ridotto del 10% rispetto alla taratura
        // iniziale: velocità, cattura e inseguimento ×0.9, fuga ×1.1, soglia di minaccia ÷1.1.

        /** Bot prudenti e un po' più lenti del giocatore. */
        val EASY = BotProfile(
            speedBoost = 0.9f, eatBoost = 0.9f, chaseRadius = 19.8f, fleeRadius = 15.4f,
            threatRatio = 1.045f, replanSeconds = 0.4f, neutralSamples = 48, policeSize = 31,
        )

        val NORMAL = BotProfile(
            speedBoost = 1.08f, eatBoost = 1.08f, chaseRadius = 23.76f, fleeRadius = 12.32f,
            threatRatio = 1.255f, replanSeconds = 0.33f, neutralSamples = 58, policeSize = 63,
        )

        /**
         * La velocità resta sotto quella dei seguaci (followerSpeed), altrimenti le folle dei
         * bot si sfilaccerebbero; il vantaggio in più sta nel mangiare e nel cacciare.
         */
        val HARD = BotProfile(
            speedBoost = 1.17f, eatBoost = 1.305f, chaseRadius = 28.8f, fleeRadius = 9.9f,
            threatRatio = 1.5f, replanSeconds = 0.27f, neutralSamples = 70, policeSize = 125,
        )

        fun of(difficulty: Difficulty): BotProfile = when (difficulty) {
            Difficulty.EASY -> EASY
            Difficulty.NORMAL -> NORMAL
            Difficulty.HARD -> HARD
        }
    }
}
