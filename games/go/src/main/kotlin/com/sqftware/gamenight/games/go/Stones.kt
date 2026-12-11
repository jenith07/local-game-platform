package com.sqftware.gamenight.games.go

import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.Square
import com.sqftware.gamenight.table.SquareBoard
import kotlin.random.Random

/** Whose stone is at each crossing that has one. */
internal typealias Stones = Map<Square, Seat>

internal val Square.beside: List<Square> get() = listOf(toward(1, 0), toward(-1, 0), toward(0, 1), toward(0, -1))

/** This and all that can be reached from it, by way of others that are [inIt]. */
internal fun Square.region(inIt: (Square) -> Boolean): Set<Square> {
    val found = linkedSetOf(this)
    val next = ArrayDeque(found)

    while (next.isNotEmpty()) next.removeFirst().beside.filterTo(next) { inIt(it) && found.add(it) }

    return found
}

internal fun Stones.group(from: Square): Set<Square> = from.region { this[it] == this[from] }

/** The empty crossings beside a [group] on [board]. */
internal fun Stones.liberties(group: Set<Square>, board: SquareBoard): Set<Square> = group.flatMap { it.beside }.filterTo(mutableSetOf()) { it in board && it !in this }

/** A number for this position that no other is at all likely to have. That of two positions together, with no crossing in both, is either xor the other. */
internal val Stones.stamp: Long get() = entries.fold(0L) { stamp, (square, seat) -> stamp xor Random((square.column * 64 + square.row) * 2 + seat.index).nextLong() }
