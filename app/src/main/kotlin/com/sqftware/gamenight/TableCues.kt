package com.sqftware.gamenight

import com.sqftware.gamenight.platform.Cue
import com.sqftware.gamenight.platform.CueSettings
import com.sqftware.gamenight.platform.Cues
import com.sqftware.gamenight.platform.SeatLink
import com.sqftware.gamenight.table.PieceKind
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.Snapshot
import com.sqftware.gamenight.table.Sound
import com.sqftware.gamenight.table.TableView
import com.sqftware.gamenight.ui.table.comparable
import com.sqftware.gamenight.ui.table.isHollow
import com.sqftware.gamenight.ui.table.isTaken
import com.sqftware.gamenight.ui.table.isUpright
import com.sqftware.gamenight.ui.table.rolled
import com.sqftware.gamenight.ui.table.travels
import com.sqftware.gamenight.ui.table.turnedOver
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * What a player should know of, now that they are shown [now] and were last shown [before], if anything yet. It may be that it is
 * [seat]'s turn, which a phone everyone plays around tells nobody.
 */
fun cues(before: Snapshot?, now: Snapshot, seat: Seat?): List<Cue> = (before?.let { moves(it.view, now.view) }.orEmpty() + listOfNotNull(
    now.view.notice?.takeIf { before != null && it != before.view.notice }?.sound?.cue,
    when {
        now.outcome != null -> Cue.GAME_OVER.takeIf { before != null && before.outcome == null }
        seat != null && now.isTurnOf(seat) && before?.isTurnOf(seat) != true -> Cue.YOUR_TURN
        else -> null
    },
)).distinct()

private fun moves(was: TableView, shown: TableView): List<Cue> {
    val (before, now) = comparable(was, shown)

    return PieceKind.entries.filter { hasMoved(it, before, now) }.map { it.heard } + listOfNotNull(
        Cue.CHIPS_MOVED.takeIf { before.stakes != now.stakes },
        Cue.HANDFUL_TAKEN.takeIf { isHandful(before, now) },
        Cue.PIECE_TAKEN.takeIf { travels(before, now).any { (to, from) -> isTaken(before, from, now, to) } },
        Cue.PIECE_TURNED.takeIf { turnedOver(before, now).isNotEmpty() },
        Cue.PIECE_DROPPED.takeIf { isDropped(before, now) },
    )
}

private fun hasMoved(kind: PieceKind, before: TableView, now: TableView): Boolean {
    // What glows makes no sound, nor does what only one seat sees or a space that is listed only to be in reach, and chips make their own
    val (were, are) = listOf(before, now).map { view -> view.copy(piles = view.piles.filter { it.kind == kind && it.pieces.isNotEmpty() }.map { it.copy(glow = emptyMap(), chips = emptyList(), secret = emptyList()) }) }

    return if (kind.isRolled) rolled(were, are).isNotEmpty() else were.piles != are.piles && !isHeardOtherwise(were, are)
}

private val TableView.stakes get() = piles.filter { it.chips.isNotEmpty() }.associate { it.id to it.chips }

/** What is heard as a piece comes to another pile or is rolled. */
private val PieceKind.heard: Cue get() = when (this) {
    PieceKind.CARD, PieceKind.DEED, PieceKind.HEADSHOT, PieceKind.PHRASE, PieceKind.PICTURE_CARD -> Cue.CARD_MOVED
    PieceKind.CHECKER, PieceKind.MARK, PieceKind.CHESSMAN, PieceKind.BLOCK, PieceKind.PEG, PieceKind.SOLDIER, PieceKind.TOKEN -> Cue.CHECKER_MOVED
    PieceKind.FLAP, PieceKind.PORTRAIT -> Cue.FLAP_MOVED
    PieceKind.DOMINO -> Cue.TILE_MOVED
    PieceKind.COIN -> Cue.COIN_MOVED
    PieceKind.GEM -> Cue.GEM_MOVED
    PieceKind.PIN -> Cue.PIN_MOVED
    PieceKind.STONE -> Cue.STONE_MOVED
    PieceKind.MARBLE -> Cue.MARBLE_MOVED
    PieceKind.DIE -> Cue.DICE_ROLLED
    PieceKind.PIG -> Cue.PIGS_ROLLED
}

