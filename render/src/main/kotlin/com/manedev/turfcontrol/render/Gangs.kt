package com.manedev.turfcontrol.render

/**
 * Una gang: nome e colori (sRGB 0xRRGGBB). Le descrizioni, tradotte, sono nelle risorse
 * dell'app (string-array gang_descriptions, nell'ordine degli id).
 *
 * @property body colore principale, sul corpo dei personaggi.
 * @property head colore secondario, sulla testa (berretto/bandana).
 */
data class Gang(
    val id: Int,
    val name: String,
    val body: Int,
    val head: Int,
)

/**
 * Le 10 gang di Turf Control. In ogni partita ci sono tutte: la gang scelta dal giocatore
 * (indice 0) più le altre 9 in ordine casuale.
 *
 * Note sui colori: per Bayshore Cartel, Harbor Sharks e Iron Pelicans corpo e testa sono
 * invertiti rispetto alla descrizione, perché il bianco è riservato agli NPC neutrali, il blu
 * acceso alla polizia e il nero si vedrebbe poco sull'asfalto.
 */
object Gangs {
    val all: List<Gang> = listOf(
        Gang(0, "Neon Vipers", body = 0xE0218A, head = 0x22D3EE),
        Gang(1, "Palm Street Kings", body = 0x7E3FBF, head = 0xE8B923),
        Gang(2, "Glade Runners", body = 0x5B6B2F, head = 0x7A5C3A),
        Gang(3, "Bayshore Cartel", body = 0x2BB8B0, head = 0xF4F4F4),
        Gang(4, "Sunset Syndicate", body = 0xFF8A2A, head = 0xFF6FA8),
        Gang(5, "Iron Pelicans", body = 0xA31F1F, head = 0x1A1A1A),
        Gang(6, "Bayside Boyz", body = 0x7CFF3A, head = 0x4FC21E),
        Gang(7, "Harbor Sharks", body = 0x8A9099, head = 0x1F2F5A),
        Gang(8, "Heatwave Crew", body = 0xFF2E2E, head = 0xFFD60A),
        Gang(9, "Keyline Cobras", body = 0xD9B860, head = 0x1A1A1A),
    )

    fun byId(id: Int): Gang = all.getOrElse(id) { all[0] }

    /**
     * Gang per i giocatori di una partita: indice 0 = la gang del giocatore umano,
     * poi i rivali estratti a caso tra le restanti.
     */
    fun forMatch(playerGang: Int, players: Int, random: kotlin.random.Random = kotlin.random.Random): List<Gang> {
        val me = byId(playerGang)
        val rivals = all.filter { it.id != me.id }.shuffled(random).take(players - 1)
        return listOf(me) + rivals
    }
}
