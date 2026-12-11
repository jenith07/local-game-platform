package com.sqftware.gamenight.ui.table

import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.sqftware.gamenight.table.Peg
import com.sqftware.gamenight.table.PileView
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The size of a board that is pegged on, and of all that is on it, for how far apart its tracks are. The page's pegs.js has the same. */
private const val LONG = 36f
private const val HIGH = 11f

private const val FIRST = 4.4f
private const val STEP = 0.7f
private const val HOLES = 120

private const val PEG_MILLIS = 450

private val Maple = Brush.verticalGradient(listOf(Color(0xFFEBCF9C), Color(0xFFD3AC6E)))
private val HoleInk = Color(0xFF2B1A0E)
private val Tracks = listOf(Color(0xFFC8372D), Color(0xFF2B5FB8), Color(0xFF2E8B4A))
private val Pegs = listOf(Color(0xFFFF5A4D), Color(0xFF4F8DFF), Color(0xFF4CCB72))
private val Edge = Color(0xFF1A0F08)
private val Corner = 10.dp

/** Along a straight, which has a gap after every five holes. */
private fun along(hole: Int) = FIRST + (hole + hole / 5 * 0.5f) * STEP

private val Last = along(34)
private val Far = Offset(Last, HIGH / 2)
private val Near = Offset(FIRST, 7.25f)

private fun around(middle: Offset, radius: Float, degrees: Float) = (degrees * PI / 180).let { middle + Offset(cos(it).toFloat(), sin(it).toFloat()) * radius }

/** Up one side, around the far end, back down the other, around the near end and up the middle, to the one hole that ends every track. A peg starts in one of two before the first. */
internal fun holeAt(track: Int, hole: Int): Offset = when {
    hole < 1 -> Offset(FIRST + (hole - 1.5f) * STEP, 1f + track)
    hole <= 35 -> Offset(along(hole - 1), 1f + track)
    hole <= 45 -> around(Far, 4.5f - track, -90 + (hole - 35) * 180 / 11f)
    hole <= 80 -> Offset(along(80 - hole), 10f - track)
    hole <= 85 -> around(Near, 2.75f - track, 90 + (hole - 80) * 180 / 6f)
    hole <= HOLES -> Offset(along(hole - 86), 4.5f + track)
    else -> Offset(Last + 1.4f, HIGH / 2)
}

private fun trackPath(track: Int) = Path().apply {
    val (start, end) = FIRST - STEP / 2 to Last + STEP / 2

    moveTo(start, 1f + track)
    lineTo(Last, 1f + track)
    arcTo(Rect(Far, 4.5f - track), -90f, 180f, forceMoveTo = false)
    lineTo(FIRST, 10f - track)
    arcTo(Rect(Near, 2.75f - track), 90f, 180f, forceMoveTo = false)
    lineTo(end, 4.5f + track)

    moveTo(FIRST - STEP * 3, 1f + track)
    lineTo(FIRST - STEP, 1f + track)
}

/** A line across the tracks of a straight after every five holes. */
private val fives = Path().apply {
    for (hole in 5..30 step 5) {
        val x = (along(hole - 1) + along(hole)) / 2

        for (top in listOf(1f, 4.5f, 8f)) {
            moveTo(x, top - 0.45f)
            lineTo(x, top + Tracks.size - 0.55f)
        }
    }
}

private val grooves = Tracks.indices.map(::trackPath)

private val holes = Tracks.indices.flatMap { track -> (-1..HOLES).map { holeAt(track, it) } } + holeAt(0, HOLES + 1)

internal val PegBoard = Whole(HIGH / LONG, share = 1 / 3f) { pile, _, touches, modifier -> Pegged(pile, touches.piles[pile.id], modifier) }

/** A wooden board with the pegs of [pile] in its holes. */
@Composable
private fun Pegged(pile: PileView, touch: Touch?, modifier: Modifier) {
    val pegs = pile.pieces.filterIsInstance<Peg>().mapIndexed { index, peg ->
        peg.track to animateOffsetAsState(holeAt(peg.track, peg.hole), tween(PEG_MILLIS), label = "peg $index")
    }

    Box(
        modifier
            .pile(pile, owner = null, touch, card = Corner * 2)
            // Not clipped, for the pegs stand out over its edge
            .shadow(4.dp, RoundedCornerShape(Corner), clip = false)
            .drawBehind {
                drawRoundRect(Maple, cornerRadius = CornerRadius(Corner.toPx()))
                scale(size.width / LONG, Offset.Zero) {
                    grooves.forEachIndexed { track, path -> drawPath(path, Tracks[track], style = Stroke(0.86f)) }
                    drawPath(fives, HoleInk.copy(alpha = 0.6f), style = Stroke(0.1f))
                    drawPoints(holes, PointMode.Points, HoleInk, strokeWidth = 0.34f, cap = StrokeCap.Round)
                }
            }
            // A layer of their own, so that the board is not drawn again as they move
            .graphicsLayer {}
            .drawBehind {
                scale(size.width / LONG, Offset.Zero) {
                    // The farther behind the nearer, as they stand up out of the board
                    for ((track, at) in pegs.map { (track, at) -> track to at.value }.sortedBy { it.second.y }) {
                        for ((ink, width) in listOf(Edge to 0.8f, Pegs[track] to 0.58f)) {
                            drawLine(ink, at, at - Offset(0f, 1.3f), width, StrokeCap.Round)
                        }
                        drawCircle(Color.White.copy(alpha = 0.55f), radius = 0.17f, center = at - Offset(0.08f, 1.35f))
                    }
                }
            },
    )
}
