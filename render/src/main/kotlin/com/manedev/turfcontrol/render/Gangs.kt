package com.manedev.turfcontrol.render

/**
 * Una gang: nome, colori (sRGB 0xRRGGBB) e descrizione.
 *
 * @property body colore principale, sul corpo dei personaggi.
 * @property head colore secondario, sulla testa (berretto/bandana).
 */
data class Gang(
    val id: Int,
    val name: String,
    val body: Int,
    val head: Int,
    val description: String,
)

/**
 * Le 10 gang di Turf Control. In ogni partita ci sono 8 folle: la gang scelta dal giocatore
 * più 7 rivali estratte a caso tra le altre.
 *
 * Note sui colori: per Bayshore Cartel, Harbor Sharks e Iron Pelicans corpo e testa sono
 * invertiti rispetto alla descrizione, perché il bianco è riservato agli NPC neutrali, il blu
 * acceso alla polizia e il nero si vedrebbe poco sull'asfalto.
 */
object Gangs {
    val all: List<Gang> = listOf(
        Gang(0, "Neon Vipers", body = 0xE0218A, head = 0x22D3EE,
            description = "Locali notturni e corse clandestine sul lungomare."),
        Gang(1, "Palm Street Kings", body = 0x7E3FBF, head = 0xE8B923,
            description = "Banda di strada dei quartieri residenziali con le palme."),
        Gang(2, "Glade Runners", body = 0x5B6B2F, head = 0x7A5C3A,
            description = "Contrabbandieri delle paludi, grezzi e aggressivi."),
        Gang(3, "Bayshore Cartel", body = 0x2BB8B0, head = 0xF4F4F4,
            description = "Trafficanti del porto e dei motoscafi veloci."),
        Gang(4, "Sunset Syndicate", body = 0xFF8A2A, head = 0xFF6FA8,
            description = "Criminali eleganti che controllano hotel e casinò."),
        Gang(5, "Iron Pelicans", body = 0xA31F1F, head = 0x1A1A1A,
            description = "Club di motociclisti delle strade costiere e dei ponti."),
        Gang(6, "Bayside Boyz", body = 0x7CFF3A, head = 0x4FC21E,
            description = "Banda giovanile di periferia: graffiti, cross e caos."),
        Gang(7, "Harbor Sharks", body = 0x8A9099, head = 0x1F2F5A,
            description = "Racket dei moli e dei container."),
        Gang(8, "Heatwave Crew", body = 0xFF2E2E, head = 0xFFD60A,
            description = "Banda imprevedibile di muscle car e assalti veloci."),
        Gang(9, "Keyline Cobras", body = 0xD9B860, head = 0x1A1A1A,
            description = "Fuorilegge delle isole e dei ponti sull'oceano."),
    )

    fun byId(id: Int): Gang = all.getOrElse(id) { all[0] }

    /**
     * Gang per gli 8 giocatori di una partita: indice 0 = la gang del giocatore umano,
     * poi 7 rivali estratte a caso tra le restanti.
     */
    fun forMatch(playerGang: Int, players: Int, random: kotlin.random.Random = kotlin.random.Random): List<Gang> {
        val me = byId(playerGang)
        val rivals = all.filter { it.id != me.id }.shuffled(random).take(players - 1)
        return listOf(me) + rivals
    }
}
