package com.sqftware.gamenight.ui.table

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import com.sqftware.gamenight.table.Deck
import com.sqftware.gamenight.table.Direction
import com.sqftware.gamenight.table.PieceKind
import com.sqftware.gamenight.table.PileLayout
import com.sqftware.gamenight.table.PilePlace
import com.sqftware.gamenight.table.PileView
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.TableView
import com.sqftware.gamenight.table.isNamed
import com.sqftware.gamenight.ui.pieces.CARD_ASPECT
import com.sqftware.gamenight.ui.pieces.PieceLook
import com.sqftware.gamenight.ui.pieces.look
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.sqrt

/** Between any two things side by side, or one above the other. */
internal val Gap = 6.dp

/** How much of a card shows from under another, at the least, in card widths: its rank. */
internal const val PEEK = 0.36f

/** As much of a squared-up pile, which is touched as one thing: enough for a finger. */
private const val STACK_PEEK = 0.7f

/** Piles around another are squeezed before their cards are narrower than this, but no shorter than so many cards. */
private val Readable = 40.dp
private const val SHORTEST = 3

/** The room that the name of a squared-up pile takes, where its cards are narrower. */
private val NameWidth = 48.dp

/** A space that a line is not broken at. */
internal const val UNBROKEN = '\u00A0'

/** A hand whose cards are not seen is drawn as at most this many backs, which is enough to tell a long one from a short one, with room for so many of them. */
private const val FAN = 10
private const val FAN_ROOM = 3

/**
 * How far off its pile's middle each card of a heap lies, in card widths, and so on over again. As many show as there are,
 * which is enough to see four of a kind coming. They lie along a slant, so that the rank of each shows whichever is on top.
 */
private val LEANS = listOf(0.1f, -0.3f, 0.3f, -0.1f)

/** The most that are drawn of pieces that lie loose, and how wide and how far apart they are, in card widths. */
private const val LOOSE = 12
internal const val LOOSE_WIDTH = 0.5f
private const val LOOSE_APART = 0.28f

/** The room a heap takes, in card widths. */
internal val HeapSize = Size(1.9f, 2f)

/** More pieces than this that cannot overlap, at one of several seats across the table, lie in two rows, which are so far apart, in widths of one. */
private const val MOST_IN_ROW = 3
internal const val ROWS_APART = 0.12f

/** Cards can lie in more: on the foot of those in the row above, of which so much shows, in widths of one. */
private const val HEAD = 0.95f

/** How wide what lies at a seat is beside a board, for the width of a card in the middle: it has only been taken off that, or is yet to go on it. Cards are in play, and wider if they can be. */
private const val BESIDE_BOARD = 0.4f
private const val CARDS_BESIDE_BOARD = 0.9f

/** More seats than this across the table take two rows, unless a board has the height. */
private const val ABREAST = 4

/**
 * A pile where it lies, under any that lies [over] it and amid those [around] it or in [chains] from it. A pile [fanned] is a hand whose cards
 * this device may not see. It lies in so many [rows]. One in the middle that is its [owner]'s is over that name.
 */