private val Sound.cue: Cue get() = when (this) {
    Sound.KNOCK -> Cue.KNOCK
    Sound.BUST -> Cue.BUST
    Sound.BLAST -> Cue.BLAST
    Sound.CHEER -> Cue.CHEER
}

private fun isHeardOtherwise(before: TableView, now: TableView) = isDropped(before, now) || isHandful(before, now) || turnedOver(before, now).isNotEmpty() && travels(before, now).isEmpty()

private fun isHandful(before: TableView, now: TableView) = before.piles.any { pile -> pile.isHollow && pile.pieces.size > 1 + (now.piles.firstOrNull { it.id == pile.id }?.pieces?.size ?: 0) }

private fun isDropped(before: TableView, now: TableView) = travels(before, now).keys.any { now.isUpright(it.pile) }

/**
 * Whether the table waits on [seat] alone, or while another still in the game, as far as its piles tell, is not waited on.
 * Where every seat is, as to turn a card each, nobody is kept waiting.
 */
private fun Snapshot.isTurnOf(seat: Seat): Boolean = seat in toAct && (toAct.size == 1 || view.seatsWithPieces.any { it !in toAct })

private val TableView.seatsWithPieces: List<Seat> get() = piles.filter { it.pieces.isNotEmpty() }.mapNotNull { it.id.seat }

/** Gives a player the cues of the games played on this phone, as their [settings] have it. */
class TableCues(private val settings: () -> CueSettings) {
    // Kept between one follow and the next, since a line that is back or a screen that is rebuilt goes on with the same game
    private var last: Pair<SeatLink, Snapshot>? = null

    /** Follows the latest game of [games], each the links to its seats played here and empty between games, and gives its [cues]. */
    suspend fun follow(games: Flow<List<SeatLink>>, cues: Cues) = games.distinctUntilChanged().collectLatest { links ->
        // Any of several seats will do: what the others do shows in its view too
        links.firstOrNull()?.let { follow(it, cues, shared = links.size > 1) }
    }

    /** Has [cues] stand by through each game of [games], if they are to be heard. */
    suspend fun standBy(games: Flow<List<SeatLink>>, cues: Cues) = games.map { it.isNotEmpty() && settings().sound }.distinctUntilChanged().collectLatest { heard ->
        if (heard) {
            cues.standBy()
        }
    }

    private suspend fun follow(link: SeatLink, cues: Cues, shared: Boolean) = coroutineScope {
        launch {
            link.snapshots.collect { now ->
                val before = last?.takeIf { it.first === link }?.second
                last = link to now

                cues(before, now, link.seat.takeUnless { shared }).forEach { cues.give(it) }
            }
        }

        // Not on a phone everyone plays around, where it is always someone's turn
        if (!shared) {
            launch { remind(link, cues) }
        }
    }

    private suspend fun remind(link: SeatLink, cues: Cues) {
        // The wait starts again when the seat is offered moves afresh, and not whenever another seat moves
        val waitedOnSince = link.snapshots.map { now -> now.offeredSince.takeIf { now.isTurnOf(link.seat) } }.distinctUntilChanged()

        waitedOnSince.collectLatest { since ->
            val interval = settings().reminder

            while (since != null && interval != null) {
                delay(interval)
                cues.give(Cue.YOUR_TURN)
            }
        }
    }

    private fun Cues.give(cue: Cue) {
        if (settings().isHeard(cue)) {
            sound(cue)
        }
        // Play makes a sound too often to be felt each time
        if (settings().vibration && !cue.isSoundOfPlay) {
            vibrate(cue)
        }
    }
}
