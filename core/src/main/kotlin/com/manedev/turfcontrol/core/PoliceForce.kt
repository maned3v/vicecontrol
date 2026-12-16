package com.manedev.turfcontrol.core

enum class ForceKind {
    /** Polizia ordinaria: sempre presente, insegue i giocatori con reputazione negativa. */
    REGULAR,

    /**
     * Corpo speciale: evento straordinario. Con almeno 3 gang in gioco, compare quando una gang ha
     * più seguaci di tutte le altre insieme (imbattibile per le altre gang), insegue solo quella
     * gang, arresta il 25% in più e si ritira quando la gang scende sotto l'85% della somma delle
     * altre o quando restano solo 2 gang.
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

    /** Gang dominante cercata dal corpo speciale (-1 se nessuna). */
    var wantedPlayer: Int = -1
        internal set

    /**
     * Gang che questo corpo deve ignorare perché già inseguita da un altro corpo (la polizia
     * ordinaria lascia al corpo speciale la gang dominante); -1 se nessuna.
     */
    var excludedPlayer: Int = -1
        internal set

    /** Arresti "maturati" per ciascuna gang a contatto (vedi arresti proporzionali). */
    internal val arrestAccumulator = HashMap<Int, Float>()

    /**
     * true se questo corpo dà la caccia al giocatore [player] con reputazione [reputation]:
     * la polizia ordinaria cerca chi ha reputazione negativa, il corpo speciale solo la gang
     * dominante.
     */
    fun targets(player: Int, reputation: Float): Boolean = when (kind) {
        ForceKind.REGULAR -> reputation < 0f && player != excludedPlayer
        ForceKind.SPECIAL -> player == wantedPlayer
    }
}