data class Spot(
    val pile: PileView,
    val over: PileView? = null,
    val around: List<Spoke> = emptyList(),
    val chains: List<Chain> = emptyList(),
    val fanned: Boolean = false,
    private val order: HandOrder = HandOrder.RANK,
    private val acesLow: Boolean = false,
    val rows: Int = 1,
    val owner: SeatUi? = null,
    private val deck: Deck = Deck.PLAYING,
) {
    val look: PieceLook get() = pile.kind.look
    private val isAllFaceCards get() = pile.kind == PieceKind.PICTURE_CARD || pile.kind == PieceKind.CARD && deck.isAllFace

    /** Whether no piece of it can lie on another beside it. */
    val isAllFace: Boolean get() = look.isAllFace || isAllFaceCards
    val held: Boolean get() = pile.isHand

    /** Whether a hand needs no room. One of a few cards side by side keeps theirs, as it is never empty for long. */
    val isSpent: Boolean get() = shown.isEmpty() && !isAllFaceCards
    val stacked: Boolean get() = pile.layout == PileLayout.STACK
    val heaped: Boolean get() = pile.layout == PileLayout.HEAP
    val loose: Boolean get() = pile.layout == PileLayout.LOOSE

    /** The positions of the cards that are drawn, in order. A hand is in [order], whatever order its cards came in. */
    val shown: List<Int> = when {
        loose -> pile.pieces.indices.toList().takeLast(LOOSE)
        stacked -> pile.pieces.indices.toList().takeLast(1)
        heaped -> pile.pieces.indices.toList().takeLast(LEANS.size)
        fanned -> pile.pieces.indices.take(FAN)
        held -> pile.pieces.indices.sortedWith(compareBy(order.comparator(acesLow)) { pile.pieces[it] })
        else -> pile.pieces.indices.toList()
    }

    /** How many cards lie side by side in it, or did before they left gaps, of which the first is so wide: a hand lies as one. */
    val places: Int = when {
        held || heaped || loose -> 1
        rows > 1 -> (shown.size + rows - 1) / rows
        else -> maxOf(shown.size + pile.gaps.size, over?.run { pieces.size + gaps.size } ?: 0, 1)
    }
    val firstInCards: Float = when {
        held -> 1 + OVERLAP.start * ((if (isAllFaceCards) shown.size.coerceIn(1, FAN_ROOM) else FAN_ROOM) - 1)
        loose -> 2f
        else -> 1f
    }

    /** An empty pile at a seat is a place to see. In the middle of the table there is just nothing there. */
    val vacant: Boolean get() = pile.pieces.isEmpty() && pile.place == PilePlace.InMiddle

    /** Amid others there is no room for a name. */
    val named: Boolean get() = pile.isNamed && around.isEmpty()

    fun width(card: Dp, step: Dp): Dp = card * firstInCards + step * (places - 1)

    /** How much of it shows from under the pile [over] it, in card widths. */
    val peek: Float get() = if (stacked) STACK_PEEK else PEEK

    val widthInCards: Float get() = maxOf(firstInCards, bounds.width)
    val heightInCards: Float get() = if (over == null) bounds.height else look.aspect + peek

    /** How high its own rows are, in card widths. */
    val high: Float get() = look.aspect + rowStep * (rows - 1)

    /** How far it is from row to row, in card widths. */
    val rowStep: Float get() = if (isAllFaceCards) HEAD else look.aspect + ROWS_APART

    /** As it lies at one of several seats across the table. */
    fun crowded() = copy(rows = if (!isAllFace || shown.size <= MOST_IN_ROW) 1 else if (isAllFaceCards) (shown.size + MOST_IN_ROW - 1) / MOST_IN_ROW else 2)

    /** Where the piece at [index] of those shown lies in several rows: so many steps across and rows down. A last row that is short lies in the middle. */
    fun inRows(index: Int): Offset {
        val row = index / places
        val short = ((row + 1) * places - shown.size).coerceAtLeast(0)

        return Offset(index % places + short / 2f, row.toFloat())
    }

    /** Where the piece at [index] of those that lie loose does, in two rows about the middle of their room, in card widths. */
    fun inHandful(index: Int): Offset {
        val column = index / 2
        val columns = (shown.size + 1) / 2

        return Offset((firstInCards - LOOSE_WIDTH - LOOSE_APART * (columns - 1)) / 2 + LOOSE_APART * (column + index % 2 / 4f), if (shown.size == 1) (1 - LOOSE_WIDTH) / 2 else 0.4f * (index % 2) + 0.05f * (column % 2))
    }

    /** The room it takes with those around it, in card widths from its own middle. */
    val bounds: Rect = (around.map { it.bounds } + chains.map { it.bounds }).fold(centered(Offset.Zero, if (heaped) HeapSize else Size(1f, high)), Rect::around)
}

/**
 * A pile around another: a column of cards, each on the lower part of the one before, which is turned as a whole. It is
 * measured in card widths, from the middle of the other. It is no longer than [most] cards make it.
 */
data class Spoke(val pile: PileView, val direction: Direction, private val most: Int = Int.MAX_VALUE) {
    private val away = Offset(direction.x.toFloat(), direction.y.toFloat()).let { it / it.getDistance() }

    /** In degrees clockwise: the cards' tops are toward the other pile, so that the column grows away from it. */
    val turn: Float = away.clockwise - 180

