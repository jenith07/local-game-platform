package com.sqftware.gamenight.ui.table

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.center
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.util.lerp
import com.sqftware.gamenight.table.Piece
import com.sqftware.gamenight.table.PiecePlace
import com.sqftware.gamenight.table.PileId
import com.sqftware.gamenight.table.PileLayout
import com.sqftware.gamenight.table.TableView
import com.sqftware.gamenight.ui.pieces.CARD_ASPECT
import com.sqftware.gamenight.ui.pieces.ChipStack
import com.sqftware.gamenight.ui.pieces.look
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/** Short, since it is heard from its start: a piece that was dragged is already there. */
private const val FLIGHT_MILLIS = 200

/** Chips are thrown farther than most cards go. */
private const val PAYMENT_MILLIS = 400

/** How long a move takes that also takes a piece off a board. */
private const val TAKING_MILLIS = FLIGHT_MILLIS * 2

/** How far into that a piece is taken, once the one that takes it has landed. */
private const val TAKEN_FROM = 0.5f

/** How long a piece takes to drop into an upright board, how far into that it lands, and how far up it then bounces, for the way it came. */
private const val DROP_MILLIS = 480
const val LANDED = 0.7f
private const val BOUNCE = 0.1f

/** How much larger a piece looks in the hand that moves it over a board. */
private const val RAISED = 0.3f

fun flightTag(to: PiecePlace) = "flight:${pieceTag(to.pile, to.position)}"

/** Where a card lies on screen: its [middle], how [high] it is from bottom to top, and how far it is turned clockwise, in degrees. */
data class Lie(val middle: Offset, val high: Float, val turn: Float = 0f) {
    /** Part of the way [to] another, turning no farther than it has to. */
    fun toward(to: Lie, part: Float) = Lie(lerp(middle, to.middle, part), lerp(high, to.high, part), turn + part * ((to.turn - turn + 180).mod(360f) - 180))
}

/** The table as it was last drawn, if it has been: what it showed, and how a card would lie in the middle of each pile and each drawn one by one does. */
class Drawn(var view: TableView? = null) {
    val piles = mutableMapOf<PileId, Lie>()
    val cards = mutableMapOf<PiecePlace, Lie>()

    /** A card that is not drawn one by one is in the middle of its pile. One with no room left for it is nowhere. */
    operator fun get(place: PiecePlace): Lie? = (cards[place] ?: piles[place.pile])?.takeIf { it.high > 0 }
}

/** A [piece] on its way [from] where it was on screen, if it was, as it is seen at either end. It is so only in the [span] of the flight, and looks [raised] by so much on the way. */
class Leg(val piece: Piece?, val from: Lie?, val to: PiecePlace, private val span: ClosedFloatingPointRange<Float> = 0f..1f, private val raised: Float = 0f) {
    /** How much of its way is behind it at so much [progress] of the flight. */
    fun part(progress: Float): Float = ((progress - span.start) / (span.endInclusive - span.start)).coerceIn(0f, 1f)

    /** How many times its size it looks. */
    fun size(progress: Float): Float = 1 + raised * sin(PI.toFloat() * part(progress))
}

/**
 * The cards on their way since the table last changed, the chips [thrown] from where they were, the dice [rolled], the pieces [dropped] into an upright board, and those turned over. It is only a drawing: each card
 * lies already where it is going, and can be touched there, but is not seen there until it lands.
 */
class Flight(val drawn: Drawn, val legs: List<Leg>, val rolled: Set<PiecePlace> = emptySet(), val dropped: Set<PiecePlace> = emptySet(), val turnings: Map<PiecePlace, Turning> = emptyMap(), val millis: Int = FLIGHT_MILLIS, val thrown: Map<Payment, Lie> = emptyMap()) {
    private val arriving = legs.associateBy { it.to }
    val tumbles = mutableMapOf<PiecePlace, Tumble>()
    val progress = Animatable(0f)
    val isUnderWay: Boolean by derivedStateOf { (legs.isNotEmpty() || thrown.isNotEmpty()) && progress.value < 1f }

    /** Whether what a move has come to can be told, since all of it has been seen. */
    val isSeen: Boolean by derivedStateOf { (legs.isEmpty() && dropped.isEmpty() || progress.value >= 1f) && turnings.values.all { it.isDone } }

    /** How much of the way that [place] is dropped from is still ahead of it. */
    fun aloft(place: PiecePlace): Float = when {
        place !in dropped -> 0f
        progress.value < LANDED -> 1 - (progress.value / LANDED).pow(2)
        else -> BOUNCE * sin(PI.toFloat() * (progress.value - LANDED) / (1 - LANDED))
    }

    fun isArriving(place: PiecePlace): Boolean = isUnderWay && place in arriving

    /** One that was nowhere on screen fades in. */
    fun alphaAt(place: PiecePlace): Float = if (arriving[place]?.from == null) progress.value else 0f
}

val LocalFlight = compositionLocalOf { Flight(Drawn(), emptyList()) }

@Composable
fun rememberFlight(view: TableView, animated: Boolean): Flight {
    val drawn = remember { Drawn() }
    val flight = remember(view) {
        val before = drawn.view

        if (animated && before != null) {
            flight(drawn, before, view)
        } else {
            Flight(drawn, emptyList())
        }
    }

    SideEffect { drawn.view = view }
    LaunchedEffect(flight) { flight.progress.animateTo(1f, tween(flight.millis, easing = LinearEasing)) }

    return flight
}

