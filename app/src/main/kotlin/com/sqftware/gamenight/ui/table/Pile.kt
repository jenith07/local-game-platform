package com.sqftware.gamenight.ui.table

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.round
import com.sqftware.gamenight.R
import com.sqftware.gamenight.table.Die
import com.sqftware.gamenight.table.PieceKind
import com.sqftware.gamenight.table.PiecePlace
import com.sqftware.gamenight.table.PileId
import com.sqftware.gamenight.table.PileLayout
import com.sqftware.gamenight.table.PilePlace
import com.sqftware.gamenight.table.PileView
import com.sqftware.gamenight.table.Shade
import com.sqftware.gamenight.ui.pieces.ChipStacks
import com.sqftware.gamenight.ui.pieces.look
import com.sqftware.gamenight.ui.theme.LocalTableColors

/** How far a picked card stands out of its pile. */
internal val Lift = 10.dp

/** The ring around what can be touched, drawn twice as heavy around a card that is picked. */
internal val Ring = 2.dp

fun pileTag(id: PileId) = "pile:${id.name}:${id.seat?.index ?: "table"}"

fun pieceTag(id: PileId, position: Int) = "piece:${id.name}:${id.seat?.index ?: "table"}:$position"

/** What a squared-up [pile] shows: its top piece, over the one that was until that lands. */
internal fun Flight.topOf(pile: PileView): List<Int> {
    val landed = if (isUnderWay) pile.pieces.indices.lastOrNull { !isArriving(PiecePlace(pile.id, it)) } else null

    return listOfNotNull(landed, pile.pieces.indices.lastOrNull()).distinct()
}

/** A pile in its place, with any that lie over it or around it, in so much [height], and the name of one that is squared up, of which so much is [showing]. */
@Composable
fun SpotPiles(spot: Spot, owner: SeatUi?, touches: Map<PileId, Touch>, card: Dp, height: Dp, step: Dp, showing: Dp) {
    if (spot.vacant && spot.pile.id !in touches) {
        // Still there to be read out, which takes a size
        Box(Modifier.size(1.dp).pile(spot.pile, owner, touch = null, card))
        return
    }

    val width = spot.width(card, step)
    val flight = LocalFlight.current

    @Composable
    fun Row(pile: PileView, positions: List<Int>, modifier: Modifier) {
        val places = pile.places

        fun Density.at(index: Int) = when {
            spot.loose -> spot.inHandful(index) * card.toPx()
            spot.stacked || spot.heaped -> Offset.Zero
            spot.rows > 1 -> spot.inRows(index).let { Offset((step * it.x).toPx(), (card * spot.rowStep * it.y).toPx()) }
            else -> Offset((step * places[index]).toPx(), 0f)
        }

        PilePieces(pile, positions, owner, touches[pile.id], card, modifier.size(width, card * spot.high), countedIn = if (spot.loose) width else showing.takeIf { spot.stacked && spot.look.isCounted }, at = { at(it) })
    }

    @Composable
    fun Own(modifier: Modifier = Modifier) = Row(spot.pile, if (spot.stacked) flight.topOf(spot.pile) else spot.shown, modifier.slot(spot.pile, card))

    if (spot.chains.isNotEmpty()) {
        Chains(spot, owner, touches, card) { Own(it) }
        return
    }

    if (spot.around.isNotEmpty()) {
        Box(Modifier.size(card * spot.widthInCards, card * spot.heightInCards), Alignment.Center) {
            fun at(middle: Offset) = (middle - spot.bounds.center).let { Modifier.absoluteOffset(card * it.x, card * it.y) }

            Own(at(Offset.Zero))
            for (spoke in spot.around) {
                // As long as it is, whatever room there would be for it unturned
                val column = at(spoke.middle).rotate(spoke.turn).requiredSize(card, card * spoke.length).slot(spoke.pile, card)

                PilePieces(spoke.pile, spoke.pile.pieces.indices.toList(), owner, touches[spoke.pile.id], card, column, countedIn = null, at = { Offset(0f, (card * spoke.start(it)).toPx()) })
            }
        }
        return
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(max(width, card * spot.widthInCards), height), if (spot.over == null) Alignment.Center else Alignment.TopStart) {
            if (spot.held) {
                Hand(spot, owner, touches[spot.pile.id], card, width)
            } else {
                Own()
            }

            spot.over?.let { over ->
                // With no cards of its own it must not lie in the way of those under it
                val clear = over.pieces.isEmpty() && over.id !in touches

                Row(over, over.pieces.indices.toList(), Modifier.padding(top = card * if (clear) spot.look.aspect else spot.peek))
            }
        }

        if (spot.named) {
            // On a heap there is no telling where a count would be clear of its cards
            val count = spot.pile.pieces.size.takeIf { spot.heaped && it > 1 }

            Text(listOfNotNull(spot.pile.label, count).joinToString(" "), Modifier.wrapContentSize(unbounded = true).readOutWithItsPile(), style = MaterialTheme.typography.pileName, softWrap = false)
        }
    }
}

