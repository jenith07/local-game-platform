package com.sqftware.gamenight.ui.table

import android.animation.ValueAnimator
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.sqftware.gamenight.R
import com.sqftware.gamenight.table.Move
import com.sqftware.gamenight.table.Notice
import com.sqftware.gamenight.table.ColorCard
import com.sqftware.gamenight.table.PieceKind
import com.sqftware.gamenight.table.Print
import com.sqftware.gamenight.table.PileView
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.SideScore
import com.sqftware.gamenight.table.Sound
import com.sqftware.gamenight.table.Suit
import com.sqftware.gamenight.table.TableView
import com.sqftware.gamenight.ui.pieces.look
import com.sqftware.gamenight.ui.HowToPlayMark
import com.sqftware.gamenight.ui.LocalWording
import com.sqftware.gamenight.ui.Mark
import com.sqftware.gamenight.ui.Wording
import com.sqftware.gamenight.ui.pieces.ColorsMark
import com.sqftware.gamenight.ui.pieces.LocalDeck
import com.sqftware.gamenight.ui.pieces.SuitMark
import com.sqftware.gamenight.ui.theme.LocalTableColors
import kotlin.math.min

/** A card in a hand that has room for it is this much wider than one on the table may be, and one at another player's seat as much narrower. */
internal const val NEARER = 1.4f

/** The room that the way to read how to play takes of the table's corner. */
private val Corner = 26.dp

/** As much of a tablet as a table takes, in the middle of it: cards are no larger there, and would only lie farther apart. */
private val Widest = 640.dp
private val Tallest = 960.dp

/** Beside a board, a seat across the table that is narrower than this has as much height for what is said of it. */
private val Crowded = 60.dp

/** The height a sheet of scores, a board or lanes leave what else is in the middle of the table. */
private val MiddleRoom = 76.dp

/** Beside a board, what a card in a hand is at least as wide as, and the height that it and the hand leave all else. */
private val HandCard = 48.dp
private val AroundBoard = 250.dp

/** The width of what lies beside a hand. */
private val BesideHand = 80.dp

/** How far that is drawn out into the table's margin, to be clear of the line under the names. */
private val Out = 8.dp

