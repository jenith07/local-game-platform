package com.sqftware.gamenight.table

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PileId(val name: String, val seat: Seat? = null)

enum class PileLayout {
    /** Squared up, so only the top piece and how many lie under it matter. */
    STACK,

    /** Thrown one on another, so that the last few show. */
    HEAP,

    /** A handful, of which the last several show. */
    LOOSE,

    /** Side by side, with every piece showing. */
    ROW,

    /** Side by side and apart, so that any one piece can be picked out: a hand, or pieces laid out to choose from. */
    SPREAD,

    /**
     * End to end, as dominoes lie. To the left or right of a domino that lies across, it turns back at the table's edge. Otherwise it
     * is the only one its owner has, and lies straight in a row with them, where what shows is how it ends.
     */
    CHAIN,

    /** One past another from the nearer edge of a board, in a [PilePlace.Cell] long enough for a few. */
    COLUMN,

    /** Out of the way: pieces that have left play, where all that matters is how many. Only for a pile no seat owns, so far. */
    ASIDE,
}

/** Which way one pile lies from another: so far to the right and so far down. */
enum class Direction(val x: Int, val y: Int) {
    UP(0, -1),
    UP_RIGHT(1, -1),
    RIGHT(1, 0),
    DOWN_RIGHT(1, 1),
    DOWN(0, 1),
    DOWN_LEFT(-1, 1),
    LEFT(-1, 0),
    UP_LEFT(-1, -1),
}

/** Where a seat's pile lies. One nobody owns lies in the middle of the table, whether or not this says so. */
@Serializable
sealed interface PilePlace {
    @Serializable
    @SerialName("seat")
    data object AtSeat : PilePlace

    /** In the middle of the table, in front of its seat. */
    @Serializable
    @SerialName("middle")
    data object InMiddle : PilePlace

    /** For a pile everyone plays to, so one whose id has no seat: in the middle of the table, over the name of the [seat] whose it is. */
    @Serializable
    @SerialName("owned")
    data class Owned(val seat: Seat) : PilePlace

    /** On [pile], which is the same seat's, place for place: its first piece on that pile's first, and so on. */
    @Serializable
    @SerialName("over")
    data class Over(val pile: PileId) : PilePlace

    /** Out from [pile], which has the same owner, with its pieces turned along the line between the two: sideways beside it, and aslant off its corners. */
    @Serializable
    @SerialName("around")
    data class Around(val pile: PileId, val direction: Direction) : PilePlace

    /**
     * On the table's board, which is as large as its cells make it: so many across and so many down, as it lies in front of the
     * seat whose view it is. One that takes up several [columns] or [rows] of those is at the first of each, and a [PileLayout.ROW]
     * has all of its row, as dice thrown onto the board. A [PileLayout.SPREAD] has its pieces side by side in rows. A heavy line parts it from those in another [part] of the board.
     */
    @Serializable
    @SerialName("cell")
    data class Cell(val column: Int, val row: Int, val shade: Shade = Shade.PLAIN, val columns: Int = 1, val rows: Int = 1, val part: Int = 0) : PilePlace {
        val isUpright: Boolean get() = shade == Shade.HOLES
        val isSlanted: Boolean get() = shade == Shade.SHEET
    }
}

/** How a cell of a board is marked out from those beside it. One that is [PLAIN] is no part of the pattern, as the bar and the tray of a backgammon board. */
enum class Shade {
    PLAIN,
    LIGHT,
    DARK,

    /** All alike, with lines between them, and a dot two squares in from each corner of a board of eight. */
    FELT,

    /** On a board that stands upright, with a hole in each of its rows through which to see what was dropped into it. */
    HOLES,

    /** On a see-through sheet seen at a slant, so that every piece of a tower shows. One of its squares that is [LIGHT] or [DARK] has a dot, and a cell as wide as it is a goal. */
    SHEET,

    /** Openings in a tray of colored plastic, with a frame that stands in each. */
    RED_TRAY,
    BLUE_TRAY,

    /** Spaces printed along the edge of a white board, and its middle, which is yellow in a frame of light bulbs. An empty pile there has its label printed in its place. */
    PRINTED,
    MARQUEE,

    /** With nothing of its own to see, as a space of a [PrintedBoard] is. */
    BARE,

    /** Where cards to choose from are laid out, in place of the board and all that is on it. */
    CHOICE,

    /** Hollows carved in wood, for a heap in each. */
    PIT,

    /** Holes in molded plastic, for a peg in each, or four small ones for as many. */
    PEGHOLE,

    /** On a wooden board, where two lines cross. */
    CROSSING,

    /** On a map of open country, where anything that is not a cell is water. */
    FIELD,

    /** On a wooden board, a hollow for one marble. */
    DIMPLE,
}

/** A board with a picture printed on all of it, so many cells across and down, of which only those in use need be piles. */
enum class PrintedBoard(val columns: Int, val rows: Int) {
    MANSION(24, 25),
}

/** Why a place in a pile is to be looked at. */
enum class Glow {
    /** The last move went from there or to there, for a player who looked away. */
    MOVED,