    val length: Float = CARD_ASPECT + PEEK * (pile.pieces.size.coerceIn(1, most) - 1)

    /** How far down the column a card starts. Where it is squeezed, the first and last cards still show as much as ever. */
    fun start(position: Int): Float = if (position == 0) 0f else PEEK + (length - CARD_ASPECT - PEEK) * (position - 1) / (pile.pieces.size - 2).coerceAtLeast(1)

    // One off a corner starts where it is clear of those on both sides of it, however long they are
    private val nearest = when {
        direction.x == 0 -> CARD_ASPECT / 2 + APART
        direction.y == 0 -> 0.5f + APART
        else -> 0.5f + sqrt(2f) * (0.5f + APART)
    }

    val middle: Offset = away * (nearest + length / 2)

    val bounds: Rect = centered(middle, Size(abs(away.y) + abs(away.x) * length, abs(away.x) + abs(away.y) * length))
}

/** Between a pile and those around it, in card widths. */
private const val APART = 0.12f

/** Which way it points, in degrees clockwise from straight up. */
internal val Offset.clockwise: Float get() = atan2(x, -y) * 180 / PI.toFloat()

internal fun centered(middle: Offset, size: Size) = Rect(middle - size.center, size)

/** The least that holds both. */
internal fun Rect.around(other: Rect) = Rect(minOf(left, other.left), minOf(top, other.top), maxOf(right, other.right), maxOf(bottom, other.bottom))

/**
 * Piles side by side. Those [joined] lie as one row, each as far from the last as the cards within it are, which may lie [clear] of each other.
 * Where it is [roomy], rows give way to the names of squared-up piles.
 */
class Line(val spots: List<Spot>, private val joined: Boolean, clear: Boolean, roomy: Boolean = false) {
    private val allFace = spots.any { it.isAllFace }
    private val clear = clear || allFace
    private val laid = spots.filterNot { it.vacant }
    private val places = laid.sumOf { it.places }
    private val steps = maxOf(places - if (joined) 1 else laid.size, 0)
    private val apart = if (joined) 0 else laid.size - 1
    private val fixed = if (joined) 1f else laid.sum { it.widthInCards }
    private val names = if (roomy && steps > 0) laid.count { it.named } else 0

    /** The widest cards that fit [room], either as far apart as they may lie or overlapping as far as they may. */
    fun widest(room: Dp, overlapping: Boolean): Dp = widest(room, overlapping, fixed).takeIf { names == 0 || it >= NameWidth } ?: min(NameWidth, widest(room - NameWidth * names, overlapping, fixed - names))

    private fun widest(room: Dp, overlapping: Boolean, fixed: Float): Dp = when {
        overlapping && !allFace -> (room - Gap * apart) / (fixed + PEEK * steps)
        clear -> (room - Gap * (apart + steps)) / (fixed + steps)
        else -> (room - Gap * apart) / (fixed + OVERLAP.endInclusive * steps)
    }

    /** How far from card to card within a row, where there is [room]. */
    fun step(room: Dp, card: Dp): Dp = if (steps == 0) card + Gap else min(if (clear) card + Gap else card * OVERLAP.endInclusive, (room - Gap * apart - card * fixed - (NameWidth - card).coerceAtLeast(0.dp) * names) / steps)

    /** How much of a squared-up pile shows from under the next. */
    fun showing(step: Dp, card: Dp): Dp = if (joined) min(step, card) else card

    fun between(step: Dp, card: Dp): Dp = if (joined) step - card else Gap

    val heightInCards: Float get() = spots.maxOf { it.heightInCards }

    /** How high [spot] is. Beside a heap it is as high, to lie level with it. */
    fun heightInCards(spot: Spot): Float = if (spots.any { it.heaped }) heightInCards else spot.heightInCards
}

/** Those of one owner together, over one name. */
internal val List<Spot>.byOwner: List<List<Spot>> get() = groupBy { it.owner ?: it }.values.toList()

/** Piles that lie together: a seat's, or with no [seat] everyone's. One [turned] is read from across the table. */
data class Group(val seat: SeatUi?, val spots: List<Spot>, val joined: Boolean = false, val turned: Boolean = false) {
    fun squeezed(most: Int) = copy(spots = spots.map { spot -> spot.copy(around = spot.around.map { it.copy(most = most) }) })