/** The chains that go out from a pile, and [middle], which draws the pile itself. */
@Composable
private fun Chains(spot: Spot, owner: SeatUi?, touches: Map<PileId, Touch>, card: Dp, middle: @Composable (Modifier) -> Unit) {
    val corner = Offset(0.5f, spot.look.aspect / 2)

    // In any language, or the halves that touch would not be those that match
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(Modifier.size(card * spot.widthInCards, card * spot.heightInCards)) {
            fun at(middle: Offset) = (middle - spot.bounds.topLeft - corner).let { Modifier.offset(card * it.x, card * it.y) }

            middle(at(Offset.Zero))
            for (chain in spot.chains) {
                val touch = touches[chain.pile.id]

                if (chain.pile.pieces.isEmpty()) {
                    val place = at(chain.first.middle).rotate(chain.first.turn).size(card, card * spot.look.aspect)

                    Box((if (touch == null) place else place.slot(chain.pile, card)).pile(chain.pile, owner, touch, card))
                } else {
                    PilePieces(chain.pile, chain.pile.pieces.indices.toList(), owner, touch, card, Modifier.matchParentSize(), countedIn = null, turn = { chain.laid[it].turn }, at = {
                        (chain.laid[it].middle - spot.bounds.topLeft - corner) * card.toPx()
                    })
                }
            }
        }
    }
}

/** The outline of a piece, where there is none but a pile has its place. */
@Composable
private fun Modifier.slot(pile: PileView, card: Dp): Modifier =
    if (pile.pieces.isEmpty() && pile.label.isNotEmpty()) border(1.dp, LocalTableColors.current.slot, RoundedCornerShape(card * pile.kind.look.corner)) else this

/** A pile's cards at these [positions] in it, the first of them lying [at] 0 with its [turn], and so on. */
@Composable
fun PilePieces(pile: PileView, positions: List<Int>, owner: SeatUi?, touch: Touch?, card: Dp, modifier: Modifier, countedIn: Dp?, turn: (Int) -> Float = { 0f }, at: Density.(Int) -> Offset) {
    Box(modifier.pile(pile, owner, touch, card)) {
        positions.forEachIndexed { index, position ->
            // As large as ever, even where there is only room for it turned
            PilePiece(pile, position, if (pile.layout == PileLayout.LOOSE) card * LOOSE_WIDTH else card, touch, Modifier.offset { at(index).round() }.wrapContentSize(Alignment.TopStart, unbounded = turn(index) != 0f).rotate(turn(index)))
            pile.counts.getOrNull(position)?.takeIf { it > 1 }?.let { Count(it, Modifier.offset { at(index).round() }.offset(Gap, -Gap).width(card)) }
        }

        when {
            countedIn == null -> Unit
            pile.pieces.lastOrNull() is Die -> CountBeside(pile.pieces.size, Modifier.align(Alignment.CenterStart))
            pile.pieces.size > 1 -> Count(pile.pieces.size, Modifier.width(countedIn).readOutWithItsPile())
        }

        // Two large dice leave it no room at their side
        if (pile.kind == PieceKind.CARD) FootTally(pile.tally, card, Modifier.align(Alignment.BottomCenter)) else Tally(pile.tally, above = card > TableCard)
        if (!pile.isForChips) {
            Stake(pile, owner, card, Modifier.align(Alignment.BottomStart))
        } else if (pile.chips.isNotEmpty()) {
            ChipStacks(pile.chips, card * CHIP, card, Modifier.align(Alignment.Center).testTag(chipsTag(pile.id)))
        }
    }
}

