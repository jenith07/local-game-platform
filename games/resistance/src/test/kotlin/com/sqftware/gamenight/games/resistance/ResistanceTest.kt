package com.sqftware.gamenight.games.resistance

import com.sqftware.gamenight.games.resistance.Resistance.approve
import com.sqftware.gamenight.games.resistance.Resistance.reject
import com.sqftware.gamenight.table.GameContract
import com.sqftware.gamenight.table.Move
import com.sqftware.gamenight.table.Outcome
import com.sqftware.gamenight.table.Piece
import com.sqftware.gamenight.table.PileId
import com.sqftware.gamenight.table.Print
import com.sqftware.gamenight.table.PrintedCard
import com.sqftware.gamenight.table.Rules
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.legalMoves
import com.sqftware.gamenight.table.making
import com.sqftware.gamenight.table.play
import com.sqftware.gamenight.table.seats
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResistanceContractTest : GameContract<ResistanceState>(Resistance) {
    @Test
    fun whoASeatIsChangesNothingThatShowsWithoutAPeek() = everyMatch { match, told ->
        if (match.outcome == null) assertAlikeWithoutAPeek(match, match.state.copy(roles = match.state.roles.shuffled(Random(1)), seed = 1), told)
    }
}

/** Seat 0 leads, and the spies are the last seats. */
class ResistanceTest {
    private val start = game(5)

    /** With everyone approving of seats 0 and 4. */
    private val mission = start.picking(0, 4).voting(ayes = 5)

    private fun game(players: Int) = Resistance.spies(players).let { ResistanceState(Resistance.LOYAL.take(players - it) + Resistance.SPIES.take(it), Seat(0), seed = 7) }

    private fun ResistanceState.moves(seat: Int) = Resistance.legalMoves(this, Seat(seat))

    private fun ResistanceState.making(seat: Int, move: Move) = Resistance.making(this, Seat(seat), move)

    private fun ResistanceState.pile(id: PileId, by: Int = 1) = Resistance.view(this, Seat(by)).piles.single { it.id == id }

    private fun ResistanceState.picking(vararg team: Int) = team.fold(this) { state, seat -> state.making(leader.index, Move.Point(Seat(seat))) }

    /** With the first so many seats in favor. */
    private fun ResistanceState.voting(ayes: Int) = roles.indices.fold(making(leader.index, Resistance.callVote)) { state, seat -> state.making(seat, if (seat < ayes) approve else reject) }

    private fun ResistanceState.playable(seat: Int): Map<Piece?, Move> {
        val cards = pile(Resistance.cards(Seat(seat)), by = seat).secret

        return moves(seat).associateBy { cards[(it as Move.Play).positions.single()] }
    }

    private fun ResistanceState.playing(seat: Int, card: Print) = making(seat, playable(seat).getValue(PrintedCard(card)))

    /** Sends a team, of whom the [failing] play Fail. */
    private fun ResistanceState.sent(vararg team: Int, failing: Set<Int> = emptySet()) =
        team.fold(picking(*team).voting(roles.size)) { state, seat -> state.playing(seat, if (seat in failing) Print.FAIL else Print.SUCCESS) }

    @Test
    fun thereAreAsManySpiesAsTheRulesSay() {
        val counts = Resistance.players.associateWith { players -> Resistance.start(players, Rules.DEFAULT, seed = 1).roles.count { it in Resistance.SPIES } }

        assertEquals(mapOf(5 to 2, 6 to 2, 7 to 3, 8 to 3, 9 to 3, 10 to 4), counts)
    }

    @Test
    fun onlyTheLeaderPicksAndCallsTheVoteOnceTheTeamIsFull() {
        assertEquals(seats(5).map { Move.Point(it) }, start.moves(0))
        assertEquals(emptyList<Move>(), start.moves(1))
        assertEquals(listOf(Move.Point(Seat(0)), Move.Point(Seat(4)), Resistance.callVote), start.picking(0, 4).moves(0))
        assertEquals(start, start.picking(3, 3))
    }

