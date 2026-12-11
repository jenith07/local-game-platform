package com.sqftware.gamenight.table

import kotlin.math.abs

/** A piece by where it lies. */
data class PiecePlace(val pile: PileId, val position: Int)

/** Whether a table shows what it is called. */
val PileView.isNamed: Boolean get() = layout in setOf(PileLayout.STACK, PileLayout.HEAP, PileLayout.LOOSE) && label.isNotEmpty() && place !is PilePlace.Cell

/** Pieces picked out of [from]. [among] is all it then held, since a position names a piece only while the pile stays the same. */
data class Pick(val from: PileId, val positions: Set<Int>, val among: List<Piece?>)

/**
 * What one seat can do, worked out from its legal [moves] alone. [picked] may have been picked, and a bid or a score [chosen],
 * before they were what they are. Only those that are [live] can be made yet, but what a touch means follows from them all, and so
 * never from its timing. The browser's page works out the same in `offer.js`.
 */
class Offer(view: TableView, moves: List<Move>, picked: Pick? = null, private val live: Collection<Move> = moves, chosen: Move? = null) {
    private val piles = view.piles.associate { it.id to it.pieces }
    private val cells = view.piles.filter { it.place is PilePlace.Cell }.map { it.id }
    private val named = view.piles.filter { it.isNamed }.associate { it.id to it.label }
    private val plays = mutableListOf<Move.Play>()

    // One per pile, so far: two would need the table to ask which was meant
    private val turned = mutableMapOf<PileId, Move.Flip>()
    private val taken = mutableListOf<Move.Take>()
    private val said = mutableListOf<Move.Say>()
    private val swaps = mutableListOf<Move.Swap>()
    private val rolls = mutableListOf<Move.Roll>()
    private val scored = mutableListOf<Move.Score>()
    private val writes = mutableListOf<Move.Write>()

    /** The seats that can be pointed at. */
    val points = mutableMapOf<Seat, Move.Point>()

    init {
        for (move in moves) {
            // Exhaustive, so a new kind of move does not compile until the table says how it is offered
            when (move) {
                is Move.Flip -> turned[move.from] = move
                is Move.Play -> plays += move
                is Move.Take -> taken += move
                is Move.Say -> said += move
                is Move.Swap -> swaps += move
                is Move.Roll -> rolls += move
                is Move.Score -> scored += move
                is Move.Point -> points[move.seat] = move
                is Move.Write -> writes += move
            }
        }
    }

    /** What is said by a letter alone, which has a key if there are any. */
    val keys: Map<Char, Move.Say> = said.filter { view.hasKeyboard && it.word.singleOrNull() in Move.Write.LETTERS }.associateBy { it.word.single() }

    val says: List<Move.Say> = said.filter { it.bid == null && it !in keys.values }

    val write: Move.Write? = writes.firstOrNull()

    /** It with as much as has been typed yet. */
    val typed: Move.Write? = (chosen as? Move.Write)?.takeIf { it.copy(text = write?.text.orEmpty()) == write } ?: write

    val written: Move.Write? = typed?.run { copy(text = text.trimEnd()) }?.takeIf { write?.covers(it) == true }

    /** What is said to make each bid, in the order the game gives them. They are chosen from, and only the one chosen has a button. */
    val bids: Map<Bid, Move.Say> = said.mapNotNull { say -> say.bid?.let { it to say } }.toMap()

    /** The one chosen, while it is still one of them. Until then it is the first there is, so each turn starts from the lowest. */
    val bid: Bid? = (chosen as? Move.Say)?.bid.takeIf { it in bids } ?: bids.keys.firstOrNull()

    /** The lines of the sheet that can be scored on. One is chosen first, and only then has a button: there is no taking it back. */
    val scores: Map<String, Move.Score> = scored.associateBy { it.line }

    val score: Move.Score? = scored.firstOrNull { it == chosen }

    private val roll = rolls.singleOrNull()

    /** Whether there are dice to keep from the next roll, by picking them. */
    val keeps: Boolean = roll?.kept?.isNotEmpty() == true

    private val swapsAt = swaps.flatMap { swap -> swap.ends.map { it to swap } }.groupBy({ it.first }, { it.second })

    /** The piles whose pieces are picked. */
    val sources: Set<PileId> = plays.map { it.from }.toSet() + swaps.flatMap { listOf(it.from, it.with) } + listOfNotNull(roll?.pile?.takeIf { keeps })