    /** What lies there is under attack, and has to be seen to. */
    THREATENED,

    /** What lies there is part of what won, be it the game or a part of it. */
    WON,
}

/**
 * A pile of one [kind] of piece as one seat sees it: a piece it may not see is null, so a view holds no more than its seat
 * should know. [gaps] are the places along a row, counted from 0, that pieces have left empty. [chips] are
 * what is bet on it, by what each is worth, from the bottom, or what marks it. [faded] are the positions of those to look past, as dice that
 * are no part of what was bid. [rolls] are how often each of its dice has been rolled, which tells one just rolled from one
 * that was kept, whatever they show. [counts] are how many alike lie at each of its positions, where that is not one. [tally] is what it comes to so far, which is shown large beside it. [glow] is why to look at any
 * of its positions, where an empty cell of a board has the first. [secret] is what its seat sees in place of [pieces] while it
 * peeks, where there is more to see: on the device's screen those lie as anyone nearby may see them.
 */
@Serializable
data class PileView(
    val id: PileId,
    val label: String,
    val layout: PileLayout,
    val pieces: List<Piece?>,
    val place: PilePlace = PilePlace.AtSeat,
    val gaps: Set<Int> = emptySet(),
    val chips: List<Int> = emptyList(),
    val kind: PieceKind = PieceKind.CARD,
    val faded: Set<Int> = emptySet(),
    val rolls: List<Int> = emptyList(),
    val counts: List<Int> = emptyList(),
    val tally: String = "",
    val glow: Map<Int, Glow> = emptyMap(),
    val secret: List<Piece?> = emptyList(),
) {
    /** The place along a row of each piece in turn. */
    val places: List<Int> get() = filledPlaces(pieces.size, gaps)

    /** Whether it can only be a place for chips, as a pot is, with neither a name nor pieces. */
    val isForChips: Boolean get() = layout == PileLayout.STACK && label.isEmpty() && pieces.isEmpty()
}

internal fun filledPlaces(pieces: Int, gaps: Set<Int>): List<Int> = (0 until pieces + gaps.size) - gaps

/** A line of table talk about where the game stands, such as who won the round; [seat] is whom it is about, if anyone. [sound] is heard with it. */
@Serializable
data class Notice(val text: String, val seat: Seat? = null, val sound: Sound? = null)

/** What is heard at a table besides its pieces. */
enum class Sound {
    /** Of knuckles on the table. */
    KNOCK,

    /** Of a chance taken once too often. */
    BUST,

    /** Of one that came off. What is said with it is said large. */
    CHEER,

    /** Of something that has blown up. */
    BLAST,
}

/**
 * Something a table keeps that no pile shows: a score, a bid, the tricks a side has taken, the trump suit. [seats] is
 * whose it is: one seat, partners, or with none the whole table's. A [value] may be empty where the [label] says it all,
 * as for the dealer. One that [isSecret] is for nobody else who looks at the same screen.
 */
@Serializable
data class Fact(val label: String, val value: String = "", val seats: Set<Seat> = emptySet(), val isSecret: Boolean = false)

/** The [points] of one [side] of two, kept as is customary in Euchre: by how many marks show of two fives, one lying on the other. */
@Serializable
data class SideScore(val side: Set<Seat>, val points: Int)

/** A line of a [Sheet]: what is written on it in each seat's column in turn, where a [sum] is worked out from other lines. */
@Serializable
data class SheetLine(val label: String, val marks: List<String>, val sum: Boolean = false)

/** What is kept in writing, such as the scores of a table, where a seat chooses which line to score on. No two lines have the same label, and whoever looks at it has the first column. */
@Serializable
data class Sheet(val lines: List<SheetLine>)

/** [partners] are the other seats on the side of the one whose view it is. [hasChoices] is as for [Game]. [ask] is what that seat is to decide, where more needs saying than that it is its turn. The [notebook] is its seat's own, with what it has seen for itself of each other, beside which its player makes marks that no other device is told of. A hand is sorted with its [acesLow], and [bySuit] until its player would rather it were not. */
@Serializable
data class TableView(
    val piles: List<PileView>,
    val notice: Notice? = null,
    val facts: List<Fact> = emptyList(),
    val partners: Set<Seat> = emptySet(),
    val scores: List<SideScore> = emptyList(),
    val hasChoices: Boolean = true,
    val sheet: Sheet? = null,
    val acesLow: Boolean = false,
    val bySuit: Boolean = false,
    val deck: Deck = Deck.PLAYING,
    val board: PrintedBoard? = null,
    val notebook: Sheet? = null,
    val ask: String = "",
) {
    /** As its seat sees it while it peeks. */
    val peeked: TableView get() = copy(piles = piles.map { if (it.secret.isEmpty()) it else it.copy(pieces = it.secret) })

    /** Whether [move] is made with pieces that are only seen by peeking, so that what can be made would tell of them. */
    fun isSecret(move: Move): Boolean = piles.any { it.secret.isNotEmpty() && (move as? Move.Play)?.from == it.id }
}
