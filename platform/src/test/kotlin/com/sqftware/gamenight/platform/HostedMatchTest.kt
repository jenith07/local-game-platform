package com.sqftware.gamenight.platform

import com.sqftware.gamenight.table.Countdown
import com.sqftware.gamenight.table.Game
import com.sqftware.gamenight.table.Match
import com.sqftware.gamenight.table.Outcome
import com.sqftware.gamenight.table.Rules
import com.sqftware.gamenight.table.Scramble
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.left
import com.sqftware.gamenight.table.takes
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HostedMatchTest {
    // Seed 0 gives seat 0 the first turn, counting down from 10
    private val links = Match.start(Countdown, players = 2, Rules.DEFAULT, seed = 0).hosted()
    private val first = links[0]
    private val second = links[1]

    @Test
    fun eachSeatsLinkShowsThatSeatsOwnSnapshot() = runBlocking {
        assertEquals(listOf(1, 2), first.snapshots.first().takes)
        assertEquals(emptyList<Int>(), second.snapshots.first().takes)
    }

    @Test
    fun aMoveThroughOneLinkReachesEveryLink() = runBlocking {
        val seen = mutableListOf<Int>()
        val watching = launch { second.snapshots.take(2).toList().mapTo(seen) { it.left } }
        yield()

        first.take(2, seen = 0)
        watching.join()

        assertEquals(listOf(10, 8), seen)
        assertEquals(listOf(1, 2), second.snapshots.first().takes)
    }

    @Test
    fun movesArrivingAtTheSameMomentAreAllPlayed() {
        repeat(200) {
            val everyone = Match.start(Scramble, players = 8, Rules.DEFAULT, seed = 0).hosted()
            val go = CountDownLatch(1)

            val players = everyone.map { link ->
                thread {
                    go.await()
                    link.take(1, seen = 0)
                }
            }
            go.countDown()
            players.forEach { it.join() }

            assertEquals(10 - 8, runBlocking { everyone[0].snapshots.first() }.left)
        }
    }

    @Test
    fun aRefusedMoveChangesNothing() = runBlocking {
        second.take(1, seen = 0)
        first.take(2, seen = 7)

        assertEquals(0, first.snapshots.first().version)
    }

    @Test
    fun theEndOfAMatchIsToldOnceWhateverIsTriedAfterIt() {
        val told = mutableListOf<Outcome>()
        val (first, second) = Match.start(Countdown, players = 2, Rules.DEFAULT.with(Countdown.startOption, 5), seed = 0).hosted { told += it }

        first.take(2, seen = 0)
        second.take(2, seen = 1)
        assertEquals(emptyList<Outcome>(), told)

        first.take(1, seen = 2)
        first.take(1, seen = 3)
        second.take(1, seen = 3)
        assertEquals(1, told.size)
    }

    @Test
    fun whatHappensByItselfDoesSoInAMomentAndNobodyMovesUntilThen() = runBlocking {
        // Every even count but the last goes down by one more on its own
        val falling = object : Game<Countdown.State> by Countdown {
            override fun onward(state: Countdown.State) = if (state.left % 2 == 0) state.copy(left = state.left - 1) else null
        }
        val due = ArrayDeque<() -> Unit>()
        val told = mutableListOf<Outcome>()
        val (first, second) = Match.start(falling, players = 2, Rules.DEFAULT.with(Countdown.startOption, 5), seed = 0).hosted({ _, next -> due += next }) { told += it }

        first.take(1, seen = 0)
        val shown = second.snapshots.first()
        second.take(1, seen = 1)

        assertEquals(4, shown.left)
        assertEquals(emptySet<Seat>(), shown.toAct)
        assertEquals(shown.version, second.snapshots.first().version)

        due.removeFirst()()
        assertEquals(3, second.snapshots.first().left)
        assertEquals(listOf(1, 2), second.snapshots.first().takes)

        second.take(2, seen = 2)
        first.take(1, seen = 3)
        assertEquals(1, told.size)
        assertEquals(0, due.size)
    }

    @Test
    fun timeIsUpForAllWhateverTheyDoMeanwhileUnlessTheyAreDoneFirst() = runBlocking {
        val timed = object : Game<Countdown.State> by Countdown {
            override fun timer(state: Countdown.State) = if (state.left > 2) 3.minutes else null
            override fun timeUp(state: Countdown.State) = state.copy(left = 2)
        }
        val due = ArrayDeque<() -> Unit>()
        fun deal() = Match.start(timed, players = 2, Rules.DEFAULT.with(Countdown.startOption, 5), seed = 0).hosted({ _, next -> due += next })

        val (first, second) = deal()
        val timer = checkNotNull(second.snapshots.first().timer)
        first.take(1, seen = 0)
        assertEquals(timer, second.snapshots.first().timer)

        due.removeFirst()()
        assertEquals(2, second.snapshots.first().left)
        assertNull(second.snapshots.first().timer)

        val (early, late) = deal()
        early.take(2, seen = 0)
        late.take(1, seen = 1)
        due.removeFirst()()
        assertEquals(2, late.snapshots.first().version)
    }
}