/** Any game's table, in strips from the far side of it to the near one, with the hand in [order]. */
@Composable
fun GameTable(
    ui: TableUi,
    onMove: (Seat, Move) -> Unit,
    modifier: Modifier = Modifier,
    onHowToPlay: (() -> Unit)? = null,
    order: HandOrder = HandOrder.RANK,
    onOrder: ((HandOrder) -> Unit)? = null,
    onNotebook: (() -> Unit)? = null,
    animated: Boolean = ValueAnimator.areAnimatorsEnabled(),
) = CompositionLocalProvider(LocalFlight provides rememberFlight(ui.view, animated), LocalDeck provides ui.view.deck) {
    val plan = TablePlan(ui.view, ui.seats, order)
    val touches = rememberTouches(ui, onMove)

    @Composable
    fun Controls(seat: SeatUi, modifier: Modifier = Modifier, mark: @Composable () -> Unit = {}) =
        ControlRow(seat, ui, touches.offers.getValue(seat.seat), { touches.onMove(seat.seat, it) }, { touches.onChoose(seat.seat, it) }, { touches.onKey(seat.seat, it) }, hasFacts = ui.view.facts.any { !plan.isTight || seat.seat in it.seats } && plan.lanes.isEmpty(), modifier, mark)

    @Composable
    fun FarSeats(strip: Strip, corner: Dp = 0.dp, most: Int = Int.MAX_VALUE) {
        if (strip.groups.isEmpty()) {
            Spacer(Modifier.height(corner))
            return
        }

        val groups = strip.groups
        val lines = minOf(ui.view.linesOver(strip), most)
        // No wider than over the first row, which has more seats, so that what is said over both is as large
        val share = groups.size / plan.farTable.groups.size.toFloat()

        Row(horizontalArrangement = Arrangement.spacedBy(Gap * 2)) {
            for (group in groups) {
                val seat = checkNotNull(group.seat)
                // Clear of the corner, and a name alone still in the middle
                val clear = Modifier.padding(start = if (groups.size == 1 && !seat.here) corner else 0.dp, end = if (group == groups.last()) corner else 0.dp)

                val point = touches.offers.getValue(plan.near.seat).run { points[seat.seat]?.takeIf(::isLive) }

                if (seat.here) Controls(seat, Modifier.weight(1f).then(clear).turned(group.turned)) else FarSeat(seat, ui.view, lines, share, clear, point?.let { { touches.onMove(plan.near.seat, it) } }, Modifier.weight(1f))
            }
        }
    }

    @Composable
    fun NearSeat(width: Dp, tallest: Dp) {
        Controls(plan.near) {
            onNotebook?.let { NotebookMark(it) }
            if (plan.hand?.pile?.kind == PieceKind.CARD && ui.view.deck !in Print.sheets && onOrder != null) {
                OrderMark(order.other, plan.hand.pile.pieces.any { it is ColorCard }, onOrder)
            }
        }
        plan.hand?.let {
            if (it.look.isAllFace) {
                Rack(it, plan.near, touches.piles[it.pile.id], width, tallest)
                return@let
            }

            val room = if (plan.isBesideHand) width - BesideHand else width
            val largest = min(TableCard * NEARER, max(tallest / it.look.aspect, HandCard))
            val (smallest, apart) = if (it.isAllFace) HandCard to SIDE_BY_SIDE.endInclusive else TableCard to OVERLAP.start
            val card = if (it.isSpent) 1.dp else handCard(it.shown.size, room - HandMargin * 2, smallest, largest, apart)

            Row(verticalAlignment = Alignment.Bottom) {
                if (plan.isBesideHand) {
                    Band(plan.nearTable, touches.piles, name = 0.dp, TableCard, Modifier.size(BesideHand, card * it.look.aspect), Alignment.BottomCenter)
                }
                Hand(it, plan.near, touches.piles[it.pile.id], card, room)
            }
        }
    }

    BoxWithConstraints(modifier.fillMaxSize(), Alignment.Center) {
        val beside = isBeside(maxWidth, maxHeight)

        BoxWithConstraints(Modifier.sizeIn(maxWidth = if (beside) Dp.Infinity else Widest, maxHeight = Tallest).fillMaxSize().padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = Gap)) {
            if (beside) {
                // A hand needs all the width that a board leaves it
                val side = max(maxWidth * 2 / 5, if (plan.board == null || plan.hand == null) 0.dp else maxWidth - Gap * 4 - plan.board.width(maxHeight))

                Row(horizontalArrangement = Arrangement.spacedBy(Gap * 4)) {
                    if (plan.board == null) {
                        Column(Modifier.weight(1f), Arrangement.spacedBy(Gap)) {
                            AmongTheCards {
                                FarSeats(plan.farTable)
                                Strips(plan, plan.strips - plan.nearTable, board = null, ui, touches, Modifier.weight(1f)) { FarSeats(it) }
                            }
                        }
                    } else {
                        BoardCells(plan.board, ui.seats, touches.piles, Modifier.weight(1f).fillMaxHeight())
                    }
                    Column(Modifier.width(side), Arrangement.spacedBy(Gap)) {
                        AmongTheCards {
                            if (plan.board == null) {
                                Box(Modifier.weight(1f), Alignment.BottomCenter) {
                                    if (plan.nearTable in plan.strips) {
                                        Band(plan.nearTable, touches.piles, MaterialTheme.typography.pileName.height(), TableCard, Modifier, Alignment.BottomCenter)
                                    }
                                }
                            } else {
                                // All but the board, which needs all the height there is
                                FarSeats(plan.farTable, Corner, most = if (plan.farTable.room(side) < Crowded) (Crowded / MaterialTheme.typography.smallPrint.height()).toInt() else 2)
                                Strips(plan, plan.strips, board = null, ui, touches, Modifier.weight(1f)) { FarSeats(it) }
                            }
                        }
                        NearSeat(side, tallest = this@BoxWithConstraints.maxHeight / if (plan.board == null) 3f else 5 * min(LocalDensity.current.fontScale, 1.3f))
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(Gap)) {
                    AmongTheCards {
                        FarSeats(plan.farTable, Corner)
                        Strips(plan, plan.strips, plan.board, ui, touches, Modifier.weight(1f)) { FarSeats(it) }
                    }
                    NearSeat(this@BoxWithConstraints.maxWidth, tallest = this@BoxWithConstraints.run { if (plan.hand?.look?.isAllFace == false && plan.isTight) min(maxHeight / 5, maxHeight - maxWidth - AroundBoard) else maxHeight / 5 })
                }
            }

            onHowToPlay?.let { AmongTheCards { HowToPlayMark(it, Modifier.align(Alignment.TopEnd).offset(Out, -Out)) } }
        }

        Flying(LocalFlight.current, ui.view)
    }
}

