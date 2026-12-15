package com.manedev.turfcontrol.core

enum class ForceKind {
    /** Polizia ordinaria: sempre presente, insegue i giocatori con reputazione negativa. */
    REGULAR,

    /**
     * Corpo speciale: compare quando un giocatore scende sotto la soglia di reputazione, insegue
     * solo quei giocatori, cattura il 25% meglio e si ritira quando nessuno è più sotto soglia.
     */
    SPECIAL,
}

/**
 * Un corpo di polizia: un blocco fisso di entità (il primo è il capo, che non muore mai).
 *
 * @property ownerCode valore di owner degli agenti attivi.
 * @property downCode valore di owner degli agenti abbattuti o del corpo non schierato.
 * @property reachFactor raggio d'arresto rispetto al raggio di cattura dei bot.
 */
class PoliceForce internal constructor(
    val kind: ForceKind,
    val ownerCode: Int,
    val downCode: Int,
    val start: Int,
    val size: Int,
    val reachFactor: Float,
    /** Moltiplicatore della frequenza degli arresti. */
    val rateFactor: Float,
    private val specialThreshold: Float,
) {
    val leader: Int get() = start
    val end: Int get() = start + size

    /** true se il corpo è schierato (la polizia ordinaria lo è sempre). */
    var active: Boolean = kind == ForceKind.REGULAR
        internal set

    /** Agenti abbattuti in attesa di ricomparire. */
    var downCount: Int = 0
        internal set

    /** Agenti attivi (capo compreso); 0 se il corpo non è schierato. */
    val activeAgents: Int get() = if (active) size - downCount else 0

    internal var respawnAccumulator = 0f
    internal var controller: PoliceController? = null

    /** true se questo corpo dà la caccia a un giocatore con reputazione [reputation]. */
    fun targets(reputation: Float): Boolean = when (kind) {
        ForceKind.REGULAR -> reputation < 0f
        ForceKind.SPECIAL -> reputation <= specialThreshold
    }
}
