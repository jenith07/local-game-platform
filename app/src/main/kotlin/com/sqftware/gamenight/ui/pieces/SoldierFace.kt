package com.sqftware.gamenight.ui.pieces

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import com.sqftware.gamenight.R
import com.sqftware.gamenight.table.Dye
import com.sqftware.gamenight.table.Piece
import com.sqftware.gamenight.table.Soldier
import com.sqftware.gamenight.table.SoldierRole

/** A column for each role, and then for the back of any. */
private val BACK = SoldierRole.entries.size
private val sheet = PictureSheet(R.drawable.soldiers, columns = BACK + 1, rows = 2, room = 1.15f)

/** As [Card.spoken][spoken]. */
fun Soldier.spoken(): String = listOf(color.word.replaceFirstChar(Char::titlecase), role?.word?.lowercase() ?: "piece", role?.mark.orEmpty()).joinToString(" ").trim()

internal object SoldierLook : PieceLook(R.string.board, aspect = 1f, corner = 0.16f, R.plurals.pieces_described) {
    override val isCounted get() = false
    override val pick get() = R.string.table_pick_piece

    @Composable
    override fun Face(piece: Piece?, width: Dp, modifier: Modifier, speaks: Boolean, dimmed: Boolean, step: Int) {
        // Every one is seen, if only from behind
        val soldier = piece as? Soldier ?: return
        val picture = sheet.read(LocalResources.current)

        Box(
            modifier
                .size(width)
                .drawBehind { with(sheet) { draw(picture, soldier.role?.ordinal ?: BACK, if (soldier.color == Dye.RED) 0 else 1) } }
                .clearAndSetSemantics { if (speaks) contentDescription = soldier.spoken() },
        )
    }
}