/** What a pile is to a touch and to a screen reader, which is told whose it is, since every seat has one of the same name. */
@Composable
fun Modifier.pile(pile: PileView, owner: SeatUi?, touch: Touch?, card: Dp): Modifier {
    // A pile whose game gives it no name is only counted
    val holds = pluralStringResource(pile.kind.look.described, pile.pieces.size, pile.label, pile.pieces.size).removePrefix(", ")
    val described = if (owner == null) holds else stringResource(R.string.pile_owned, owner.name, holds)

    val drawn = testTag(pileTag(pile.id)).drawnAs(pile.id)
    if (pile.isAmongOthers) return drawn

    return drawn
        // Read out as one thing, with the faces it shows, unless its cards are to be picked one by one
        .semantics(mergeDescendants = touch !is Touch.Pieces) { contentDescription = described }
        .then(if (touch is Touch.Whole) Modifier.touched(touch, pile, card) else Modifier)
}

@Composable
private fun Modifier.touched(whole: Touch.Whole, pile: PileView, card: Dp): Modifier {
    val picked = stringResource(R.string.piece_picked)

    // A heap can be touched wherever its cards may lie, though it counts as no larger than one
    val touching = if (pile.ringedCard != null) {
        Modifier
            .requiredSize(card * HeapSize.width, card * HeapSize.height)
            .clickable(interactionSource = null, indication = null, onClick = whole.onTouch)
            .wrapContentSize()
            .size(card, card * pile.kind.look.aspect)
    } else {
        Modifier.clickable(onClick = whole.onTouch)
    }

    return offset(y = if (whole.lifted) -Lift else 0.dp)
        .then(if (pile.isWashed) Modifier.washed() else if (pile.ringedCard == null && !pile.isUnringed) Modifier.ringed(whole, pile, card) else Modifier)
        .semantics { if (whole.lifted) stateDescription = picked }
        .then(touching)
}

@Composable
private fun Modifier.ringed(whole: Touch.Whole, pile: PileView, card: Dp): Modifier {
    if (!whole.isRinged) return this

    val isSquare = pile.place is PilePlace.Cell && pile.layout == PileLayout.STACK
    // A hollow is as round as can be
    val corner = if (pile.place is PilePlace.Cell && pile.layout == PileLayout.HEAP) 3f else pile.kind.look.corner

    return ringed(if (whole.lifted) Ring * 2 else Ring, LocalTableColors.current.playable, card * corner, inset = if (isSquare) card * (1 / IN_SQUARE - 1) / 2 else 0.dp)
}

/** Plain to see on any floor. */
private val Wash = Color(0xF2FFB300)
private val WashEdge = Color(0xFF4A2A00)

private fun Modifier.washed() = background(Wash).border(1.5.dp, WashEdge)

/** The card that is ringed for the whole of its pile. A heap lies every which way and a chain turns back, and no ring goes around it. */
private val PileView.ringedCard: Int? get() = pieces.indices.lastOrNull().takeIf { isThrown || isAmongOthers }

/** Whether nothing around it shows that it can be touched: the front of an upright board does, in a tray, along a printed edge, on a board of lines or among cards to choose from so can all the others, and a peg in its hole is only taken back. */
private val PileView.isUnringed get() = (place as? PilePlace.Cell)?.run { isUpright || shade.plastic != null || shade == Shade.PRINTED || shade == Shade.CHOICE || shade == Shade.CROSSING || shade == Shade.PEGHOLE && pieces.isNotEmpty() } == true

/** Whether all of it shows that it can be touched: a ring would fill so small a space. */
private val PileView.isWashed get() = (place as? PilePlace.Cell)?.run { shade == Shade.BARE && columns * rows == 1 } == true && !kind.isCard

/** Whether there may be pieces of other piles between its own, so that each of those is touched and read out for the whole of it. */
private val PileView.isAmongOthers get() = layout == PileLayout.CHAIN && place is PilePlace.Around && pieces.isNotEmpty()

