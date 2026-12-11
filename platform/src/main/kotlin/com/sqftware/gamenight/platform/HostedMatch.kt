package com.sqftware.gamenight.platform

import com.sqftware.gamenight.table.Match
import com.sqftware.gamenight.table.Move
import com.sqftware.gamenight.table.Outcome
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.Timer
import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** The longest a race is held up for one line, and so the most of a line's delay that is made up for. */
internal val LONGEST_WAIT = 300.milliseconds

/**
 * [after] milliseconds from when version [since] of a match was shown, which on each device is a time of its own: a seat
 * that was shown it later has as long to answer it.
 */
@Serializable
internal data class Moment(val since: Int, val after: Long)

/** Runs this match on this device, and answers with a link to each of its seats. [onOver] is told once how it ends. */
fun Match<*>.hosted(pace: Pace = Pace.UNHURRIED, onOver: (Outcome) -> Unit = {}): List<SeatLink> =
    HostedMatch(this, pace = pace, onOver = onOver).links

/**
 * A match run on this device. The moves of a race are played in the order they were made, which is not the order they get
 * here in, or whoever hosts would win: each is held until [hearOut] has heard from its rivals on anything they did up to that
 * [Moment]. A guest is taken at its word for when, since players are friends. [onOver] is told once how the match ends.
 */
internal class HostedMatch(
    match: Match<*>,
    private val clock: TimeSource.WithComparableMarks = TimeSource.Monotonic,
    private val hearOut: suspend (rivals: Set<Seat>, upTo: Moment) -> Unit = { _, _ -> },
    private val pace: Pace = Pace.UNHURRIED,
    private val onOver: (Outcome) -> Unit = {},
) {
    private class Held(val seat: Seat, val move: Move, val seen: Int, val made: ComparableTimeMark, val took: Duration)

    private val current = MutableStateFlow(match)
    private val lock = Any()

    // Both only under the lock: when each version was first shown, and the moves of a race yet to be played
    private val shown = mutableListOf(clock.markNow())
    private val held = mutableListOf<Held>()

    val links: List<SeatLink> = match.seats.map { seat ->
        object : SeatLink {
            override val seat = seat
            override val snapshots = current.map { match -> match.snapshot(seat).copy(timer = match.timer?.let { Timer(it, synchronized(lock) { shown[match.timerSince] } + it) }) }

            override fun play(move: Move, seen: Int) = play(seat, move, seen, after = null)
        }
    }

    init {
        synchronized(lock) {
            runTimer()
            goOnward()
        }
    }

    /** As [SeatLink.play], for a move that another device says took [after] milliseconds. One it says nothing of is made as it gets here. */
    fun play(seat: Seat, move: Move, seen: Int, after: Long?) = synchronized(lock) {
        val match = current.value

        when {
            // As a second tap before the first is played would be
            !match.accepts(seat, move, seen) || held.any { it.seat == seat } -> Unit
            match.isRace -> hold(seat, move, seen, after)
            else -> make(seat, move, seen)
        }
    }

    private fun hold(seat: Seat, move: Move, seen: Int, after: Long?) {
        val now = clock.markNow()
        val since = current.value.timedFrom(seat, move)
        val made = if (after == null) now else (shown[since] + after.milliseconds).coerceIn(maxOf(now - LONGEST_WAIT, shown[since]), now)
        val took = made - shown[since]

        val holding = Held(seat, move, seen, made, took).also { held += it }
        val rivals = current.value.able - held.map { it.seat }.toSet()
        val upTo = Moment(since, took.inWholeMilliseconds)

        // It belongs to no one line, and has nothing to do but wait for them
        CoroutineScope(Dispatchers.Unconfined).launch {
            hearOut(rivals, upTo)
            release(holding)
        }
    }

    /** Plays [heard], after whatever turned out to have been made before it. */
    private fun release(heard: Held) = synchronized(lock) {
        if (heard in held) {
            held.filter { it.made <= heard.made }.sortedBy { it.made }.forEach { make(it.seat, it.move, it.seen, it.took) }
        }
    }

    private fun make(seat: Seat, move: Move, seen: Int, took: Duration? = null) {
        current.value.play(seat, move, seen, took)?.let(::reach)
    }

    private fun reach(next: Match<*>) {
        shown += clock.markNow()
        current.value = next
        // The move just made, and any that it made stale, which are not to keep their seats from moving
        held.removeAll { !next.accepts(it.seat, it.move, it.seen) }
        // Only the last move of all leads to an outcome, since nothing is legal after it
        next.outcome?.let(onOver)
        runTimer()
        goOnward()
    }

    /** The one that has just begun, if one has. */
    private fun runTimer() {
        val match = current.value
        val lasts = match.timer.takeIf { match.timerSince == match.version } ?: return

        pace.after(lasts) { synchronized(lock) { if (current.value.timerSince == match.version) reach(current.value.timeUp()) } }
    }

    /** Nobody can move until what happens by itself has, so only the end of their time can come first. */
    private fun goOnward() {
        val match = current.value

        match.onward?.let { next -> pace.after(match.pause) { synchronized(lock) { if (current.value === match) reach(next) } } }
    }
}