@Composable
private fun OrderMark(to: HandOrder, colored: Boolean, onOrder: (HandOrder) -> Unit) = when (to) {
    HandOrder.RANK -> Mark(stringResource(if (colored) R.string.table_by_number else R.string.table_by_rank), { onOrder(to) }) { Text("2·3", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.labelSmall) }
    HandOrder.SUIT -> Mark(stringResource(if (colored) R.string.table_by_color else R.string.table_by_suit), { onOrder(to) }) {
        if (colored) ColorsMark(Modifier.size(16.dp)) else SuitMark(Suit.SPADES, LocalContentColor.current, 14.dp)
    }
}

/** The width of a piece below which there is no telling what it is. */
private val Smallest = 12.dp

/** How many lines what is said of a seat has over [strip]: the more seats there are, the less width each has. A printed board needs the room. */
private fun TableView.linesOver(strip: Strip) = if (facts.isEmpty()) 1 else if (board != null) 2 else strip.groups.size / 2 + 1

/** How a seat's name, what is said of it or of the table, and a pile's name are written. */
internal val Typography.seatName get() = titleMedium.copy(lineHeight = 20.sp)
internal val Typography.smallPrint get() = seatName
internal val Typography.pileName get() = labelMedium

/** What a seat can do, of which two lines fit under its name without moving the table. */
internal val Typography.hint get() = labelLarge.copy(lineHeight = 18.sp)

/** Of one line. */
@Composable
internal fun TextStyle.height(): Dp = with(LocalDensity.current) { lineHeight.toDp() }

