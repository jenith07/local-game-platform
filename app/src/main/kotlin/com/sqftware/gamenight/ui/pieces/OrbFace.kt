package com.sqftware.gamenight.ui.pieces

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import com.sqftware.gamenight.R
import com.sqftware.gamenight.table.Dye
import com.sqftware.gamenight.table.Orb
import com.sqftware.gamenight.table.Piece

private val sheet = PictureSheet(R.drawable.orbs, columns = Dye.IVORY.ordinal, rows = 3, room = 1.3f)

/** The lid over pegs that are not seen, and how wide it is over each, for the width of that. */
private val Lid = arrayOf(0.02f to Color(0xFFD09A80), 0.08f to Color(0xFFA5654A), 0.88f to Color(0xFF8F5138), 1f to Color(0xFF4E241A))
private const val LID = 1.56f

/** How large one is that only marks a place. */
private const val MARK = 0.4f

/** Pieces each called a [noun], from this [row] of their pictures. */
internal class OrbLook(private val row: Int, private val noun: String) : PieceLook(R.string.board, aspect = 1f, corner = 0.5f, R.plurals.pieces_described) {
    override val isCounted get() = false
    override val pick get() = R.string.table_pick_piece

    @Composable
    override fun Face(piece: Piece?, width: Dp, modifier: Modifier, speaks: Boolean, dimmed: Boolean, step: Int) {
        val orb = piece as? Orb
        val picture = sheet.read(LocalResources.current)

        Box(
            modifier
                .size(width)
                // Not in a layer of its own, which would cut off its shadow
                .graphicsLayer(alpha = if (dimmed) 0.45f else 1f, compositingStrategy = CompositingStrategy.ModulateAlpha)
                .scale(if (orb?.isMark == true) MARK else 1f)
                .drawBehind { if (orb == null) lid() else with(sheet) { draw(picture, orb.color.ordinal, row) } }
                .clearAndSetSemantics { if (speaks && orb != null) contentDescription = "${orb.color.word.replaceFirstChar(Char::titlecase)} ${if (orb.isMark) "mark" else noun}" },
        )
    }
}

/** So wide that those side by side are one. */
private fun DrawScope.lid() {
    val across = size.width * LID

    drawRect(Brush.verticalGradient(*Lid, startY = -size.height * 0.04f), Offset((size.width - across) / 2, -size.height * 0.04f), Size(across + 1, size.height * 1.08f))
}
