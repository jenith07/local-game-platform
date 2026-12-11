package com.sqftware.gamenight.table

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.Serializable

/** A place at the table, counted from 0 in the order the players sit. */
@Serializable
@JvmInline
value class Seat(val index: Int)

/** Whoever sits there, in anything a game says: a table puts the player's name in its place. */
val Seat.named: String get() = "{$index}"

/** The one across from it, in a game for two. */
val Seat.other: Seat get() = Seat(1 - index)

fun seats(count: Int): List<Seat> = List(count, ::Seat)

/** These seats in turn from the one after [seat], around to [seat] itself where it is one of them. */
fun Collection<Seat>.inTurnAfter(seat: Seat): List<Seat> = sortedBy { it.index }.partition { it.index > seat.index }.let { (after, before) -> after + before }

/** How a game ended: [places] runs from the winners down to last place, and seats that share a place tied. */
data class Outcome(val places: List<Set<Seat>>)

/**
 * A [move] that a seat may make, with its [effect]: the state once it is made, which is a new one, since a host may still be
 * showing the one before. It is given the move as made, which where [move] stands for many is the one chosen of those it covers.
 *
 * [prompt] is what the move answers, such as the card that a slap is at, where seats race to be the first to make it, and null
 * where they do not. The time a seat took is counted from when this last changed, so a change to anything else does not start it again.
 */
class Choice<S> @PublishedApi internal constructor(val move: Move, val prompt: Any?, val effect: (made: Move) -> S)

inline fun <reified M : Move, S> M.then(prompt: Any? = null, crossinline effect: (made: M) -> S): Choice<S> = Choice(this, prompt) { effect(it as M) }

/** The rules of one game, as pure functions over a state [S]. */
interface Game<S> {
    val name: String
    val players: IntRange
    val options: List<RuleOption<*>>

    /** The kind of piece that it is listed under among the games to pick from, which for any board game is [PieceKind.CHECKER]. */
    val medium: PieceKind

    /** Whether a seat ever holds what the others may not see, which one screen could not show to everyone. */
    val hasHands: Boolean

    /**
     * Whether seats act in turn, or all at once a round at a time. Where they act whenever they like, two of them at one
     * phone cannot be told apart, and no moment is one seat's alone to look at its hand.
     */
    val takesTurns: Boolean get() = true

    /** Whether one phone that everyone plays on is passed to each seat in turn, rather than lying between them. */
    val isPassedAround: Boolean get() = hasHands

    /** Whether a seat ever has more than one move to choose from. Where none has, no tap is a mistake, and a table holds none back. */
    val hasChoices: Boolean get() = true

    /** For someone who has never played, a short paragraph at a time. Every house rule shows in it. */
    fun howToPlay(rules: Rules): List<String>

    /** What to look up in the middle of a game, where what pieces come to is more than anyone remembers. */
    fun worths(rules: Rules): List<Worth> = emptyList()

    /**
     * Deals a new game. Everything random in it comes from [seed], but a newer Kotlin may shuffle differently: keep a game
     * by keeping its state, never its seed and moves.
     */
    fun start(players: Int, rules: Rules, seed: Long): S

    /** Everything [seat] may do now. It is not asked once the game is over, nor while something is to happen by itself. */
    fun choices(state: S, seat: Seat): List<Choice<S>>

    /**
     * The seats that play stops without, of those [able] to move. The others may still move, as to slap a pile out of turn.
     * While something happens by itself nobody is able, but it may be part of a seat's turn, as dice that are yet to lie still are.
     */
    fun waitingOn(state: S, able: Set<Seat>): Set<Seat> = able

    /**
     * Whether it matters who is first to make a move with a [Choice.prompt], as it does not while a slap would be wrong. While it
     * does, every move is held until the other devices have been heard from.
     */
    fun isContested(state: S): Boolean = true

    /** [state], which [seat] has just moved to, now that it is known how long it [took]. Only a move that answers a [Choice.prompt] is clocked. */
    fun clocked(state: S, seat: Seat, took: Duration): S = state

    /**
     * What happens by itself once everyone has had a moment to see [state], as a pile that has been burned is swept away. Null
     * when the game waits on a seat. Nobody can move until it has happened.
     */
    fun onward(state: S): S? = null

    /** How long that moment is. */
    fun pause(state: S): Duration = 1.seconds

    /** How long seats have from when this last changed until their [timeUp], or null while nothing is timed. */
    fun timer(state: S): Duration? = null

    /** [state] once the time of a [timer] is up. */
    fun timeUp(state: S): S = state

    /** Only ever built on the host, so what [seat] may not see never leaves it. */
    fun view(state: S, seat: Seat): TableView

    /** Null while the game is still being played. */
    fun outcome(state: S): Outcome?
}
