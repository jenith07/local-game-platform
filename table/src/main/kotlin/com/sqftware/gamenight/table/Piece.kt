package com.sqftware.gamenight.table

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Something that lies on a table. */
@Serializable
sealed interface Piece

/**
 * What every piece of a pile is, which can be told even from those whose faces are not seen. One that [isRolled] is so where it lies,
 * one that [isHinged] is flipped where it stands, and others move from pile to pile. One that [isCard] may be held, drawn and played, even beside a board.
 */
enum class PieceKind(val isRolled: Boolean = false, val isHinged: Boolean = false, val isCard: Boolean = false) {
    CARD(isCard = true),
    DEED(isCard = true),
    DIE(isRolled = true),
    DOMINO,
    CHECKER,
    FLAP(isHinged = true),
    PIG(isRolled = true),
    MARK,
    CHESSMAN,
    BLOCK,
    PORTRAIT(isHinged = true),
    HEADSHOT(isCard = true),
    PHRASE(isCard = true),
    TOKEN,
    PICTURE_CARD(isCard = true),
    COIN,

    /** A little stone of glass. */
    GEM,

    /** A peg with a round head, by its color. */
    PIN,

    /** In a board with tracks of holes for them. */
    PEG,

    /** Put down on a sheet of paper. */
    PAPER,

    /** In a square tray, under a lid until their faces are seen. */
    LETTER_DIE(isRolled = true),
}

@Serializable
@SerialName("die")
data class Die(val face: Int) : Piece {
    init {
        require(face in faces) { "A die has no $face" }
    }

    companion object {
        val faces = 1..6
    }
}

/**
 * A die of any make, as those of board games are, which is blank until it is rolled. A cube with spots has as many as its [face] says. Any other
 * has its face written on it, unless that is the word for a [Dye], which shows as a spot of it, or [COLORS], or it has an [ink]: then its face
 * is a [Rank] by its symbol, shown as on a poker die.
 */
@Serializable
@SerialName("oddDie")
data class OddDie(val shape: DieShape, val color: Dye, val face: String = "", val ink: Dye? = null) : Piece {
    init {
        require(face.isEmpty() || if (shape.isSpotted) face.toIntOrNull() in Die.faces else face.length <= COLORS.length) { "A die cannot show $face" }
    }

    companion object {
        /** What a die of colors can show. */
        val colors = listOf(Dye.RED, Dye.YELLOW, Dye.GREEN, Dye.BLUE, Dye.WHITE, Dye.BLACK)

        /** The face of one that shows all of its [colors], as it does where it lies to be picked. */
        const val COLORS = "colors"
    }
}

/** What a die looks like from above. The first three are cubes with spots. */
enum class DieShape {
    SMALL,
    MEDIUM,
    LARGE,
    CUBE,
    FOUR,
    EIGHT,
    TEN,
    TWELVE,
    TWENTY,
    ;

    val isSpotted get() = this <= LARGE
}

/** What something molded is colored. */
enum class Dye {
    RED,
    ORANGE,
    YELLOW,
    GREEN,
    BLUE,
    PURPLE,
    WHITE,
    BLACK,
    IVORY,
    ;

    /** As a die's face names it, and a player says it. */
    val word = name.lowercase()
}

/** A domino as it lies: [first] is its upper half in a hand, and in a line the half nearer to where that starts. */
@Serializable
@SerialName("domino")
data class Domino(val first: Int, val second: Int) : Piece {
    init {
        require(first in halves && second in halves) { "There is no $this domino" }
    }

    val isDouble: Boolean get() = first == second
    val dots: Int get() = first + second

    /** As it lies with [half] first, if it has one. */
    fun from(half: Int): Domino? = when (half) {
        first -> this
        second -> Domino(second, first)
        else -> null
    }

    override fun toString() = "$first-$second"

    companion object {
        val halves = 0..12

        /** One of each with no half higher than [highest], the higher half first. */
        fun set(highest: Int): List<Domino> = (0..highest).flatMap { high -> (0..high).map { Domino(high, it) } }
    }
}

/** A round piece of a board game. One that is [crowned] lies with its other side up, and one with another color [under] it is a flat disc. */
@Serializable
@SerialName("checker")
data class Checker(val color: PieceColor, val crowned: Boolean = false, val under: PieceColor? = null) : Piece

/** A round piece with a domed top. The [PieceKind] of its pile says what it is made of. */
@Serializable
@SerialName("orb")
data class Orb(val color: Dye) : Piece

/** A numbered tile that is hinged in its place, where it stands up or has been shut. */
@Serializable
@SerialName("flap")
data class Flap(val number: Int, val isUp: Boolean) : Piece

/** A little pig that is rolled like a die, as it came to lie. One that [isTurned] heads the other way, and if it [isTouching], it lies against another that does. */
@Serializable
@SerialName("pig")
data class Pig(val pose: PigPose, val isTurned: Boolean = false, val isTouching: Boolean = false) : Piece