    val picks: Boolean = sources.isNotEmpty()

    /** Piles that go whole to one of several others, so that a touch on one only picks it up. */
    val lifts: Set<PileId> = taken.groupBy { it.from }.filterValues { it.size > 1 }.keys - sources

    private val takes = taken.filter { it.from !in lifts }

    /** Those with a button, which must not name what the table does not. Any other pile is touched instead, unless a touch on it means something else. */
    val pressed: List<Move.Take> = takes.filter { it.from in named || it.from in sources || it.from in turned }

    /** Whether there are piles to move that only a touch moves. */
    val touchesPiles: Boolean = lifts.isNotEmpty() || pressed.size < takes.size

    /** The pieces that every play is of are in hand already, on a board or where they are no seat's and all there is to do is to say where they go. */
    private val inHand: Pick? = plays.map { Pick(it.from, it.positions.toSet(), piles[it.from].orEmpty()) }.distinct().singleOrNull()?.takeIf { pick ->
        val isOnBoard = pick.positions.size == 1 && swaps.isEmpty() && plays.all { it.to in cells }
        val isForegone = pick.from.seat == null && plays.size > 1 && plays.size == moves.size && plays.all { it.most == null } && isLive(pick)

        isOnBoard || isForegone
    }

    /** A pick is dropped with the moves it was made for, and so also while those it could be for now are not yet live. */
    val pick: Pick? = picked?.let(::kept) ?: picked?.takeIf { piles[it.from] == it.among && (isLive(it) || it.from in lifts && taken.any { take -> take.from == it.from && isLive(take) }) } ?: inHand

    /** The moves the pick is the whole of, by the pile each takes it to. */
    val ready: Map<PileId, Move> = pick?.let { whole ->
        val played = plays.filter { it.from == whole.from }.mapNotNull { play -> play.copy(positions = whole.positions.sorted()).takeIf(play::covers) }.associateBy { it.to }
        val laid = taken.filter { it.from == whole.from && it.from in lifts }.associateBy { it.to }

        played + laid
    }.orEmpty()

    /** The play that has a button: a pick with several places to go is played by touching one of them, as is one that goes to a cell of a board. */
    val played: Move.Play? = (ready.values.singleOrNull() as? Move.Play)?.takeIf { it.to !in cells }

    /** The roll of all the dice that are not picked, unless that is none. */
    val rolling: Move.Roll? = roll?.copy(kept = pick?.takeIf { it.from == roll.pile }?.positions.orEmpty().sorted())?.takeIf { it.kept.size < piles[it.pile].orEmpty().size }

    val isEmpty: Boolean = moves.isEmpty()
    val onlyTurns: Boolean = moves.all { it is Move.Flip }
    val onlyTurn: Move.Flip? = turned.values.singleOrNull()?.takeIf { onlyTurns }

    /** The piles to choose from where all there is to do is turn a piece of one: what the table calls each, if it does. */
    val turns: List<String?> = if (onlyTurns && turned.size > 1) turned.keys.map(named::get) else emptyList()

    /**
     * What touching a whole pile does, only where there is no doubt what was meant: nothing is taken while pieces are picked,
     * but off a board, and a pile that pieces are played to is touched for that alone if a button takes it.
     */
    val touches: Map<PileId, Move> = (buildList<Pair<PileId, Move>> {
        addAll(turned.toList())
        said.forEach { say -> say.at.mapTo(this) { it to say } }
        piles.keys.forEach { pile -> points[pile.seat]?.let { add(pile to it) } }
        takes.filterNot { take -> pick != null && take.from !in cells || take in pressed && plays.any { it.to == take.from } }.mapTo(this) { it.from to it }
    }.groupBy({ it.first }, { it.second }).filterValues { it.size == 1 }.mapValues { it.value.single() } - sources + ready).filterValues(::isLive)

    /** The piles whose pieces are touched one by one now. Where a pick can go is touched for that alone, even before it can go there. */
    val picking: Set<PileId> = sources - ready.keys

    /** The piles that a touch now lifts. */
    val lifting: Set<PileId> = lifts - ready.keys - touches.keys

    fun isLive(move: Move): Boolean = live.any { it == move || it.covers(move) }

