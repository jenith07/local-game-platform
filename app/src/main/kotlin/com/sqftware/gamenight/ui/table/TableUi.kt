package com.sqftware.gamenight.ui.table

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import com.sqftware.gamenight.table.Move
import com.sqftware.gamenight.table.Offer
import com.sqftware.gamenight.table.Pick
import com.sqftware.gamenight.table.PileId
import com.sqftware.gamenight.table.PileView
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.TableView
import com.sqftware.gamenight.table.Timer
import com.sqftware.gamenight.ui.HideAmongRecentApps

/**
 * A seat as the table shows it. [here] is a seat played on this device, whose piles can be touched, and [away] one whose
 * player's device has lost its line.
 */
data class SeatUi(val seat: Seat, val name: String, val toAct: Boolean, val here: Boolean, val away: Boolean = false)

/**
 * Everything the table draws, with the [moves] each seat played on this device is offered, of which it can make those that
 * are [live], the [peek] it takes to see its hand, and the [timer] that is running, if any.
 */
data class TableUi(
    val view: TableView,
    val seats: List<SeatUi>,
    val moves: Map<Seat, List<Move>>,
    val holdup: Holdup? = null,
    val live: Map<Seat, List<Move>> = moves,
    val peek: Peek? = null,
    val timer: Timer? = null,
)

/** How a pile answers a touch. */
sealed interface Touch {
    /** The whole pile is touched, to make the one move that can mean, or to lift it. One that [isRinged] shows that it can be. */
    class Whole(val lifted: Boolean = false, val isRinged: Boolean = true, val onTouch: () -> Unit) : Touch

    /** Its pieces are touched one by one, each picked or put back as [offer] allows. */
    class Pieces(val offer: Offer, val onTouch: (position: Int) -> Unit) : Touch
}

/** The piece of [pile] that moves, where the whole of its cell is touched for it: its top one, unless it is spread out. */
fun Touch?.mover(pile: PileView): Int = (this as? Touch.Pieces)?.run { pile.pieces.indices.lastOrNull { offer.canPlay(pile.id, it) } } ?: pile.pieces.lastIndex

/** What each seat played on this device is offered, how that has the piles answer a touch, and how a seat chooses a bid or a score or what to write, touches a key, or makes a move. */
class Touches(val offers: Map<Seat, Offer>, val piles: Map<PileId, Touch>, val onChoose: (Seat, Move?) -> Unit, val onKey: (Seat, Char) -> Unit, val onMove: (Seat, Move) -> Unit)

@Composable
fun rememberTouches(ui: TableUi, onMove: (Seat, Move) -> Unit): Touches {
    val picked = remember { mutableStateMapOf<Seat, Pick>() }
    val chosen = remember { mutableStateMapOf<Seat, Move>() }
    fun offer(seat: Seat) = Offer(ui.view, ui.moves[seat].orEmpty(), picked[seat], ui.live[seat].orEmpty(), chosen[seat])
    val offers = ui.seats.filter { it.here }.associate { it.seat to offer(it.seat) }

    // A pick the table has dropped stays dropped, rather than coming back should its cards be offered again. So does what
    // was chosen, but not while its hand is only hidden: its turn is not over
    SideEffect {
        offers.forEach { (seat, offer) ->
            if (offer.pick == null) picked.remove(seat)
            if (chosen[seat] !in ui.moves[seat].orEmpty() + offer.typed && ui.peek?.isOpen != false) chosen.remove(seat)
        }
    }

    // Those whose pick has been played. Where there are always more of it, as of a color of peg, it would otherwise stay picked
    val spent = remember { mutableSetOf<Seat>() }
    LaunchedEffect(ui.view) {
        picked -= spent
        spent.clear()
    }

    // Worked out from what is picked as the touch lands: two may land before the table is drawn again
    fun pick(seat: Seat, touched: Offer.() -> Pick?) {
        if (spent.remove(seat)) picked.remove(seat)
        offer(seat).touched()?.let { picked[seat] = it } ?: picked.remove(seat)
    }

    fun make(seat: Seat, move: Move) {
        // A score was chosen for the dice as they lay, and what was typed may be a secret
        if (move is Move.Roll || move is Move.Write) chosen.remove(seat)
        if (move is Move.Play) spent += seat
        onMove(seat, move)
    }

    val bySeat = offers.map { (seat, offer) ->
        val picks = offer.picking.map { pile ->
            pile to Touch.Pieces(offer) { position -> offer(seat).swap(pile, position)?.let { onMove(seat, it) } ?: pick(seat) { touch(pile, position) } }
        }
        val lifts = offer.lifting.map { pile -> pile to Touch.Whole(lifted = offer.pick?.from == pile) { pick(seat) { lift(pile) } } }
        val wholes = offer.touches.map { (pile, move) -> pile to Touch.Whole(isRinged = move !is Move.Point) { make(seat, move) } }

        (picks + lifts + wholes).toMap()
    }

    // A touch on a pile that several seats here may touch, as each may slap it, would not say whose it was
    val piles = bySeat.flatMap { it.toList() }.groupBy({ it.first }, { it.second }).filterValues { it.size == 1 }.mapValues { it.value.single() }

    val looks = if (ui.peek?.isOpen == false) ui.view.piles.filter { it.secret.isNotEmpty() }.associate { it.id to Touch.Whole(isRinged = false, onTouch = ui.peek.toggle) } else emptyMap()

    fun choose(seat: Seat, move: Move?) {
        if (move == null) chosen.remove(seat) else chosen[seat] = move
    }

    fun key(seat: Seat, key: Char) {
        val now = offer(seat)

        now.type(key)?.let { choose(seat, it) } ?: now.keys[key]?.takeIf(now::isLive)?.let { make(seat, it) }
    }

    if (ui.view.hasKeyboard) HideAmongRecentApps()

    return Touches(offers, piles + looks, ::choose, ::key, ::make)
}