    /**
     * On so many lines, with those of one owner on the same, unless there are chains among them: those lie on one of their own, so that
     * nothing moves aside as they grow. So does each of several rows of pieces that lie clear of each other, which would look like one,
     * what lies loose at a seat, under its cards, and what everyone plays to in the middle, under what only lies there.
     */
    fun inLines(count: Int, clear: Boolean): List<Line> {
        val (chained, others) = spots.partition { it.chains.isNotEmpty() }
        val lines = when {
            chained.isNotEmpty() -> listOf(chained, others).filter { it.isNotEmpty() }
            seat != null && spots.any { it.loose } -> spots.partition { !it.loose }.toList().filter { it.isNotEmpty() }
            seat == null && spots.any { it.pile.place == PilePlace.InMiddle } -> spots.partition { it.pile.place != PilePlace.InMiddle }.toList().filter { it.isNotEmpty() }
            spots.all { it.isAllFace && it.pile.layout == PileLayout.ROW } -> spots.map(::listOf)
            else -> spots.byOwner.run { chunked(maxOf(ceil(size / count.toFloat()).toInt(), 1)) }.map { it.flatten() }
        }

        return lines.map { Line(it, joined, clear, roomy = seat == null) }
    }
}

private val List<Group>.hasCards get() = any { group -> group.spots.any { it.pile.kind.isCard } }

/** Which piles lie where, as seen from the first seat played on this device: that seat is near, and the others far, in turn. */
class TablePlan(private val view: TableView, seats: List<SeatUi>, order: HandOrder = HandOrder.RANK) {
    val near: SeatUi = seats.firstOrNull { it.here } ?: seats.first()
    private val far = seats.dropWhile { it != near }.drop(1) + seats.takeWhile { it != near }

    /** The far seats' in turn, then any that is nobody's, then the near one's. They lie apart from all the rest. */
    val lanes: List<Lane> = (far + null + near).mapNotNull { seat ->
        val (chains, others) = view.piles.filter { it.id.seat == seat?.seat }.partition { it.isLane }
        val hand = others.firstOrNull().takeIf { seat in far }?.let { Spot(it, fanned = isFanned(seat, it)) }

        chains.firstOrNull()?.let { Lane(it, seat, hand) }
    }
    val wholes: List<PileView> = view.piles.filter { it.isWhole }
    private val piles = view.piles.filter { it.layout != PileLayout.ASIDE && it !in wholes } - lanes.flatMap { listOfNotNull(it.chain, it.hand?.pile) }.toSet()
    val board: Board? = piles.mapNotNull { pile -> (pile.place as? PilePlace.Cell)?.let { it to pile } }.toMap().ifEmpty { null }?.let { Board(it, view.board) }
    private val covers = piles.mapNotNull { pile -> (pile.place as? PilePlace.Over)?.let { it.pile to pile } }.toMap()
    private val around = piles.filter { it.place is PilePlace.Around }.groupBy { (it.place as PilePlace.Around).pile }

    /** In turn from the one that is near. */
    val seats: List<SeatUi> = listOf(near) + far

    val hand: Spot? = piles.firstOrNull { it.id.seat == near.seat && it.isHand }?.let { Spot(it, order = order, acesLow = view.acesLow, deck = view.deck) }

    /** Whether there is no height to spare, for a board and a hand. */
    val isTight: Boolean = board != null && hand != null

    // A sheet of scores or the lanes say who is at the table anyway, and take all the room there is
    private val across = if ((view.sheet != null || lanes.isNotEmpty()) && seats.count { it.here } == 1) emptyList() else far

    // Cards in the middle are what everyone plays to, so they are larger than those that only lie at a seat
    private val abreast = if (across.size > ABREAST && board == null) (across.size + 1) / 2 else across.size
    val farTable = atSeats(across.take(abreast))

    /** A second row of them, if there are too many for one. */
    val farSecond: Strip? = across.drop(abreast).takeIf { it.isNotEmpty() }?.let { atSeats(it) }
    val farMiddle = Strip(far.map { group(it, PilePlace.InMiddle) })
    val shared = Strip(listOf(Group(seat = null, spots(seat = null) { it.place == PilePlace.AtSeat || it.place == PilePlace.InMiddle || it.place is PilePlace.Owned })))
    val nearMiddle = Strip(listOf(group(near, PilePlace.InMiddle)))
    val nearTable = atSeats(listOf(near), isLarge = hand?.isSpent != false)

