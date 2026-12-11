package com.sqftware.gamenight.platform

import com.sqftware.gamenight.table.Move
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.Snapshot
import java.io.IOException
import java.util.concurrent.ConcurrentSkipListMap
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// How often a guest asks for its seat back, and how long it waits each time for an answer
private val ASK_EVERY = 2.seconds
private val ANSWERED_WITHIN = 5.seconds

/**
 * How a guest stands with a host's table, with the [key] to get its seat back should its line drop. A guest that is
 * [returning] has lost its line and is asking for its seat back: [place] is then as it last was.
 */
data class Visit(
    val place: Place? = null,
    val key: String? = null,
    val parted: Parting? = null,
    val returning: Boolean = false,
) {
    val sign get() = place?.run { Sign(host, game) }
}

/**
 * A player on a device that is not the host's. It trusts the host with the game, not with its own screen: what it reads
 * out is cut to fit, and a table that names a seat nobody has is one it cannot read.
 */
class Guest(private val clock: TimeSource = TimeSource.Monotonic) {
    private inner class Link(val match: Int, override val seat: Seat, first: Snapshot) : SeatLink {
        private val latest = MutableStateFlow(first)
        private val shown = ConcurrentSkipListMap<Int, TimeMark>().apply { put(first.version, clock.markNow()) }

        override val snapshots: Flow<Snapshot> get() = latest

        override fun play(move: Move, seen: Int) {
            val after = latest.value.timedFrom(move)?.let(::shownFor)

            outbox.trySend(FromGuest.Play(match, seen, move, after?.inWholeMilliseconds).written())
        }

        fun show(snapshot: Snapshot) {
            shown.putIfAbsent(snapshot.version, clock.markNow())
            latest.value = snapshot
        }

        /** Has what is shown next timed afresh, on a new line. */
        fun comeBack() = shown.clear()

        /** How long it is until [moment] here. */
        fun until(moment: Moment): Duration = shownFor(moment.since)?.let { moment.after.milliseconds - it } ?: Duration.ZERO

        /**
         * A version this device was never shown, since another soon followed it, was as good as shown with the next. Null for one
         * that came up while this device was away, which nobody can say how late it was shown.
         */
        private fun shownFor(version: Int): Duration? {
            val first = shown.firstEntry()?.key ?: return null

            return if (first > 0 && version <= first) null else shown.ceilingEntry(version)?.value?.elapsedNow() ?: Duration.ZERO
        }
    }

    // A move is made from a screen, which cannot wait on the line, so it is queued for the one coroutine that sends
    private val outbox = Channel<String>(Channel.UNLIMITED)
    private val standing = MutableStateFlow(Visit())
    private var link: Link? = null

    val visit: StateFlow<Visit> = standing.asStateFlow()

    /**
     * Asks over [line] for a seat, or with [key] for the seat it had, then follows the table until the host says goodbye or
     * the line goes down. Call this or [stay], once.
     */
    suspend fun join(line: Connection, name: String, key: String? = null) = untilParted(key) { follow(line, name, key) }

    /**
     * As [join], except that once seated, a guest whose line goes down asks for its seat back, for as long as [patience],
     * each time over a new line from [reach], which fails as [Route.visit] does if there is none to be had.
     */
    suspend fun stay(name: String, key: String?, patience: Duration, reach: suspend (suspend (Connection) -> Unit) -> Unit) = untilParted(key) {
        suspend fun visit(key: String?) {
            try {
                reach { line -> follow(line, name, key) }
            } catch (old: OldInviteException) {
                parted(Parting.OLD_INVITE)
            } catch (unreachable: IOException) {
                // As good as a line that went down at once
            }
        }

        visit(key)

        while (standing.value.run { place != null && parted == null && !returning }) {
            standing.update { it.copy(returning = true) }

            unlessStillReturningAfter(patience) {
                while (standing.value.returning) {
                    delay(ASK_EVERY)
                    unlessStillReturningAfter(ANSWERED_WITHIN) { visit(standing.value.key) }
                }
            }
        }
    }