/** The cards in [strips], and any [board] amid them, with what is said of them, and the [seats] of a second row across the table. Each strip has the height its cards need, and what is over is shared out. */
@Composable
private fun Strips(plan: TablePlan, strips: List<Strip>, board: Board?, ui: TableUi, touches: Touches, modifier: Modifier, seats: @Composable (Strip) -> Unit) {
    val type = MaterialTheme.typography
    val name = type.pileName.height()
    val print = type.smallPrint.height()

    // A board and a hand have no height to spare for a line that is never used
    val hasFacts = ui.view.facts.any { it.seats.isEmpty() || !plan.isTight }

    BoxWithConstraints(modifier) {
        val lines = plan.aside.size + if (hasFacts) 1 else 0
        val seated = plan.farSecond?.let { type.seatName.height() + print * ui.view.linesOver(it) + Gap } ?: 0.dp
        val said = type.titleMedium.height() + print * lines + Gap * (strips.size + lines) + seated
        val room = maxHeight - said - Gap - if (plan.shared in strips) MiddleRoom else 0.dp
        val sheet = ui.view.sheet?.let { it.height(plan.seats.size, maxWidth, room) + Gap } ?: 0.dp
        val wholes = Wholes(plan.wholes, maxWidth, room)
        val boarded = board?.let { it.height(maxWidth, room - plan.besideBoard) + Gap } ?: 0.dp
        val lanes = if (plan.lanes.isEmpty()) 0.dp else lanesHeight(plan.lanes.size, room) + Gap
        val middle = plan.middleCard(maxWidth, maxHeight - said - sheet - wholes.height - boarded - lanes, name, strips)
        val (ours, theirs) = ui.view.scores.partition { plan.near.seat in it.side }

        Column(Modifier.fillMaxSize(), Arrangement.spacedBy(Gap, Alignment.CenterVertically)) {
            @Composable
            fun Across(strip: Strip, alignment: Alignment, ours: List<SideScore> = emptyList(), theirs: List<SideScore> = emptyList()) {
                // Beside a board there may be no room for any but cards, which are in play
                if (strip in strips && (plan.board == null || strip.hasCards || middle >= Smallest)) {
                    Row(Modifier.weight(strip.height(this@BoxWithConstraints.maxWidth, name, middle).value), verticalAlignment = Alignment.CenterVertically) {
                        ours.forEach { ScoreCards(it, ours = true, name) }
                        Band(strip, touches.piles, name, middle, Modifier.weight(1f).fillMaxHeight(), alignment)
                        theirs.forEach { ScoreCards(it, ours = false, name) }
                    }
                }
            }

            ui.view.sheet?.let { ScoreSheet(it, plan.seats, Modifier.height(sheet - Gap), touches) }
            if (plan.lanes.isNotEmpty()) {
                Lanes(plan.lanes, ui.view, touches.piles, Modifier.height(lanes - Gap))
            }
            Across(plan.farTable, Alignment.TopCenter)
            plan.farSecond?.let {
                seats(it)
                Across(it, Alignment.TopCenter)
            }
            Across(plan.farMiddle, Alignment.BottomCenter)
            if (plan.wholes.isNotEmpty()) wholes.Draw(ui, touches, Modifier.align(Alignment.CenterHorizontally))
            board?.let { BoardCells(it, ui.seats, touches.piles, Modifier.fillMaxWidth().height(boarded - Gap)) }
            Across(plan.shared, Alignment.Center, ours, theirs)
            Words(ui.view.notice, ui.seats, Modifier.alpha(if (plan.board == null || LocalFlight.current.isSeen) 1f else 0f))
            if (hasFacts) {
                SmallPrint(ui.view.factsOf(seat = null), Modifier.fillMaxWidth())
            }
            plan.aside.forEach { Aside(it) }
            Across(plan.nearMiddle, Alignment.TopCenter)
            Across(plan.nearTable, Alignment.BottomCenter)
        }
    }
}

/**
 * Words that share the table with the cards. A table is read by its cards, which are as large as there is room for, so
 * a player's font scale enlarges these only so far.
 */
@Composable
fun AmongTheCards(content: @Composable () -> Unit) {
    val device = LocalDensity.current

    CompositionLocalProvider(LocalDensity provides Density(device.density, min(device.fontScale, 1.3f)), content)
}

/** What the game has to say, in room kept for it, so that nothing shifts as it comes and goes. What is cheered is as large as it can be on one line. */
@Composable
private fun Words(notice: Notice?, seats: List<SeatUi>, modifier: Modifier) {
    val words = notice?.about(seats.firstOrNull { it.seat == notice.seat }?.name, LocalWording.current).orEmpty()
    val style = MaterialTheme.typography.titleMedium
    val cheered = notice?.sound == Sound.CHEER

    Text(
        words,
        modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }.then(if (cheered) Modifier.bumped(words) else Modifier),
        color = if (cheered) LocalTableColors.current.playable else Color.Unspecified,
        style = style,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = if (cheered) 1 else Int.MAX_VALUE,
        autoSize = if (cheered) TextAutoSize.StepBased(style.fontSize * 0.6f, style.lineHeight * 0.85f) else null,
    )
}

/** A count of cards that have left play, whose line is kept before there are any. */
@Composable
private fun Aside(pile: PileView) {
    SmallPrint(if (pile.pieces.isEmpty()) emptyList() else listOf(stringResource(R.string.table_aside, pile.label, pile.pieces.size)), Modifier.fillMaxWidth().testTag(pileTag(pile.id)))
}

private val suits = Regex("[${Suit.entries.joinToString("") { "${it.symbol}" }}]")

/** With its suits as plain type: a phone's own emoji for the black ones hardly shows on the felt. */
fun String.withPlainSuits(): String = replace(suits, "$0\uFE0E")

/** A notice as it is said in [wording]: of the player called [name], when it is about one. */
fun Notice.about(name: String?, wording: Wording): String = listOfNotNull(name, wording.of(text).withPlainSuits()).joinToString(" ")