    /** A bid of each face or suit there is to bid on, from low to high. */
    val bidKinds: List<Bid> get() = bids.keys.distinctBy { it.copy(count = 1) }.sortedBy { it.face ?: it.suit?.ordinal ?: Suit.entries.size }

    /** Of the bids there are like [kind], the one whose count is nearest to [count]. */
    fun nearest(count: Int, kind: Bid): Bid? = bids.keys.filter(kind::isLike).minByOrNull { abs(it.count - count) }

    fun isPicked(pile: PileId, position: Int): Boolean = pick?.from == pile && position in pick.positions

    /** Whatever is picked now. */
    fun canPlay(pile: PileId, position: Int): Boolean = canKeep(pile, position) || playsOf(pile, position).isNotEmpty() || swapsOf(pile, position).isNotEmpty()

    fun canTouch(pile: PileId, position: Int): Boolean = swap(pile, position) != null || touch(pile, position) != pick

    /** The move that touching a piece makes, where the one picked may be swapped for it. */
    fun swap(pile: PileId, position: Int): Move.Swap? {
        val both = pick?.places.orEmpty() + PiecePlace(pile, position)

        return swapsOf(pile, position).firstOrNull { it.ends == both && isLive(it) }
    }

    /**
     * What is picked once a piece has been touched. One that no play holds with any of the pick starts a new one: its
     * player has thought again. One that goes with some of it but not all, as a card too many, must not cost them the pick.
     */
    fun touch(pile: PileId, position: Int): Pick? {
        val plays = playsOf(pile, position)

        return when {
            isPicked(pile, position) -> pick?.run { copy(positions = positions - position) }?.takeIf { it.positions.isNotEmpty() }
            canKeep(pile, position) -> Pick(pile, pick?.takeIf { it.from == pile }?.positions.orEmpty() + position, piles[pile].orEmpty())
            (plays + swapsOf(pile, position)).none(::isLive) -> pick
            plays.any { play -> play.positions.any { isPicked(pile, it) } } -> joined(pile, position) ?: pick
            else -> Pick(pile, setOf(position), piles[pile].orEmpty())
        }
    }

    /** What is typed once [key] has been: a letter, a space, or [BACK] for the last of them to go. */
    fun type(key: Char): Move.Write? = typed?.run {
        val fits = text.length < most && (key != ' ' || spaced && text.lastOrNull() in Move.Write.LETTERS)

        copy(text = if (key == BACK) text.dropLast(1) else if (fits) text + key else text)
    }

    /** What is picked once a pile that [lifts] has been touched: all of it, or nothing if it was picked already. */
    fun lift(pile: PileId): Pick? = piles.getValue(pile).let { Pick(pile, it.indices.toSet(), it) }.takeIf { it != pick }

    private fun canKeep(pile: PileId, position: Int) = roll?.pile == pile && position in roll.kept

    /** Dice that were [picked] stay so from roll to roll, but for any that has been rolled after all. */
    private fun kept(picked: Pick): Pick? {
        val now = piles[picked.from].orEmpty()
        val still = picked.positions.filterTo(mutableSetOf()) { canKeep(picked.from, it) && now.getOrNull(it) == picked.among.getOrNull(it) }

        return Pick(picked.from, still, now).takeIf { still.isNotEmpty() }
    }

    private fun playsOf(pile: PileId, position: Int) = plays.filter { it.from == pile && position in it.positions }

    private fun swapsOf(pile: PileId, position: Int) = swapsAt[PiecePlace(pile, position)].orEmpty()

    private fun joined(pile: PileId, position: Int): Pick? =
        pick?.takeIf { it.from == pile }?.run { copy(positions = positions + position) }?.takeIf(::isLive)

    private fun isLive(pick: Pick) = plays.any { pick in it && isLive(it) } || swaps.any { pick in it && isLive(it) }

    companion object {
        const val BACK = '\b'
    }
}

private operator fun Move.Play.contains(pick: Pick) = from == pick.from && positions.containsAll(pick.positions) && pick.positions.size <= (most ?: positions.size)

private operator fun Move.Swap.contains(pick: Pick) = ends.containsAll(pick.places)

private val Move.Swap.ends get() = setOf(PiecePlace(from, position), PiecePlace(with, other))

private val Pick.places get() = positions.mapTo(mutableSetOf()) { PiecePlace(from, it) }
