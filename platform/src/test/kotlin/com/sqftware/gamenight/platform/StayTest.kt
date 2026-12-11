package com.sqftware.gamenight.platform

import com.sqftware.gamenight.table.Countdown
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.left
import com.sqftware.gamenight.table.takes
import java.io.IOException
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** A guest that stays at a table for as long as it can get back to it, on a clock that only a test moves. */
@OptIn(ExperimentalCoroutinesApi::class)
class StayTest {
    // Countdown gives the first turn to the seat its seed names
    private var firstTurn = Seat(0)
    private val room = Room(Countdown, host = "Ann", seeds = { firstTurn.index.toLong() })
    private val guest = Guest()
    private val now get() = guest.visit.value

    // When each line was asked for, and the ends of those there were
    private val asked = mutableListOf<Long>()
    private val ends = mutableListOf<TestLine>()

    private suspend fun TestScope.reachTheRoom(visit: suspend (Connection) -> Unit) {
        val (hostEnd, guestEnd) = connectedLines()
        ends += guestEnd
        backgroundScope.launch { room.serve(hostEnd) }

        try {
            visit(guestEnd)
        } finally {
            guestEnd.close()
        }
    }

    /** A guest that reaches the room by [reach], which is told how many times it has been asked. */
    private fun TestScope.stay(reach: suspend (times: Int, visit: suspend (Connection) -> Unit) -> Unit = { _, visit -> reachTheRoom(visit) }) =
        backgroundScope.launch {
            guest.stay("Bea", key = null, patience = 30.seconds) { visit ->
                asked += currentTime
                reach(asked.size, visit)
            }
        }.also { runCurrent() }

    private fun TestScope.dropTheLine() {
        backgroundScope.launch { ends.last().close() }
        runCurrent()
    }

    private suspend fun dealt(): SeatLink {
        room.deal()

        return guest.link()
    }

    @Test
    fun aGuestWhoseLineDropsMidGameComesBackToItsSeatAndTheSameGame() = runTest {
        stay()
        val link = dealt()
        val before = now

        dropTheLine()
        assertEquals(before.copy(returning = true), now)
        room.hostLink().take(2, seen = 0)

        advanceTimeBy(2.seconds + 1.seconds)

        assertEquals(listOf(0L, 2_000L), asked)
        assertEquals(before, now)
        assertSame(link, now.place?.link)
        assertEquals(listOf(1, 2), link.snapshots.first { it.left == 8 }.takes)
    }

    @Test
    fun aGuestThatIsBackPlaysOn() = runTest {
        stay()
        val link = dealt()
        dropTheLine()
        room.hostLink().take(2, seen = 0)
        advanceTimeBy(3.seconds)

        link.take(1, seen = 1)
        runCurrent()

        assertEquals(7, room.hostLink().snapshots.first().left)
    }

    @Test
    fun aMoveMadeWithNoLineToCarryItIsNotMadeLater() = runTest {
        firstTurn = Seat(1)
        stay()
        val link = dealt()
        dropTheLine()

        link.take(1, seen = 0)
        advanceTimeBy(3.seconds)

        assertFalse(now.returning)
        assertEquals(0, room.hostLink().snapshots.first().version)
    }

    @Test
    fun aGuestGoesOnAskingForAsLongAsItHasPatience() = runTest {
        stay { times, visit -> if (times == 1) reachTheRoom(visit) else throw IOException("out of range") }
        dealt()
        dropTheLine()

        advanceTimeBy(30.seconds)
        assertTrue(now.returning)
        assertNull(now.parted)

        runCurrent()
        assertFalse(now.returning)
        assertEquals(Parting.LOST, now.parted)
        assertEquals(List(15) { it * 2_000L }, asked.take(15))

        advanceTimeBy(1.hours)
        assertTrue("asked again after giving up: $asked", asked.last() <= 30_000)
    }

    @Test
    fun aTableThatNeverAnswersIsAskedAgain() = runTest {
        stay { times, visit -> if (times == 2) awaitCancellation() else reachTheRoom(visit) }
        dealt()
        dropTheLine()

        advanceTimeBy(2.seconds + 5.seconds + 2.seconds + 1.seconds)

        assertEquals(listOf(0L, 2_000L, 9_000L), asked)
        assertFalse(now.returning)
    }

    @Test
    fun aGuestThatIsBackStaysHoweverLongTheGame() = runTest {
        stay()
        dealt()
        dropTheLine()

        advanceTimeBy(1.hours)

        assertEquals(2, asked.size)
        assertFalse(now.returning)
        assertNull(now.parted)
    }

    @Test
    fun aGuestComesBackAsOftenAsItsLineDropsWithAsMuchPatienceEachTime() = runTest {
        stay { times, visit -> if (times % 10 == 1) reachTheRoom(visit) else throw IOException("out of range") }
        dealt()

        repeat(3) {
            dropTheLine()
            assertTrue(now.returning)
            advanceTimeBy(21.seconds)
            assertFalse(now.returning)
        }
        assertNull(now.parted)
    }

    @Test
    fun aTableTheHostClosedIsNotAskedForAgain() = runTest {
        val staying = stay()
        dealt()

        room.close()
        staying.join()

        assertEquals(Parting.ENDED, now.parted)
        assertEquals(1, asked.size)
    }

    @Test
    fun aTableThatClosedWhileAGuestWasAwayIsNotAskedForAgain() = runTest {
        val staying = stay()
        dealt()
        dropTheLine()

        room.close()
        staying.join()

        assertEquals(Parting.ENDED, now.parted)
        assertFalse(now.returning)
        assertEquals(2, asked.size)
    }

    @Test
    fun aGuestTurnedAwayAsItComesBackIsToldWhyAtOnce() = runTest {
        val staying = stay()
        dropTheLine()
        backgroundScope.join(room, "Cy").place()
        room.deal()

        staying.join()

        assertEquals(Parting.UNDER_WAY, now.parted)
        assertEquals(listOf(0L, 2_000L), asked)
    }

    @Test
    fun aGuestThatDropsOutOfTheLobbyIsSeatedThereAgain() = runTest {
        stay()
        dropTheLine()
        backgroundScope.join(room, "Cy").place()

        advanceTimeBy(3.seconds)

        assertEquals(listOf("Ann", "Cy", "Bea"), now.place?.players)
        assertEquals(Seat(2), now.place?.seat)
    }

    @Test
    fun aGuestThatWasNeverSeatedAsksOnlyOnce() = runTest {
        val staying = stay { _, _ -> throw IOException("out of range") }

        staying.join()

        assertEquals(Visit(parted = Parting.UNREACHABLE), now)
        assertEquals(1, asked.size)
    }

    @Test
    fun aGuestWhoseHostHasOpenedAnotherTableIsToldSoAtOnce() = runTest {
        val staying = stay { times, visit -> if (times == 1) reachTheRoom(visit) else throw OldInviteException() }
        dropTheLine()

        staying.join()

        assertEquals(Parting.OLD_INVITE, now.parted)
        assertEquals(listOf(0L, 2_000L), asked)
    }

    @Test
    fun aGuestThatLeavesWhileItHasNoLineAsksNoMore() = runTest {
        val staying = stay { times, visit -> if (times == 1) reachTheRoom(visit) else throw IOException("out of range") }
        dealt()
        dropTheLine()
        advanceTimeBy(5.seconds)
        val before = asked.size

        staying.cancel()
        advanceTimeBy(1.hours)

        assertEquals(before, asked.size)
    }
}
