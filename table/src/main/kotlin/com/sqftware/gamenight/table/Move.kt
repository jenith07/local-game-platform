package com.sqftware.gamenight.table

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * What a player does at the table, said the same way in every game, so that one table screen can offer any game's
 * moves. It is the player's gesture: the rules may move more pieces as a result, as Shithead deals a hand back up to three.
 */
@Serializable
sealed interface Move {
    /** Whether a seat offered this may make [move]. */
    fun covers(move: Move): Boolean = this == move

    /**
     * Turns a piece from the top of [from] onto [to], or where the two are the same pile, turns it over where it lies. It
     * names no piece, since nobody sees the top of a face-down pile. [word] is as for [Take].
     */
    @Serializable
    @SerialName("flip")
    data class Flip(val from: PileId, val to: PileId, val word: String? = null) : Move

    /**
     * [positions] count from the bottom, and rise, so that each choice of pieces is one move and not one for every order it
     * could be named in. Where any few of many pieces may be played, the choices are too many to list: one play with a [most]
     * is offered instead, and made with only the positions chosen, at most so many. [word] is as for [Take].
     */
    @Serializable
    @SerialName("play")
    data class Play(val from: PileId, val positions: List<Int>, val to: PileId, val most: Int? = null, val word: String? = null) : Move {
        init {
            require(positions.zipWithNext().all { (lower, higher) -> lower < higher }) { "$positions do not rise" }
        }

        override fun covers(move: Move): Boolean = when {
            most == null -> this == move
            else -> move is Play && copy(positions = move.positions) == move && move.positions.size in 1..most && positions.containsAll(move.positions)
        }
    }

    /** Puts the piece at [position] in [from] where the one at [other] in [with] lies, and that one where it lay. */
    @Serializable
    @SerialName("swap")
    data class Swap(val from: PileId, val position: Int, val with: PileId, val other: Int) : Move

    /** Moves all of [from]. [word] is what a table's button for it reads where the game calls it something else, as a slap. */
    @Serializable
    @SerialName("take")
    data class Take(val from: PileId, val to: PileId, val word: String? = null) : Move

    /**
     * Says [word], for what no piece does: a bid, the suit named trump, a pass, the call to deal the next hand. A table
     * offers each as a button that reads [word], in the order the game gives them. A touch on any of the piles [at] says it too.
     * Those that make a [bid] are too many for that: a table offers them as one, by a count and what it is of to choose, from the
     * first of them. One that names a [color] is a button of that color, and one whose word is a letter is a key of a keyboard.
     */
    @Serializable
    @SerialName("say")
    data class Say(val word: String, val at: List<PileId> = emptyList(), val bid: Bid? = null, val color: CardColor? = null) : Move

    /** Rolls the dice of [pile] but for those [kept], whose positions rise. It is offered with every one that may be, and made with any of them. */
    @Serializable
    @SerialName("roll")
    data class Roll(val pile: PileId, val kept: List<Int> = emptyList()) : Move {
        init {
            require(kept.zipWithNext().all { (lower, higher) -> lower < higher }) { "$kept do not rise" }
        }

        override fun covers(move: Move): Boolean = move is Roll && pile == move.pile && kept.containsAll(move.kept)
    }

    /** Writes [points] on the [line] of the table's [Sheet] with that label, in its seat's column. */
    @Serializable
    @SerialName("score")
    data class Score(val line: String, val points: Int) : Move

    /** Points at a [seat], which is touched for it: at its name, or at any of its piles. */
    @Serializable
    @SerialName("point")
    data class Point(val seat: Seat) : Move

    /**
     * Writes [text] that its player thinks up: capital letters, or if [spaced] words of them, [least] to [most] long with the spaces. It is offered
     * with none, or with some to start from, and made with any such text. Where that only fills in what is there, each `_` of the [blanks] is
     * for one letter of it. [word] is what a table's button for it reads.
     */
    @Serializable
    @SerialName("write")
    data class Write(val word: String, val least: Int, val most: Int, val spaced: Boolean = false, val blanks: String = "", val text: String = "") : Move {
        init {
            require(least in 1..most && maxOf(most, text.length, blanks.length) <= LONGEST) { "Nobody can write $this" }
        }

        override fun covers(move: Move): Boolean = move is Write && copy(text = move.text) == move && move.text.length in least..most &&
            Regex(if (spaced) "[A-Z]+( [A-Z]+)*" else "[A-Z]+").matches(move.text)

        /** How it reads so far, with a `_` wherever there is more to come. */
        val line: String get() = if (blanks.isEmpty()) "${text}_".take(most) else text.fold(blanks) { line, letter -> line.replaceFirst('_', letter) }

        companion object {
            val LETTERS = 'A'..'Z'
            const val LONGEST = 100
        }
    }
}

/** That at least [count] dice show [face], or that so many tricks will be taken with [suit] as trump, or with none. */
@Serializable
data class Bid(val count: Int, val face: Int? = null, val suit: Suit? = null) {
    init {
        require(count > 0 && (face == null || suit == null && face in Die.faces)) { "Nobody bids $this" }
    }

    /** Whether only their counts differ. */
    fun isLike(other: Bid): Boolean = copy(count = other.count) == other
}
