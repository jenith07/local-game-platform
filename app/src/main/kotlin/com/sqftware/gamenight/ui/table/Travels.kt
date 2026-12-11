package com.sqftware.gamenight.ui.table

import com.sqftware.gamenight.cards.chips
import com.sqftware.gamenight.table.Glow
import com.sqftware.gamenight.table.Piece
import com.sqftware.gamenight.table.PieceKind
import com.sqftware.gamenight.table.PiecePlace
import com.sqftware.gamenight.table.PileId
import com.sqftware.gamenight.table.PilePlace
import com.sqftware.gamenight.table.PileView
import com.sqftware.gamenight.table.TableView
import kotlin.math.abs

private val TableView.travelPiles: List<PileView> get() = piles.filterNot { it.kind.isRolled }

/** The dice that have been rolled since [before]. */
fun rolled(before: TableView, now: TableView): Set<PiecePlace> {
    val were = before.piles.associate { it.id to it.rolls }

    return now.piles.flatMapTo(mutableSetOf()) { pile ->
        pile.rolls.indices.filter { pile.rolls[it] != (were[pile.id]?.getOrNull(it) ?: 0) }.map { PiecePlace(pile.id, it) }
    }
}

val TableView.hasBoard: Boolean get() = piles.any { it.place is PilePlace.Cell }

fun TableView.isOnBoard(pile: PileId): Boolean = piles.any { it.id == pile && it.place is PilePlace.Cell }

/** Whether what comes to [pile] is dropped into it. */
fun TableView.isUpright(pile: PileId): Boolean = piles.any { it.id == pile && (it.place as? PilePlace.Cell)?.isUpright == true }

/** How many cells [pile] is from where the last move went. */
fun TableView.cellsFromMove(pile: PileId): Int {
    fun cells(those: (PileView) -> Boolean) = piles.filter(those).mapNotNull { it.place as? PilePlace.Cell }
    val here = cells { it.id == pile }.firstOrNull() ?: return 0

    return cells { it.glow[0] == Glow.MOVED }.minOfOrNull { maxOf(abs(it.column - here.column), abs(it.row - here.row)) } ?: 0
}

/** Whether a piece that has come [to] a place [from] another was taken off a board, where a card is only drawn. */
fun isTaken(before: TableView, from: PiecePlace, now: TableView, to: PiecePlace): Boolean = before.isOnBoard(from.pile) && !now.isOnBoard(to.pile) && before.kindOf(from)?.isCard == false

/** Whether one that changes where it lies is turned over, where dice tumble, what is hinged falls by itself and a card is another. */
private val PieceKind.isTurnedOver get() = !isRolled && !isHinged && !isCard

/** The pieces of a board that lie where others did [before] without having come from anywhere, with what each was. */
fun turnedOver(before: TableView, now: TableView): Map<PiecePlace, Piece> {
    val came = travels(before, now).keys

    return now.piles.filter { it.place is PilePlace.Cell && it.kind.isTurnedOver }.flatMap { pile -> pile.pieces.indices.map { PiecePlace(pile.id, it) } }
        .filter { it !in came && now[it] != before[it] }
        .mapNotNull { place -> before[place]?.let { place to it } }
        .toMap()
}

/**
 * Where each card that has come to another pile lay before, by where it lies now. One seen both times is known by its
 * face. Of the rest there is only how many each pile has lost, from where there is now a gap or else off its top, and
 * gained onto it.
 */
fun travels(before: TableView, now: TableView): Map<PiecePlace, PiecePlace> {
    // In each pile, where there is a gap now comes last, so that cards which may have stayed are found elsewhere first
    val lay = before.travelPiles.flatMap { pile ->
        val gaps = now.piles.firstOrNull { it.id == pile.id }?.gaps.orEmpty()
        val places = pile.places

        pile.pieces.indices.sortedBy { places[it] in gaps }.map { PiecePlace(pile.id, it) }
    }
    val were = before.seen(lay)
    val are = now.seen(now.places())
    val known = are.flatMap { (card, places) -> paired(places, were[card].orEmpty()) }

    val left = (lay - known.map { it.second }.toSet()).groupBy { it.pile }
    val come = (now.places() - known.map { it.first }.toSet()).groupBy { it.pile }
    // As many as a pile has of both have only stayed there, some of them turned over where they lie
    val gone = left.flatMap { (pile, places) -> places.drop(come[pile].orEmpty().size).asReversed() }
    val arrived = come.flatMap { (pile, places) -> places.drop(left[pile].orEmpty().size) }

    // A face seen for the first time can only have come from where none was seen
    val unknown = arrived.sortedBy { now[it] == null }.groupBy { now.kindOf(it) }.flatMap { (kind, places) -> places.zip(gone.filter { before.kindOf(it) == kind }.sortedBy { before[it] != null }) }

    return (known + unknown).filter { (to, from) -> to.pile != from.pile }.toMap()
}

/** [chips] that go [from] one place for them [to] another. */
data class Payment(val from: PileId, val to: PileId, val chips: List<Int>)

/** What has been paid since [before], by the piles with less on them than they had to those with more. */
fun payments(before: TableView, now: TableView): List<Payment> {
    val had = before.piles.filter { it.isForChips }.associate { it.id to it.chips }
    val (gained, lost) = now.piles.filter { it.id in had && it.isForChips }.map { it.id to it.chips.sum() - had.getValue(it.id).sum() }.filter { it.second != 0 }.partition { it.second > 0 }

    return gained.flatMap { (to, more) -> lost.map { (from, less) -> Payment(from, to, chips(minOf(more, -less), most = had.getValue(from).max())) } }
}

/** Cards alike, each with where it lay: first as many as may have stayed in their piles, then the rest in the order they lie. */
private fun paired(now: List<PiecePlace>, before: List<PiecePlace>): List<Pair<PiecePlace, PiecePlace>> {
    val stayed = now.groupBy { it.pile }.flatMap { (pile, places) -> places.zip(before.filter { it.pile == pile }) }

    return stayed + (now - stayed.map { it.first }.toSet()).zip(before - stayed.map { it.second }.toSet())
}

private fun TableView.kindOf(place: PiecePlace): PieceKind? = piles.firstOrNull { it.id == place.pile }?.kind

operator fun TableView.get(place: PiecePlace): Piece? = piles.firstOrNull { it.id == place.pile }?.pieces?.getOrNull(place.position)

/** What anyone could see at [place], even while its player peeked. */
fun TableView.inSight(place: PiecePlace): Piece? = this[place].takeIf { piles.none { it.id == place.pile && it.secret.isNotEmpty() } }

private fun TableView.seen(places: List<PiecePlace>): Map<Piece?, List<PiecePlace>> = places.filter { this[it] != null }.groupBy { this[it] }

private fun TableView.places(): List<PiecePlace> = travelPiles.flatMap { pile -> pile.pieces.indices.map { PiecePlace(pile.id, it) } }
