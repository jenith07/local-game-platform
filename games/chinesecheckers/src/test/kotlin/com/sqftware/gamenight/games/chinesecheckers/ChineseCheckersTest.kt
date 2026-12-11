package com.sqftware.gamenight.games.chinesecheckers

import com.sqftware.gamenight.table.GameContract
import com.sqftware.gamenight.table.Move
import com.sqftware.gamenight.table.Outcome
import com.sqftware.gamenight.table.PilePlace
import com.sqftware.gamenight.table.Rules
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.Snapshot
import com.sqftware.gamenight.table.legalMoves
import com.sqftware.gamenight.table.making
import com.sqftware.gamenight.table.play
import com.sqftware.gamenight.table.seats
import com.sqftware.gamenight.table.sensibleMove
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChineseCheckersTest : GameContract<ChineseCheckersState>(ChineseCheckers) {
    private val ann = Seat(0)
    private val bob = Seat(1)

    override val seeds = 1L..1L

    /** Marbles that wander never all arrive. */
    override fun choose(snapshot: Snapshot, random: Random): Move = checkNotNull(snapshot.sensibleMove(random))

    private fun turn(hers: List<Hole>, his: List<Hole> = emptyList()) = ChineseCheckersState(2, hers.associateWith { ann } + his.associateWith { bob }, ann, said = null)

    private fun ChineseCheckersState.goes(from: Hole): Set<Hole> =
        ChineseCheckers.legalMoves(this, turn).filterIsInstance<Move.Play>().filter { it.from == from.pile }.mapTo(mutableSetOf()) { move -> star.single { it.pile == move.to } }

    private fun move(from: Hole, to: Hole) = Move.Play(from.pile, listOf(0), to.pile)

    @Test
    fun theStarHasSixPointsOfTenHolesAndEverySeatSeesItsOwnNearest() {
        assertEquals(121, star.size)
        assertEquals(List(6) { 10 }, (0 until 6).map { point(it).size })

        for (players in ChineseCheckers.players) {
            val start = ChineseCheckers.start(players, Rules.DEFAULT, seed = 1)

            for (seat in seats(players)) {
                val rows = ChineseCheckers.view(start, seat).piles.associate { it.id to (it.place as PilePlace.Cell).row }
                assertEquals("$players players, $seat", listOf(13, 13, 13, 13, 14, 14, 14, 15, 15, 16), start.marbles.filterValues { it == seat }.keys.map { rows.getValue(it.pile) }.sorted())
            }
        }
    }

    @Test
    fun aMarbleStepsToAnyEmptyHoleBesideIt() {
        val at = Hole(0, 0)

        assertEquals(at.beside.toSet(), turn(listOf(at)).goes(at))
        assertEquals(at.beside.drop(1).toSet(), turn(listOf(at), listOf(Hole(1, 0), Hole(2, 0))).goes(at))
    }

    @Test
    fun itHopsOverAnyonesAgainAndAgainAndIsSeenToAtEach() {
        val at = Hole(0, 0)
        val before = turn(listOf(at, Hole(1, 0)), listOf(Hole(2, 1)))
        assertEquals(at.beside.toSet() - Hole(1, 0) + Hole(2, 0) + Hole(2, 2), before.goes(at))

        val first = ChineseCheckers.play(before, ann, move(at, Hole(2, 2)))
        assertEquals(ann, first.marbles[Hole(2, 0)])

        val then = checkNotNull(ChineseCheckers.onward(first))
        assertEquals(setOf(Hole(1, 0), Hole(2, 1), Hole(2, 2)), then.marbles.keys)
        assertEquals(bob, then.turn)
        assertNull(ChineseCheckers.onward(then))
    }

    @Test
    fun itMayHopThroughAPointOfNoneOfItsOwnButNotStopThere() {
        assertTrue(Hole(-5, 4) !in turn(listOf(Hole(-4, 4))).goes(Hole(-4, 4)))

        val goes = turn(listOf(Hole(-4, 2)), listOf(Hole(-5, 3), Hole(-5, 4))).goes(Hole(-4, 2))
        assertTrue(Hole(-4, 4) in goes)
        assertTrue(Hole(-6, 4) !in goes)
    }

    @Test
    fun itStaysInThePointItWasGoingTo() {
        val at = Hole(1, -5)

        assertEquals(setOf(Hole(2, -5), Hole(2, -6)), turn(listOf(at)).goes(at))
    }

    @Test
    fun theFirstToFillThePointAcrossWins() {
        val goal = point(3)
        val won = ChineseCheckers.making(turn(goal - Hole(1, -5) + Hole(1, -4), listOf(Hole(0, 0))), ann, move(Hole(1, -4), Hole(1, -5)))

        assertEquals(Outcome(listOf(setOf(ann), setOf(bob))), ChineseCheckers.outcome(won))
    }

    @Test
    fun nobodyCanBlockAPointByStayingInItSinceAMarbleMaySwapPlacesWithThem() {
        val (from, stays) = Hole(1, -4) to Hole(1, -5)
        val swapped = ChineseCheckers.making(turn(point(3) - stays + from, listOf(stays)), ann, move(from, stays))
        assertEquals(bob, swapped.marbles[from])
        assertEquals(ann, swapped.winner)

        val hopped = ChineseCheckers.making(turn(listOf(Hole(1, -3), from), listOf(stays)), ann, move(Hole(1, -3), stays))
        assertEquals(mapOf(Hole(1, -3) to bob, from to ann, stays to ann), hopped.marbles)
    }

    @Test
    fun noMarbleTakesThePlaceOfAnotherAnywhereElse() {
        assertTrue(Hole(1, 0) !in turn(listOf(Hole(0, 0)), listOf(Hole(1, 0))).goes(Hole(0, 0)))
        assertTrue("nor of its own side", Hole(1, -5) !in turn(listOf(Hole(1, -4), Hole(1, -5))).goes(Hole(1, -4)))
        assertTrue("nor once it is there", Hole(2, -5) !in turn(listOf(Hole(1, -5)), listOf(Hole(2, -5))).goes(Hole(1, -5)))
    }
}
