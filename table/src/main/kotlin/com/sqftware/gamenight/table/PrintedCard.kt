package com.sqftware.gamenight.table

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A card that is all picture. */
@Serializable
@SerialName("print")
data class PrintedCard(val print: Print) : Piece {
    override fun toString() = print.word
}

/** Every picture on a card, in the order that those of a [deck] are on its sheet, which ends with its back. */
enum class Print(val deck: Deck, word: String? = null) {
    DUKE(Deck.COURT),
    ASSASSIN(Deck.COURT),
    CAPTAIN(Deck.COURT),
    AMBASSADOR(Deck.COURT),
    CONTESSA(Deck.COURT),

    SPY_A(Deck.LOYALTY, "Spy"),
    SPY_B(Deck.LOYALTY, "Spy"),
    SPY_C(Deck.LOYALTY, "Spy"),
    SPY_D(Deck.LOYALTY, "Spy"),
    LOYAL_A(Deck.LOYALTY, "Resistance"),
    LOYAL_B(Deck.LOYALTY, "Resistance"),
    LOYAL_C(Deck.LOYALTY, "Resistance"),
    LOYAL_D(Deck.LOYALTY, "Resistance"),
    LOYAL_E(Deck.LOYALTY, "Resistance"),
    LOYAL_F(Deck.LOYALTY, "Resistance"),

    SUCCESS(Deck.MISSION),
    FAIL(Deck.MISSION),

    MISSION_2(Deck.TABLEAU, "Mission for 2"),
    MISSION_3(Deck.TABLEAU, "Mission for 3"),
    MISSION_4(Deck.TABLEAU, "Mission for 4"),
    MISSION_5(Deck.TABLEAU, "Mission for 5"),
    MISSION_4_TWICE(Deck.TABLEAU, "Mission for 4, two fails required"),
    MISSION_5_TWICE(Deck.TABLEAU, "Mission for 5, two fails required"),
    SUCCEEDED(Deck.TABLEAU),
    FAILED(Deck.TABLEAU),
    LEADER(Deck.TABLEAU),
    TEAM(Deck.TABLEAU),
    APPROVE(Deck.TABLEAU),
    REJECT(Deck.TABLEAU),
    ;

    /** As a player says it. */
    val word = word ?: capitalized(name)

    companion object {
        /** Those of each deck that has any. */
        val sheets: Map<Deck, List<Print>> = entries.groupBy { it.deck }
    }
}
