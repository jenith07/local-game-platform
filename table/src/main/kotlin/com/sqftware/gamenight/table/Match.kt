package com.sqftware.gamenight.table

import kotlin.time.ComparableTimeMark
import kotlin.time.Duration

/** What one seat is told after every move. */
data class Snapshot(
    val version: Int,
    val view: TableView,
    val moves: List<Move>,
    /** The version at which this seat was first offered [moves]: a move answers any snapshot from then on. */
    val offeredSince: Int,
    /** Every seat the game is waiting on, which a seat offered [moves] need not be. */
    val toAct: Set<Seat>,
    val outcome: Outcome?,
    /** The version that prompted each of [moves], which is null for one that nobody races to make. Empty when no seat has one to race for. */
    val promptedSince: List<Int?> = emptyList(),
    val timer: Timer? = null,
) {
    val raced: Set<Move> get() = moves.filterIndexedTo(mutableSetOf()) { index, _ -> promptedSince.getOrNull(index) != null }

    /** The version from which the time taken over [move] is counted, or null when no seat has a move to race for. */
    fun timedFrom(move: Move): Int? = if (promptedSince.isEmpty()) null else promptedSince.getOrNull(moves.indexOf(move)) ?: offeredSince
}

/** Time that seats have, which is so much in all, and up at [end]. */
data class Timer(val lasts: Duration, val end: ComparableTimeMark)

/** One game being played, as a value. This is the only place a move is checked and applied, whoever sends it. */
class Match<S> private constructor(
    private val game: Game<S>,
    val seats: List<Seat>,
    val state: S,
    val version: Int,
    previous: Match<S>?,
    mover: Seat?,
) {
    val outcome: Outcome? = game.outcome(state)

    private val next: S? = if (outcome == null) game.onward(state) else null

    private val choices: Map<Seat, List<Choice<S>>> = seats.associateWith { if (outcome == null && next == null) game.choices(state, it) else emptyList() }

    private val moves: Map<Seat, List<Move>> = choices.mapValues { (_, offered) -> offered.map { it.move } }

    private val offeredSince: Map<Seat, Int> = seats.associateWith { seat ->
        // The mover is offered its moves afresh even when they read the same, since its own move changed what they would do
        val unchanged = previous != null && seat != mover && previous.moves[seat] == moves[seat]

        if (unchanged) previous.offeredSince.getValue(seat) else version
    }

    private val lastMoved: Map<Seat, Int> = previous?.lastMoved.orEmpty() + listOfNotNull(mover).associateWith { version }

    private class Prompt(val by: Any, val since: Int)

    private val prompts: Map<Seat, Map<Move, Prompt?>> = choices.mapValues { (seat, offered) ->
        offered.associate { choice ->
            choice.move to choice.prompt?.let { by -> previous?.prompts?.get(seat)?.get(choice.move)?.takeIf { it.by == by } ?: Prompt(by, version) }
        }
    }

    private val isPrompted: Boolean get() = prompts.values.any { offered -> offered.values.any { it != null } }

    /** Whether seats now race to make a move, so that the order of all their moves matters. */
    val isRace: Boolean get() = isPrompted && game.isContested(state)

    /** The match after what happens next by itself, if anything does. */
    val onward: Match<S>? get() = next?.let { Match(game, seats, it, version + 1, previous = this, mover = null) }

    /** How long everyone has to see this before that happens. */
    val pause: Duration get() = game.pause(state)

    /** As [Game.timer]. */
    val timer: Duration? = if (outcome == null) game.timer(state) else null

    /** The version it runs from. */
    val timerSince: Int = if (previous != null && previous.timer == timer) previous.timerSince else version

    /** The match once that time is up. */
    fun timeUp(): Match<S> = Match(game, seats, game.timeUp(state), version + 1, previous = this, mover = null)

    /** Every seat with a legal move. */
    val able: Set<Seat> get() = moves.filterValues { it.isNotEmpty() }.keys

    val toAct: Set<Seat> get() = game.waitingOn(state, able)

    fun snapshot(seat: Seat): Snapshot {
        val offered = moves.getValue(seat)
        val promptedSince = if (isPrompted) offered.map { prompts.getValue(seat)[it]?.since } else emptyList()

        return Snapshot(version, game.view(state, seat), offered, offeredSince.getValue(seat), toAct, outcome, promptedSince)
    }

    /**
     * The match after [seat] makes [move], or null when that is not legal or is stale. A move is stale once its seat has
     * moved, or been offered other moves, since the snapshot numbered [seen], as when a second tap lands after the first
     * was played. Seats acting at once do not make each other stale. A move they race to make is good for as long as what
     * prompted it, and stale once that has gone, as when the card it slaps has been covered by one its seat had yet to see.
     * [took] is how long after that the move was made, where it is known.
     */
    fun play(seat: Seat, move: Move, seen: Int, took: Duration? = null): Match<S>? {
        if (!accepts(seat, move, seen)) {
            return null
        }

        val played = choices.getValue(seat).first { it.move.covers(move) }.effect(move)
        val clocked = if (took == null || prompts.getValue(seat)[move] == null) played else game.clocked(played, seat, took)

        // What it writes is no slip of its finger, so more of it may be on its way
        return Match(game, seats, clocked, version + 1, previous = this, mover = seat.takeUnless { move is Move.Write })
    }

    /** Whether [play] would. A move it would not accept now, it will never accept. */
    fun accepts(seat: Seat, move: Move, seen: Int): Boolean =
        moves.getValue(seat).any { it.covers(move) } && seen in maxOf(lastMoved[seat] ?: 0, timedFrom(seat, move))..version

    /** As [Snapshot.timedFrom]. */
    fun timedFrom(seat: Seat, move: Move): Int = prompts.getValue(seat)[move]?.since ?: offeredSince.getValue(seat)

    companion object {
        fun <S> start(game: Game<S>, players: Int, rules: Rules, seed: Long): Match<S> {
            require(players in game.players) { "${game.name} takes ${game.players} players, not $players" }

            return Match(game, seats(players), game.start(players, rules, seed), version = 0, previous = null, mover = null)
        }
    }
}