/** The piece at [position] in [pile]. Where pieces are picked, one that no play holds is dimmed. */
@Composable
fun PilePiece(pile: PileView, position: Int, width: Dp, touch: Touch?, modifier: Modifier = Modifier) {
    val piece = pile.pieces[position]
    val offer = (touch as? Touch.Pieces)?.offer
    val playable = offer?.canPlay(pile.id, position) == true
    val lift = if (offer?.isPicked(pile.id, position) == true) Lift else 0.dp
    val lean = pile.lean(position)
    val tumble = rememberTumble(pile, position)
    val turning = rememberTurning(pile, position)
    val face = turning?.faceOf(piece) ?: piece
    // A column or a tower is read out by its count and its top piece, and what is strewn about by its count
    val under = pile.place is PilePlace.Cell && when (pile.layout) {
        PileLayout.ROW, PileLayout.SPREAD -> false
        PileLayout.HEAP -> true
        else -> position < pile.pieces.lastIndex
    }
    val step = tumble?.step ?: 0

    pile.kind.look.Face(
        face,
        width,
        modifier
            .offset(width * lean, width * lean * -0.8f - lift)
            .drawnAs(PiecePlace(pile.id, position))
            .testTag(pieceTag(pile.id, position))
            .then(if (offer?.canTouch(pile.id, position) == true) Modifier.picking(touch, pile, position, width) else Modifier)
            .then(if (touch is Touch.Whole && pile.isAmongOthers) Modifier.clickable(onClick = touch.onTouch) else Modifier)
            .rotate(lean * 60)
            .then(tumble?.motion ?: turning?.motion ?: Modifier)
            .then(if (touch is Touch.Whole && position == pile.ringedCard) Modifier.ringed(touch, pile, width) else Modifier),
        // A back says nothing its pile's count does not, unless it is to be picked
        speaks = step == 0 && face == piece && (piece != null || playable) && !under,
        // On a board a ring tells what can be picked, and the pieces under that one are its own
        dimmed = position in pile.faded || offer != null && !playable && pile.place !is PilePlace.Cell,
        step,
    )
}

@Composable
private fun Modifier.picking(pieces: Touch.Pieces, pile: PileView, position: Int, width: Dp): Modifier {
    val picked = pieces.offer.isPicked(pile.id, position)
    val state = stringResource(if (picked) R.string.piece_picked else R.string.piece_can_be_picked)
    val touching = stringResource(if (picked) R.string.piece_put_back else R.string.piece_pick)

    return ringed(if (picked) Ring * 2 else Ring, LocalTableColors.current.playable, width * pile.kind.look.corner)
        .semantics {
            stateDescription = state
            onClick(touching, action = null)
        }
        .toggleable(value = picked, role = Role.Checkbox, onValueChange = { pieces.onTouch(position) })
}

/** Drawn outside, so that it hides nothing, such as the rank in a card's corner, but for an [inset]. */
internal fun Modifier.ringed(width: Dp, color: Color, corner: Dp, inset: Dp = 0.dp): Modifier = drawBehind {
    val stroke = width.toPx()
    val out = stroke - inset.toPx() * 2

    // With a dark edge, to be seen on anything light
    for ((ink, thickness) in listOf(Color.Black.copy(alpha = 0.4f) to stroke + 2.dp.toPx(), color to stroke)) {
        drawRoundRect(
            ink,
            topLeft = Offset(-out / 2, -out / 2),
            size = Size(size.width + out, size.height + out),
            cornerRadius = CornerRadius(corner.toPx() + stroke / 2),
            style = Stroke(thickness),
        )
    }
}

/** For words on screen that a pile's own description says too. */
internal fun Modifier.readOutWithItsPile() = semantics { hideFromAccessibility() }

/** How many pieces one stands for, to the left of it. */
@Composable
private fun CountBeside(pieces: Int, modifier: Modifier) {
    val beside = Modifier.offset(-Gap).width(0.dp).wrapContentWidth(Alignment.End, unbounded = true)

    Text(stringResource(R.string.dice_count, pieces), modifier.then(beside).readOutWithItsPile(), style = MaterialTheme.typography.headlineLarge, softWrap = false)
}

/** How many cards a pile holds. On cards too small for it, it stands out past them. */
@Composable
private fun Count(cards: Int, modifier: Modifier) {
    Text(
        cards.toString(),
        modifier
            .wrapContentSize(Alignment.TopEnd, unbounded = true)
            .padding(2.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(horizontal = 6.dp, vertical = 1.dp),
        style = MaterialTheme.typography.pileName,
        softWrap = false,
    )
}