private fun flight(drawn: Drawn, before: TableView, now: TableView): Flight {
    val travels = travels(before, now)
    val dropped = travels.keys.filterTo(mutableSetOf()) { now.isUpright(it.pile) }
    val (taken, others) = (travels - dropped).entries.partition { (to, from) -> isTaken(before, from, now, to) }
    val onBoard = travels.keys.any { now.isOnBoard(it.pile) }
    // Where nothing took them, as when all are put away, they need not wait
    val isTaking = taken.isNotEmpty() && onBoard

    fun legs(some: List<Map.Entry<PiecePlace, PiecePlace>>, span: ClosedFloatingPointRange<Float>) = some.map { (to, from) ->
        Leg(now[to] ?: before.inSight(from), drawn[from], to, span, raised = if (now.isOnBoard(to.pile)) RAISED else 0f)
    }

    // Those taken first, to be drawn under what takes them
    val legs = legs(taken, if (isTaking) TAKEN_FROM..1f else 0f..1f) + legs(others, if (isTaking) 0f..TAKEN_FROM else 0f..1f)

    val turnings = turnedOver(before, now).mapValues { (place, was) -> Turning(was, ahead = (now.cellsFromMove(place.pile) - 1).coerceAtLeast(0)) }
    val thrown = payments(before, now).mapNotNull { payment -> drawn.piles[payment.from]?.let { payment to it } }.toMap()
    val millis = when {
        thrown.isNotEmpty() -> PAYMENT_MILLIS
        dropped.isNotEmpty() -> DROP_MILLIS
        isTaking -> TAKING_MILLIS
        else -> FLIGHT_MILLIS
    }

    return Flight(drawn, legs, rolled(before, now), dropped, turnings, millis, thrown)
}

/** Draws the cards on their way, over the whole table. */
@Composable
fun Flying(flight: Flight, view: TableView) {
    var corner by remember { mutableStateOf(Offset.Zero) }
    val squaredUp = view.piles.filter { it.layout == PileLayout.STACK || it.layout == PileLayout.ASIDE }.map { it.id }

    // From the left in any language, as where a card was on screen is measured
    Box(Modifier.fillMaxSize().onGloballyPositioned { corner = it.positionInRoot() }, AbsoluteAlignment.TopLeft) {
        if (flight.isUnderWay) {
            // Cards that go from one place to one other go as one
            for (leg in flight.legs.associateBy { it.from to if (it.to.pile in squaredUp) it.to.pile else it.to }.values) {
                val from = leg.from ?: continue
                val pile = view.piles.first { it.id == leg.to.pile }
                val look = pile.kind.look

                pile.Face(
                    leg.piece,
                    with(LocalDensity.current) { (from.high / look.aspect).toDp() },
                    Modifier
                        .graphicsLayer {
                            val to = flight.drawn[leg.to]
                            val part = FastOutSlowInEasing.transform(leg.part(flight.progress.value))
                            // One that takes up where it was and more grows from its middle
                            val grows = to != null && to.high > from.high * 2 && (to.middle - from.middle).getDistance() < to.high
                            val start = if (grows) from.copy(middle = to.middle) else from
                            val at = start.toward(to ?: start, part)

                            translationX = at.middle.x - corner.x - size.width / 2
                            translationY = at.middle.y - corner.y - size.height / 2
                            // Not one that a hand has already put down here
                            val isPutDown = to != null && (to.middle - start.middle).getDistance() < from.high
                            scaleX = at.high / from.high * if (isPutDown) 1f else leg.size(flight.progress.value)
                            scaleY = scaleX
                            rotationZ = at.turn
                            // One that leaves the screen fades out
                            alpha = if (to == null) 1 - part else 1f
                        }
                        .testTag(flightTag(leg.to)),
                    speaks = false,
                    dimmed = false,
                    step = 0,
                )
            }

            for ((payment, from) in flight.thrown) {
                ChipStack(
                    payment.chips,
                    with(LocalDensity.current) { (from.high / CARD_ASPECT * CHIP).toDp() },
                    Modifier.graphicsLayer {
                        val at = from.toward(flight.drawn.piles[payment.to] ?: from, FastOutSlowInEasing.transform(flight.progress.value))

                        translationX = at.middle.x - corner.x - size.width / 2
                        translationY = at.middle.y - corner.y - size.height / 2
                    },
                )
            }
        }
    }
}

@Composable
fun Modifier.drawnAs(pile: PileId): Modifier = drawnIn(LocalFlight.current.drawn.piles, pile)

/** A card that is on its way here is not seen here yet. */
@Composable
fun Modifier.drawnAs(card: PiecePlace): Modifier {
    val flight = LocalFlight.current
    val unseen = if (flight.isArriving(card)) graphicsLayer { alpha = flight.alphaAt(card) } else this

    return unseen.drawnIn(flight.drawn.cards, card)
}

@Composable
private fun <T> Modifier.drawnIn(places: MutableMap<T, Lie>, place: T): Modifier {
    DisposableEffect(places, place) { onDispose { places.remove(place) } }

    return onGloballyPositioned { places[place] = it.lie() }
}

/** All of it, even where a hand that scrolls cuts it off. */
private fun LayoutCoordinates.lie(): Lie {
    val middle = localToRoot(size.center.toOffset())
    val up = localToRoot(Offset(size.width / 2f, 0f)) - middle

    return Lie(middle, up.getDistance() * 2, up.clockwise)
}
