package com.sqftware.gamenight.ui.pieces

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sqftware.gamenight.R
import com.sqftware.gamenight.table.Card
import com.sqftware.gamenight.table.Checker
import com.sqftware.gamenight.table.Chessman
import com.sqftware.gamenight.table.ColorCard
import com.sqftware.gamenight.table.Deed
import com.sqftware.gamenight.table.Die
import com.sqftware.gamenight.table.Domino
import com.sqftware.gamenight.table.Mark
import com.sqftware.gamenight.table.OddDie
import com.sqftware.gamenight.table.Piece
import com.sqftware.gamenight.table.PieceKind
import com.sqftware.gamenight.table.PrintedCard
import com.sqftware.gamenight.ui.Picture

/**
 * How a kind of piece is shown: what it is [called], how tall it is and how round its [corner]s are, in its widths, and how a
 * pile of so many is [described].
 */
abstract class PieceLook(@param:StringRes val called: Int, val aspect: Float, val corner: Float, @param:PluralsRes val described: Int) {
    /** Whether its face takes up all of it, so that no other piece can lie on it. */
    open val isAllFace: Boolean get() = false

    /** Whether a stack of them shows how many there are, which for what goes on a board the board shows. */
    open val isCounted: Boolean get() = true

    /** The widest it is drawn in a hand whose pieces do not overlap. */
    open val inRack: Dp get() = 48.dp

    /** How a player is told to pick some. */
    @get:StringRes
    open val pick: Int get() = R.string.table_pick

    /** How a player is told to turn one of several, where that is not any pile. */
    @get:StringRes
    open val turn: Int? get() = null

    /** One [piece], or with none one that is not seen. It is read aloud if it [speaks]. One that is rolled is first seen at each [step] of its way to rest, the last of which is 0. */
    @Composable
    abstract fun Face(piece: Piece?, width: Dp, modifier: Modifier, speaks: Boolean, dimmed: Boolean, step: Int)
}

val PieceKind.look: PieceLook get() = when (this) {
    PieceKind.CARD -> CardLook
    PieceKind.DEED -> DeedLook
    PieceKind.DIE -> DieLook
    PieceKind.DOMINO -> DominoLook
    PieceKind.CHECKER -> CheckerLook
    PieceKind.FLAP -> FlapLook
    PieceKind.PIG -> PigLook
    PieceKind.MARK -> MarkLook
    PieceKind.CHESSMAN -> ChessmanLook
    PieceKind.BLOCK -> BlockLook
    PieceKind.PORTRAIT -> PortraitLook
    PieceKind.HEADSHOT -> HeadshotLook
    PieceKind.PHRASE -> PhraseLook
    PieceKind.TOKEN -> TokenLook
    PieceKind.PICTURE_CARD -> PictureCardLook
    PieceKind.COIN -> CoinLook
    PieceKind.PEG -> PegLook
    PieceKind.GEM -> GemLook
    PieceKind.PIN -> PinLook
    PieceKind.STONE -> StoneLook
    PieceKind.MARBLE -> MarbleLook
    PieceKind.SOLDIER -> SoldierLook
}

private val GemLook = OrbLook(row = 0, "stone")
private val PinLook = OrbLook(row = 1, "peg")
private val StoneLook = OrbLook(row = 2, "stone")
private val MarbleLook = OrbLook(row = 0, "marble")

private object CardLook : PieceLook(R.string.cards, CARD_ASPECT, CARD_CORNER, R.plurals.pile_described) {
    @Composable
    override fun Face(piece: Piece?, width: Dp, modifier: Modifier, speaks: Boolean, dimmed: Boolean, step: Int) = when (piece) {
        is ColorCard -> PlayingCard(piece, width, modifier, "$piece".takeIf { speaks }, dimmed)
        is PrintedCard -> CardFrame(isBack = false, width, modifier, "$piece".takeIf { speaks }, dimmed) { PrintFace(piece.print.deck, piece.print) }
        else -> (piece as? Card).let { PlayingCard(it, width, modifier, it.spoken().takeIf { speaks }, dimmed) }
    }
}