    /** Whether all that lies at its seat goes beside the hand, which it does along with what lies loose. */
    val isBesideHand: Boolean = hand != null && nearTable.groups.single().spots.any { it.loose }
    val strips: List<Strip> = listOfNotNull(farTable, farSecond, farMiddle, shared, nearMiddle, nearTable.takeUnless { isBesideHand }).filterNot { it.isBare }

    /** The height that a board leaves what lies at the seats. */
    val besideBoard: Dp = if (board == null) 0.dp else listOf(farTable, nearTable).filter { it in strips }.fold(0.dp) { sum, strip -> sum + TableCard * BESIDE_BOARD * strip.heightInCards + Gap }
    val aside: List<PileView> = view.piles.filter { it.layout == PileLayout.ASIDE }

    /** Whether a die or two are all there is to look at. */
    private val isOnlyDice = board == null && strips.flatMap { it.groups }.flatMap { it.spots }.singleOrNull()?.pile?.run { kind.isRolled && pieces.size <= 2 } == true

    /** The widest that cards in the middle can be if [strips] are to fit [height], all told. Dice alone can be wider than any card, if what they come to fits over them. */
    fun middleCard(width: Dp, height: Dp, name: Dp, strips: List<Strip> = this.strips): Dp {
        fun widest(most: Dp, room: Dp) = generateSequence(most) { it - 1.dp }.first { card -> card <= 1.dp || strips.fold(0.dp) { sum, strip -> sum + strip.height(width, name, card) } <= room }

        val most = widest(TableCard, height)

        // They lie in the middle of their strip, so there is as much room under them
        return if (isOnlyDice) max(most, widest(TableCard * 1.9f, height - TallyRoom * 2)) else most
    }

    private fun isFanned(seat: SeatUi?, pile: PileView) = seat?.here == false && pile.isHand && pile.pieces.all { it == null }

    /** Where seats play for chips, what else they have is all there is to see, and is as large as the rest if that fits. */
    private val isAllToSee get() = abreast < ABREAST && piles.any { it.isForChips && it.chips.isNotEmpty() && it.id.seat != null }

    private fun atSeats(seats: List<SeatUi>, isLarge: Boolean = isAllToSee): Strip {
        val groups = seats.map { group(it, PilePlace.AtSeat) }

        return Strip(groups, if (board != null) if (groups.hasCards) CARDS_BESIDE_BOARD else BESIDE_BOARD else if (isLarge) 1f else 1 / NEARER)
    }

    private fun group(seat: SeatUi, place: PilePlace): Group {
        val spots = spots(seat.seat) { it.place == place && it != hand?.pile }.map { spot ->
            val fanned = isFanned(seat, spot.pile)

            if (fanned || seat == near || far.size == 1) spot.copy(fanned = fanned) else spot.crowded()
        }

        return Group(seat, spots, joined = place == PilePlace.InMiddle, turned = seat.here && seat != near)
    }

    private fun spots(seat: Seat?, lies: (PileView) -> Boolean) = piles.filter { it.id.seat == seat && lies(it) }.map { pile ->
        val (chains, spokes) = around[pile.id].orEmpty().map { it to (it.place as PilePlace.Around).direction }.partition { (other, _) -> other.layout == PileLayout.CHAIN }

        val owner = (pile.place as? PilePlace.Owned)?.let { place -> seats.firstOrNull { it.seat == place.seat } }

        Spot(pile, covers[pile.id], spokes.map { (other, direction) -> Spoke(other, direction) }, chains.map { (other, direction) -> Chain(other, direction) }, owner = owner, deck = view.deck)
    }
}

/** Whether the seat played here is drawn beside the table, as on a phone on its side, where under it would leave the table no height. */
fun isBeside(width: Dp, height: Dp): Boolean = width > height && height < 480.dp

/** What the table keeps that is [seat]'s, or with no seat the whole table's, each as words that no line is broken within. */
fun TableView.factsOf(seat: Seat?): List<String> =
    facts.filter { if (seat == null) it.seats.isEmpty() else seat in it.seats }.map { "${it.label} ${it.value}".trim().replace(' ', UNBROKEN) }