    /** Runs [attempt] to its end, unless [wait] goes by without this guest getting its seat back. */
    private suspend fun unlessStillReturningAfter(wait: Duration, attempt: suspend () -> Unit) = coroutineScope {
        val attempting = launch { attempt() }
        val waiting = launch {
            delay(wait)
            if (standing.value.returning) attempting.cancel()
        }

        attempting.join()
        waiting.cancel()
    }

    /** Votes for [game] to be played next, or no longer does. */
    fun vote(game: String, isFor: Boolean) {
        outbox.trySend(FromGuest.Vote(game, isFor).written())
    }

    private suspend fun untilParted(key: String?, visit: suspend () -> Unit) {
        try {
            visit()
        } finally {
            // However the line went down, even by failing, the screen following this visit has to hear that it is over
            if (standing.value.parted == null) {
                parted(if ((key ?: standing.value.key) == null) Parting.UNREACHABLE else Parting.LOST)
            }
        }
    }

    private suspend fun follow(line: Connection, name: String, key: String?) = coroutineScope {
        link?.comeBack()
        // Moves meant for a line that went down are sent ahead of asking for a seat, and so come to nothing: the table may
        // have moved on since
        launch { for (message in outbox) line.send(message) }
        outbox.trySend(FromGuest.Join(PROTOCOL, TABLE_WIRE, name, key).written())

        line.incoming.takeWhile { text -> readFromHost(text)?.let { heard(it) } ?: passedOver(text) }.collect()
        coroutineContext.cancelChildren()
    }

    /**
     * As [heard], for what cannot be read: a later host may say things this app has yet to learn, but a game it cannot show
     * is no use to its player.
     */
    private fun passedOver(text: String): Boolean = standing.value.place == null || !isShowing(text) || parted(Parting.OTHER_VERSION)

    /** Answers whether there is any more to listen for. */
    private fun CoroutineScope.heard(message: FromHost): Boolean {
        when (message) {
            is FromHost.Seated -> {
                if ((message.away + message.seat + message.ballot.orEmpty().flatMap { it.votes }).any { it.index !in message.players.indices }) {
                    return parted(Parting.OTHER_VERSION)
                }

                // What a game last showed fits only the same seat at a table of as many, and another key is to a table
                // that has begun afresh
                val before = standing.value
                val players = message.players.map { it.shown() }
                val same = before.key == message.key && before.place?.players?.size == players.size
                link = link?.takeIf { same && it.match == message.match && it.seat == message.seat }
                val match = message.match?.let { matchName(message.key, it) }
                val place = Place(message.game.shown(), players, message.seat, link, message.away, message.guide.shown(), message.standings.shown(), match, message.look, message.ballot?.shown())
                standing.value = Visit(place, message.key)
            }

            is FromHost.Showing -> standing.value.place?.let { place ->
                val showing = link?.takeIf { it.match == message.match }

                if ((message.toAct + message.places.orEmpty().flatten()).any { it.index !in place.players.indices }) {
                    return parted(Parting.OTHER_VERSION)
                } else if (showing != null) {
                    showing.show(message.snapshot)
                } else {
                    link = Link(message.match, place.seat, message.snapshot)
                    standing.update { it.copy(place = place.copy(link = link)) }
                }
            }

            is FromHost.Parted -> return parted(message.why)

            is FromHost.Call -> {
                val wait = link?.takeIf { it.match == message.match }?.until(message.upTo) ?: Duration.ZERO

                launch {
                    delay(wait.coerceAtMost(LONGEST_WAIT))
                    outbox.trySend(FromGuest.Heard(message.call).written())
                }
            }
        }

        return true
    }

    /** Answers that there is nothing more to listen for. */
    private fun parted(why: Parting): Boolean {
        standing.update { it.copy(parted = why, returning = false) }

        return false
    }
}
