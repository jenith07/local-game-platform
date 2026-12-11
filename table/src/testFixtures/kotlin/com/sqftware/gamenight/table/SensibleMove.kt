package com.sqftware.gamenight.table

import kotlin.random.Random

/**
 * The move of those offered that a player with some sense makes: three times in four a play of the lowest rank it sees it
 * may, sooner one that breaks up no set, and otherwise any at all. A game of shedding cards may never end if every move is
 * left to chance, nor if the lowest rank is played every time, and one of collecting them goes on and on if sets are broken up.
 * Of numbers to bid, it says a low one: bids left to chance come to more than there is to take. Of dice or tricks it bids few too, or
 * says something else, as to call the last bid, and mostly passes if it can. Before any of that, it mostly lays what it can, as many cards at once as it
 * can, in the rows in the middle of the table or where those are to be. Where its cards are said to be of a rank, they mostly are, if it has any. It
 * swaps cards, or turns pieces on a board, about half as often as it could, so as to be done with it. It mostly rolls dice again while it can, and keeps
 * any but all of them. On a board it moves while it can, mostly as far forward as it can, and only now and then says anything, which is never to end the game early, but where it could also end its turn it soon does.
 */
fun Snapshot.sensibleMove(random: Random): Move? {
    val bids = moves.mapNotNull { (it as? Move.Say)?.word?.toIntOrNull() }.sorted().take(3)
    if (bids.isNotEmpty()) {
        return Move.Say("${bids.random(random)}")
    }

    val (counted, others) = moves.partition { it is Move.Say && it.bid != null }
    if (counted.isNotEmpty()) {
        return Move.Say("Pass").takeIf { it in others && random.nextInt(4) > 0 } ?: (counted.take(3) + others).random(random)
    }

    val roll = moves.firstNotNullOfOrNull { it as? Move.Roll }
    if (roll != null && (moves.size == 1 || random.nextInt(4) > 0)) {
        return roll.copy(kept = roll.kept.shuffled(random).drop(1).filter { random.nextBoolean() }.sorted())
    }

    val cells = view.piles.mapNotNull { pile -> (pile.place as? PilePlace.Cell)?.let { pile.id to it.row } }.toMap()
    val settled = moves.filterNot { it is Move.Swap || it is Move.Flip && it.from in cells }
    if (settled.isNotEmpty() && settled.size < moves.size && random.nextBoolean()) {
        return settled.random(random)
    }

    val plays = moves.filterIsInstance<Move.Play>()
    val onBoard = plays.filter { it.to in cells }
    if (onBoard.isNotEmpty()) {
        if (endTurn in moves) return if (random.nextBoolean()) endTurn else onBoard.random(random)

        val said = moves.filter { it is Move.Say && it !in endings && random.nextInt(10) == 0 }
        val forward = onBoard.groupBy { cells[it.from]?.minus(cells.getValue(it.to)) ?: 0 }.maxBy { it.key }.value

        return said.ifEmpty { if (random.nextInt(4) == 0) onBoard else forward }.random(random)
    }

    val rows = view.piles.filter { it.id.seat == null && (it.layout == PileLayout.ROW || it.layout == PileLayout.STACK && it.pieces.isEmpty()) }.map { it.id }
    val laid = plays.filter { it.to in rows && it.most == null }
    if (laid.isNotEmpty() && random.nextInt(4) > 0) {
        return laid.groupBy { it.positions.size }.maxBy { it.key }.value.random(random)
    }

    val seen = view.piles.associate { it.id to it.pieces }
    // Only cards that share a rank its seat can see have one: several ranks, or a card lying face down, are left to chance
    val byRank = plays.groupBy { play -> play.positions.map { seen[play.from]?.getOrNull(it)?.height }.distinct().singleOrNull() }
    val lowest = byRank.keys.filterNotNull().minWithOrNull(compareBy({ byRank.getValue(it).leftBehind }, { it }))

    val move = (if (lowest == null || random.nextInt(4) == 0) moves else byRank.getValue(lowest)).randomOrNull(random)

    return if (move is Move.Play && move.most != null) move.choosing(seen.getValue(move.from), random) else move
}

private val endings = EarlyEnd.entries.flatMap { listOf(it.ask, it.yes) }

private fun Move.Play.choosing(cards: List<Piece?>, random: Random): Move.Play {
    val most = checkNotNull(most)
    val asSaid = positions.filter { position -> (cards[position] as? Card)?.rank?.let { word.orEmpty().endsWith(it.plural) } == true }
    val chosen = if (asSaid.isEmpty() || random.nextInt(4) == 0) positions.shuffled(random).take(random.nextInt(1, most + 1)) else asSaid.take(most)

    return copy(positions = chosen.sorted())
}

private val Piece.height: Int? get() = when (this) {
    is Card -> rank.ordinal
    // As a hand is sorted: what can be played on anything is kept for when nothing else can
    is ColorCard -> sign.ordinal * (ColorCard.numbers.last + 1) + number
    else -> null
}

/** How many cards of the one rank these are plays of stay where they are after the largest: none, where all may be played together. */
private val List<Move.Play>.leftBehind get() = flatMap { it.positions }.distinct().size - maxOf { it.positions.size }
