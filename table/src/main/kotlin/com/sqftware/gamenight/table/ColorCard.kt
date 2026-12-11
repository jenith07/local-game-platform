package com.sqftware.gamenight.table

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The cards on a table: [PLAYING] cards, as its host likes them to look, or [ColorCard]s or [PrintedCard]s as one deck of them is printed. */
enum class Deck(
    /** Whether a card has nothing in its corners, so that another beside it must not lie on it. */
    val isAllFace: Boolean = false,
) {
    PLAYING,

    /** Each in a color, with an oval on it. */
    OVAL,

    /** White, with a band of color across the top and the foot. */
    BANDED,

    /** In a frame, as posters were in the 1920s. */
    DECO(isAllFace = true),

    /** Painted, with whoever sits for it down to the waist. */
    COURT(isAllFace = true),

    /** Which side someone is secretly on. */
    LOYALTY(isAllFace = true),

    /** How a secret mission goes. */
    MISSION(isAllFace = true),

    /** Not cards but what lies among them: the missions there are, and the tokens that people are chosen and vote with. */
    TABLEAU(isAllFace = true),
}

enum class CardColor {
    RED,
    YELLOW,
    GREEN,
    BLUE,
    ;

    /** As a player says it. */
    val word = capitalized(name)
}

/** What a [ColorCard] is, as a player [says] it. One that [counts] has a number after that. A hand is sorted in this order. */
enum class CardSign(val says: String, val counts: Boolean = false) {
    NUMBER("", counts = true),
    LUCKY("lucky ", counts = true),
    UNLUCKY("unlucky ", counts = true),
    PLUS("+", counts = true),
    TIMES("×", counts = true),
    MINUS("−", counts = true),
    DIVIDE("÷", counts = true),
    SKIP("skip"),
    REVERSE("reverse"),
    WILD("wild"),
    WILD_DRAW("wild +", counts = true),
    FREEZE("freeze"),
    FLIP("flip ", counts = true),
    HEART("second chance"),
    ONE_MORE("just one more"),
    SWAP("swap"),
    STEAL("steal"),
    DISCARD("discard"),
}

/** A card of a deck made for one game, with no suits or ranks: a [sign], and a [number] where that counts, in a [color] or in none. */
@Serializable
@SerialName("colorcard")
data class ColorCard(val sign: CardSign, val number: Int = 0, val color: CardColor? = null) : Piece {
    init {
        require(if (sign.counts) number in numbers else number == 0) { "No card is $sign $number" }
    }

    /** As a player says it: "red 7", "wild", "+4". */
    override fun toString() = listOfNotNull(color?.word?.lowercase(), if (sign.counts) "${sign.says}$number" else sign.says).joinToString(" ")

    companion object {
        val numbers = 0..20
    }
}