    @Test
    fun votesAreSeenOnceAllAreInAndUntilTheNextVote() {
        fun ResistanceState.seen() = pile(Resistance.vote(Seat(2))).pieces

        assertEquals(listOf(null), start.picking(0, 1).making(0, Resistance.callVote).making(2, approve).seen())

        val turnedDown = start.picking(0, 1).voting(ayes = 2)
        assertEquals(listOf(PrintedCard(Print.REJECT)), turnedDown.seen())
        assertEquals(emptyList<Piece?>(), turnedDown.picking(0, 1).making(1, Resistance.callVote).seen())
    }

    @Test
    fun aTeamNeedsMoreThanHalfAndOtherwiseTheNextSeatLeads() {
        assertTrue(start.picking(0, 1).voting(ayes = 3).stage is Stage.OnMission)

        game(6).picking(0, 1).voting(ayes = 3).run {
            assertEquals(Stage.Choosing to Seat(1), stage to leader)
            assertEquals(1, rejections)
        }
    }

    @Test
    fun fiveTeamsTurnedDownInARowLoseToTheSpies() {
        val four = (1..4).fold(start) { state, _ -> state.picking(0, 1).voting(ayes = 0) }

        assertNull(Resistance.outcome(four))
        assertEquals(0, four.sent(0, 1).rejections)
        assertEquals(Outcome(listOf(setOf(Seat(3), Seat(4)), setOf(Seat(0), Seat(1), Seat(2)))), Resistance.outcome(four.picking(0, 1).voting(ayes = 0)))
    }

    @Test
    fun onlyASpyMayFailAMissionAndOnlyThoseOnItPlay() {
        assertEquals(setOf(PrintedCard(Print.SUCCESS)), mission.playable(0).keys)
        assertEquals(setOf(PrintedCard(Print.SUCCESS), PrintedCard(Print.FAIL)), mission.playable(4).keys)
        assertEquals(emptyList<Move>(), mission.moves(1))
    }

    @Test
    fun aCardThatIsNotPlayedIsNeverSeenAgain() {
        val played = mission.playing(4, Print.FAIL)

        assertEquals(listOf(Resistance.role(Seat(4))), Resistance.view(played, Seat(4)).piles.filter { it.secret.isNotEmpty() }.map { it.id })
    }

    @Test
    fun whatWasPlayedIsTurnedUpOneByOne() {
        val one = mission.playing(0, Print.SUCCESS)
        val both = Resistance.play(one, Seat(4), one.playable(4).getValue(PrintedCard(Print.SUCCESS)))

        assertEquals(listOf(0, 1, 2, 0), generateSequence(both) { Resistance.onward(it) }.map { state -> state.pile(Resistance.played).pieces.count { it != null } }.toList())
    }

    @Test
    fun oneFailFailsAMission() = assertEquals(listOf(false, true), start.sent(0, 4, failing = setOf(4)).sent(0, 1, 2).results)

    @Test
    fun withSevenPlayersTheFourthMissionTakesTwoFails() {
        val third = game(7).sent(0, 1).sent(0, 1, 6, failing = setOf(6)).sent(0, 1, 6, failing = setOf(6))

        assertEquals(true, third.sent(0, 1, 2, 6, failing = setOf(6)).results.last())
        assertEquals(false, third.sent(0, 1, 5, 6, failing = setOf(5, 6)).results.last())
    }

    @Test
    fun threeSuccessesWinForTheResistanceAndEveryoneIsSeen() {
        val won = start.sent(0, 1).sent(0, 1, 2).sent(0, 1)

        assertEquals(Outcome(listOf(setOf(Seat(0), Seat(1), Seat(2)), setOf(Seat(3), Seat(4)))), Resistance.outcome(won))
        assertEquals(won.roles.map { PrintedCard(it) }, seats(5).map { won.pile(Resistance.role(it)).pieces.single() })
    }

    @Test
    fun spiesKnowEachOtherAndTheRestNobody() {
        fun known(seat: Int) = Resistance.view(start, Seat(seat)).facts.filter { it.isSecret }.map { it.label to it.seats }

        assertEquals(listOf("You're a spy" to emptySet(), "Spy" to setOf(Seat(4))), known(3))
        assertEquals(listOf("You're in the Resistance" to emptySet<Seat>()), known(0))
    }
}
