package com.sqftware.gamenight.ui.table

import androidx.annotation.DrawableRes
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.paint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.sqftware.gamenight.R
import com.sqftware.gamenight.table.PileLayout
import com.sqftware.gamenight.table.PilePlace
import com.sqftware.gamenight.table.PileView
import com.sqftware.gamenight.table.Shade
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private fun painted(edge: Long, aspect: Float, @DrawableRes picture: Int, hides: Boolean = false) =
    Ground(Color(edge), aspect = aspect, hides = hides) { Modifier.paint(painterResource(picture), contentScale = ContentScale.FillBounds) }

private val pits = painted(0xFFCFAE7C, 0.9f, R.drawable.pits)
private val pegholes = painted(0xFF7A3F2D, 0.72f, R.drawable.pegholes)
private val field = painted(0xFF4A5878, 1f, R.drawable.field, hides = true)
private val crossings = mapOf(9 to R.drawable.crossings9, 13 to R.drawable.crossings13, 19 to R.drawable.crossings19).mapValues { (_, picture) -> painted(0xFFB98A3C, 1f, picture, hides = true) }
private val dimples = painted(0xFFB8894E, 1.732f, R.drawable.dimples)

/** The board that is a picture and has so many [columns] of cells like this, as tools/boards.html draws it, if it is one. */
internal fun Shade.pictured(columns: Int): Ground? = when (this) {
    Shade.PIT -> pits
    Shade.PEGHOLE -> pegholes
    Shade.FIELD -> field
    Shade.DIMPLE -> dimples
    Shade.CROSSING -> crossings[columns]
    else -> null
}

/** How much of the height of its cell a hollow takes up, and one of those strewn over it, and one of four there. */
private const val HOLLOW = 0.88f
private const val STREWN = 0.3f
private const val OF_FOUR = 0.42f

/** The angle that lays each farther in than the last and clear of it, as the seeds of a sunflower are. */
private const val APART = 2.4f

/** Where its pieces lie in the [box] of their [cell], on a board that is a picture: strewn over a hollow, two by two, or in the middle, where one is to [fill] so much of it. */
internal fun PileView.spreadOver(box: DpRect, cell: PilePlace.Cell, fill: Float): Spread = when (layout) {
    PileLayout.HEAP -> {
        val margin = box.height * (1 - HOLLOW) / 2
        // Of one as wide as it is high there is more than that at its sides
        val aside = if (cell.columns == 1) (box.width - box.height) / 2 + margin else margin * 2
        val hollow = DpRect(box.left + aside, box.top + margin, box.right - aside, box.bottom - margin)
        val piece = box.height * STREWN
        // As many as lie side by side, before the rest lie on them
        val layer = if (cell.columns == 1) 7 else 16

        hollow.spread(piece) { index ->
            val out = sqrt((layer - index % layer - 0.3f) / layer) * 0.8f
            // No two hollows look alike
            val turn = APART * index + index / layer + cell.column * 3 + cell.row

            DpOffset((hollow.width - piece) / 2 * (out * cos(turn)), (hollow.height - piece) / 2 * (out * sin(turn)))
        }
    }

    PileLayout.SPREAD -> {
        val off = box.height * OF_FOUR * 0.55f

        box.spread(box.height * OF_FOUR) { DpOffset(if (it % 2 == 0) -off else off, if (it < 2) -off else off) }
    }

    else -> box.spread(box.height * fill) { DpOffset.Zero }
}

/** Each piece lies so far from the middle. */
private fun DpRect.spread(piece: Dp, off: (Int) -> DpOffset) = Spread(this, this, piece, at = { off(it) + DpOffset((width - piece) / 2, (height - piece) / 2) })