private object DeedLook : PieceLook(R.string.cards, aspect = 1.14f, corner = 0.03f, R.plurals.pile_described) {
    @Composable
    override fun Face(piece: Piece?, width: Dp, modifier: Modifier, speaks: Boolean, dimmed: Boolean, step: Int) {
        val deed = piece as? Deed

        CardFrame(isBack = false, width, modifier, deed.spoken().takeIf { speaks }, dimmed, aspect, corner) { if (deed == null) DeedBack(width) else DeedFace(deed, width) }
    }
}

private object DieLook : PieceLook(R.string.dice, aspect = 1f, DIE_CORNER, R.plurals.dice_described) {
    override val isAllFace get() = true
    override val pick get() = R.string.table_pick_die

    @Composable
    override fun Face(piece: Piece?, width: Dp, modifier: Modifier, speaks: Boolean, dimmed: Boolean, step: Int) {
        // An odd one's face is not seen on its way
        if (piece is OddDie) return OddDieFace(if (step == 0) piece else piece.copy(face = ""), width, modifier, piece.spoken().takeIf { speaks }, dimmed)

        val die = piece as? Die
        // On its way it never shows the same face twice in a row, nor its own
        val shown = if (die == null || step == 0) die else (Die.faces - die.face).let { others -> Die(others[step * 2 % others.size]) }

        DieFace(shown, width, modifier, die.spoken().takeIf { speaks }, dimmed)
    }
}

private object DominoLook : PieceLook(R.string.dominoes, aspect = 2f, corner = 0.14f, R.plurals.dominoes_described) {
    override val isAllFace get() = true
    override val pick get() = R.string.table_pick_tile

    @Composable
    override fun Face(piece: Piece?, width: Dp, modifier: Modifier, speaks: Boolean, dimmed: Boolean, step: Int) =
        (piece as? Domino).let { DominoFace(it, width, modifier, it.spoken().takeIf { speaks }, dimmed) }
}

private object CheckerLook : PieceLook(R.string.board, aspect = 1f, corner = 0.5f, R.plurals.checkers_described) {
    override val isCounted get() = false
    override val pick get() = R.string.table_pick_checker
    override val turn get() = R.string.table_turn_checker

    // Every checker is seen
    @Composable
    override fun Face(piece: Piece?, width: Dp, modifier: Modifier, speaks: Boolean, dimmed: Boolean, step: Int) {
        (piece as? Checker)?.let { CheckerFace(it, width, modifier, it.spoken().takeIf { speaks }, dimmed) }
    }
}

private object CoinLook : PieceLook(R.string.cards, aspect = 1f, corner = 0.5f, R.plurals.coins_described) {
    @Composable
    override fun Face(piece: Piece?, width: Dp, modifier: Modifier, speaks: Boolean, dimmed: Boolean, step: Int) = Picture(boardPictures.getValue("COIN"), modifier.size(width))
}

/** Its board draws it. */
private object PegLook : PieceLook(R.string.board, aspect = 1f, corner = 0.5f, R.plurals.pieces_described) {
    @Composable
    override fun Face(piece: Piece?, width: Dp, modifier: Modifier, speaks: Boolean, dimmed: Boolean, step: Int) = Unit
}

private object MarkLook : PieceLook(R.string.board, aspect = 1f, corner = 0.5f, R.plurals.pieces_described) {
    override val isCounted get() = false

    @Composable
    override fun Face(piece: Piece?, width: Dp, modifier: Modifier, speaks: Boolean, dimmed: Boolean, step: Int) {
        (piece as? Mark)?.let { MarkFace(it, width, modifier, it.sign.name.takeIf { speaks }, dimmed) }
    }
}

private object ChessmanLook : PieceLook(R.string.board, aspect = 1f, corner = 0.5f, R.plurals.pieces_described) {
    override val isCounted get() = false
    override val pick get() = R.string.table_pick_piece

    @Composable
    override fun Face(piece: Piece?, width: Dp, modifier: Modifier, speaks: Boolean, dimmed: Boolean, step: Int) {
        (piece as? Chessman)?.let { ChessmanFace(it, width, modifier, it.spoken().takeIf { speaks }, dimmed) }
    }
}
