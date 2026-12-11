package com.sqftware.gamenight.table

/** A player who is shown [view] and offered [moves], and can only touch and press what a table screen lets them. */
internal class ByTouch(private val view: TableView, private val moves: List<Move>) {
    private val offers = mutableMapOf<Pick?, Offer>()
    private val untouched = offer(null)

    /** Of the moves offered, and of those that they stand for, what the player cannot make. */
    fun beyondReach(): List<Move> = moves.flatMap(::choices).filterNot(::canMake)

    /** With as few and as many as a move that stands for many may be made with. */
    private fun choices(move: Move): List<Move> = when (move) {
        // One card that also has a play of its own goes by that
        is Move.Play if move.most != null -> listOf(1, move.most).map { move.copy(positions = move.positions.take(it)) }.distinct().filter { it.copy(most = null, word = null) !in moves }
        is Move.Write -> listOf(move.least, move.most).distinct().map { move.copy(text = "A".repeat(it)) }
        is Move.Roll -> listOf(emptyList(), move.kept.drop(1)).map { move.copy(kept = it) }.distinct()
        else -> listOf(move)
    }

    private fun canMake(move: Move): Boolean = when (move) {
        is Move.Flip -> move == untouched.touches[move.from] || move == untouched.onlyTurn
        is Move.Play -> picking(move.from, move.positions)?.let { move == it.touches[move.to] || move == it.played } == true
        is Move.Take -> move == untouched.touches[move.from] || move == untouched.pressed.singleOrNull { it.from == move.from && it.word == move.word } || move == lifting(move.from)?.touches?.get(move.to)
        is Move.Swap -> move == picking(move.from, listOf(move.position))?.takeIf { move.with in it.picking }?.swap(move.with, move.other)
        is Move.Say -> if (move.bid == null) move == (untouched.says + untouched.keys.values).singleOrNull { it.word == move.word } else move == untouched.bids[move.bid] && canChoose(move.bid)
        is Move.Roll -> move == picking(move.pile, move.kept)?.rolling
        is Move.Score -> move == untouched.scores[move.line]
        is Move.Point -> move == untouched.points[move.seat]
        is Move.Write -> move == Offer(view, moves, chosen = move).written
    }

    private fun offer(pick: Pick?) = offers.getOrPut(pick) { Offer(view, moves, pick) }

    /** Once the player has touched the pieces at [positions] one by one, if they all can be. */
    private fun picking(pile: PileId, positions: List<Int>): Offer? = positions.fold<Int, Offer?>(untouched) { now, position ->
        now?.takeIf { pile in it.picking && it.swap(pile, position) == null && it.canTouch(pile, position) }?.let { offer(it.touch(pile, position)) }
    }

    private fun lifting(pile: PileId): Offer? = if (pile in untouched.lifting) offer(untouched.lift(pile)) else null

    /** A bid is come to from the one like it below, if there is one, by one more. */
    private fun canChoose(bid: Bid): Boolean {
        val below = untouched.bids.keys.filter { it.isLike(bid) && it.count < bid.count }.maxOfOrNull { it.count }

        return below == null || untouched.nearest(below + 1, bid) == bid
    }
}