/** On one side or the other, of which one has a dot, on its back, on its feet, on its snout and front feet, or on its snout, an ear and a foot. */
enum class PigPose(val word: String) {
    DOT("Dot up"),
    PLAIN("Dot down"),
    RAZORBACK("Razorback"),
    TROTTER("Trotter"),
    SNOUTER("Snouter"),
    JOWLER("Leaning Jowler"),
}

/** What a player leaves in a square to have it, as in tic-tac-toe. */
@Serializable
@SerialName("mark")
data class Mark(val sign: Sign) : Piece

enum class Sign {
    X,
    O,
}

@Serializable
@SerialName("chessman")
data class Chessman(val role: ChessRole, val color: PieceColor) : Piece

enum class ChessRole {
    PAWN,
    KNIGHT,
    BISHOP,
    ROOK,
    QUEEN,
    KING,
    ;

    /** As a player says it. */
    val word = capitalized(name)
}

/** A blank die, to stack into towers. */
@Serializable
@SerialName("block")
data class Block(val color: PieceColor) : Piece

/** A card with a [person] on it. One that is in a [frame] can be flipped down, and then no longer [isUp]. */
@Serializable
@SerialName("portrait")
data class Portrait(val person: Person, val frame: Frame? = null, val isUp: Boolean = true) : Piece

/** A card with nothing on it but [words], and what may [lead] up to them in smaller print. */
@Serializable
@SerialName("phrase")
data class Phrase(val words: String, val lead: String = "") : Piece

/**
 * The [picture] of somebody, by its place among those there are, over their [name]. A card of it has what is true of them printed
 * on it as their [traits], but a space on a board does not. Either may have an [aside] on how they answer.
 */
@Serializable
@SerialName("headshot")
data class Headshot(val picture: Int, val name: String, val aside: String = "", val traits: String? = null) : Piece

/** A small thing that stands on a board, as its [picture] by its place among those there are. */
@Serializable
@SerialName("token")
data class Token(val picture: Int, val name: String) : Piece

/** A card with a [picture] on it, by its place among those there are, under its [name]. */
@Serializable
@SerialName("pictureCard")
data class PictureCard(val picture: Int, val name: String) : Piece

/** One of many alike. */
@Serializable
@SerialName("coin")
data object Coin : Piece

/** A stand for a card, by the color of the card. */
enum class Frame {
    RED,
    BLUE,
}

/** Whoever there is a portrait of, as [BoardPictures.portraits] has it. */
enum class Person {
    ALEX,
    ALFRED,
    ANITA,
    ANNE,
    BERNARD,
    BILL,
    CHARLES,
    CLAIRE,
    DAVID,
    ERIC,
    FRANS,
    GEORGE,
    HERMAN,
    JOE,
    MARIA,
    MAX,
    PAUL,
    PETER,
    PHILIP,
    RICHARD,
    ROBERT,
    SAM,
    SUSAN,
    TOM,
    ;

    /** As a player says it. */
    val word = capitalized(name)
}

/** In a hole of one of the three tracks of a board: 0 and -1 are where it starts, and 121 ends every track. */
@Serializable
@SerialName("peg")
data class Peg(val track: Int, val hole: Int) : Piece

/** A line of handwriting, in which each `_` is a blank to fill in. One that [isCrossed] has a line through it. */
@Serializable
@SerialName("written")
data class Written(val text: String, val isCrossed: Boolean = false) : Piece {
    init {
        require(text.length <= Move.Write.LONGEST) { "Too long for a line: $text" }
    }
}

/** A drawing of a gallows and whoever hangs from it, by how many of its [strokes] are there yet. */
@Serializable
@SerialName("gallows")
data class Gallows(val strokes: Int) : Piece {
    init {
        require(strokes in 0..STROKES) { "A gallows has no $strokes strokes" }
    }

    companion object {
        /** All there are: the ground, the post, the beam and the rope, then a head, a body, two arms and two legs. */
        const val STROKES = 10
    }
}

/** A die with a letter on top, or two, so many quarter [turns] around. */
@Serializable
@SerialName("letterDie")
data class LetterDie(val letters: String, val turns: Int) : Piece {
    init {
        require(letters.length in 1..2 && letters.all { it in Move.Write.LETTERS } && turns in 0..3) { "No die shows $letters turned $turns times" }
    }
}

enum class PieceColor {
    WHITE,
    BLACK,
    RED,
    YELLOW,
    ;

    /** As a player says it. */
    val word = capitalized(name)
}

internal fun capitalized(name: String) = name.lowercase().replaceFirstChar(Char::titlecase)

/** Shares out all of these among [hands], one at a time and in turn, so that the first few may get one more than the rest. */
fun <T> List<T>.dealtOut(hands: Int): List<List<T>> = List(hands) { hand -> filterIndexed { position, _ -> position % hands == hand } }