/** How far the card at [position] lies to the right of its place, in card widths, and so how far up, and how far turned clockwise. */
fun PileView.lean(position: Int): Float = if (isThrown) LEANS[position % LEANS.size] else 0f

/** Whether its cards lie one on another, and not over all of a cell. */
internal val PileView.isThrown get() = layout == PileLayout.HEAP && place !is PilePlace.Cell

/** Whether it is a chain with nothing to go out from. */
private val PileView.isLane get() = layout == PileLayout.CHAIN && place !is PilePlace.Around

private val PileView.isHand get() = layout == PileLayout.SPREAD && id.seat != null

/** On so many [lines], with no pile around another longer than [most] cards make it. */
data class Fit(val lines: Int, val card: Dp, val most: Int = Int.MAX_VALUE)

/** [groups] side by side across the table, in cards of one size: at the widest, [scale] times that of a card in the middle. */
class Strip(val groups: List<Group>, private val scale: Float = 1f) {
    private val laid = groups.filter { it.spots.isNotEmpty() }
    val isBare: Boolean get() = laid.isEmpty()
    val hasCards: Boolean get() = laid.hasCards

    // Beside other piles, one whose cards lay clear of each other would look like several. Those joined look like one as it is
    private val clear = laid.sumOf { if (it.joined) 1 else it.spots.size } <= 1

    // In order of preference: far from each other, and on few lines
    private fun ways(most: Int) = listOf(false, true).flatMap { overlapping -> (1..(laid.maxOfOrNull { it.spots.size } ?: 0)).map { Way(it, overlapping, most) } }

    private val longest = laid.flatMap { it.spots }.flatMap { it.around }.maxOfOrNull { it.pile.pieces.size } ?: 0
    private val unsqueezed = ways(Int.MAX_VALUE)
    private val ways = unsqueezed + (longest - 1 downTo SHORTEST).flatMap(::ways)

    /** How high its tallest pile is, in card widths. */
    val heightInCards: Float get() = laid.flatMap { it.spots }.maxOf { it.heightInCards }

    /** The room each group has. */
    fun room(width: Dp): Dp = (width - Gap * 2 * (groups.size - 1)) / groups.size

    fun lines(group: Group, count: Int, most: Int = Int.MAX_VALUE): List<Line> = group.squeezed(most).inLines(count, clear)

    /** What leaves its cards widest if names are [name] high. They overlap before they shrink. */
    fun fit(width: Dp, height: Dp, name: Dp, middle: Dp): Fit =
        readable({ it.card }) { ways -> ways.map { Fit(it.lines, minOf(it.across(room(width)), it.down(height, name), middle * scale).coerceAtLeast(1.dp), it.most) }.maxBy { it.card } }

    /** The least height that leaves its cards as wide as they can be. */
    fun height(width: Dp, name: Dp, middle: Dp): Dp =
        readable({ it.first }) { ways -> ways.map { way -> min(way.across(room(width)), middle * scale).let { it to way.height(it, name) } }.sortedBy { it.second }.maxBy { it.first } }.second

    /** The [best] of the ways that squeeze nothing, or of them all where that leaves a [card] too narrow. */
    private fun <T> readable(card: (T) -> Dp, best: (List<Way>) -> T): T = best(unsqueezed).takeIf { card(it) >= Readable } ?: best(ways)

    private inner class Way(val lines: Int, private val overlapping: Boolean, val most: Int) {
        private val groups = laid.map { lines(it, lines, most) }

        fun across(room: Dp): Dp = groups.minOf { lines -> lines.minOf { it.widest(room, overlapping) } }

        fun down(height: Dp, name: Dp): Dp = groups.minOf { (height - it.words(name)) / it.heightInCards }

        fun height(card: Dp, name: Dp): Dp = groups.maxOf { it.words(name) + card * it.heightInCards }
    }

    private fun List<Line>.words(name: Dp) = Gap * (size - 1) + name * count { line -> line.spots.any { it.named || it.owner != null } }

    private val List<Line>.heightInCards get() = sum { it.heightInCards }
}

private fun <T> List<T>.sum(of: (T) -> Float): Float = fold(0f) { sum, each -> sum + of(each) }
