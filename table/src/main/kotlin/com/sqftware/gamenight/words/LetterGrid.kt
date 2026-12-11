package com.sqftware.gamenight.words

import com.sqftware.gamenight.table.LetterDie
import com.sqftware.gamenight.table.Piece
import kotlin.math.abs

/** Letter dice in a square tray, row by row, where words go from one die to another that it touches, even at a corner, and never to the same one twice. */
class LetterGrid(dice: List<Piece?>) {
    private val letters = dice.map { (it as? LetterDie)?.letters.orEmpty() }

    val size: Int = dice.size

    fun spelled(path: List<Int>): String = path.joinToString("") { letters[it] }

    /** A way to spell [word], if there is any, that goes on from the dice [so] far. */
    fun path(word: String, so: List<Int> = emptyList()): List<Int>? = if (word.isEmpty()) so else letters.indices.firstNotNullOfOrNull { die ->
        val isNext = letters[die].isNotEmpty() && word.startsWith(letters[die]) && die !in so && (so.isEmpty() || touch(so.last(), die))

        if (isNext) path(word.removePrefix(letters[die]), so + die) else null
    }

    /** Where [path] goes once [die] is touched: on to it, back to it, back from it if it was the last, or all anew. */
    fun touched(path: List<Int>, die: Int): List<Int> = when {
        path.lastOrNull() == die -> path.dropLast(1)
        die in path -> path.take(path.indexOf(die) + 1)
        path.isNotEmpty() && touch(path.last(), die) -> path + die
        else -> listOf(die)
    }

    fun touch(one: Int, other: Int) = abs(one % SIDE - other % SIDE) <= 1 && abs(one / SIDE - other / SIDE) <= 1

    companion object {
        const val SIDE = 4
    }
}
