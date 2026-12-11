package com.sqftware.gamenight.games.stratego

import com.sqftware.gamenight.table.Dye
import com.sqftware.gamenight.table.EarlyEnd
import com.sqftware.gamenight.table.GameContract
import com.sqftware.gamenight.table.Move
import com.sqftware.gamenight.table.Outcome
import com.sqftware.gamenight.table.PilePlace
import com.sqftware.gamenight.table.Rules
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.Snapshot
import com.sqftware.gamenight.table.Soldier
import com.sqftware.gamenight.table.SoldierRole
import com.sqftware.gamenight.table.SoldierRole.BOMB
import com.sqftware.gamenight.table.SoldierRole.CAPTAIN
import com.sqftware.gamenight.table.SoldierRole.FLAG
import com.sqftware.gamenight.table.SoldierRole.GENERAL
import com.sqftware.gamenight.table.SoldierRole.LIEUTENANT
import com.sqftware.gamenight.table.SoldierRole.MARSHAL
import com.sqftware.gamenight.table.SoldierRole.MINER
import com.sqftware.gamenight.table.SoldierRole.SCOUT
import com.sqftware.gamenight.table.SoldierRole.SERGEANT
import com.sqftware.gamenight.table.SoldierRole.SPY
import com.sqftware.gamenight.table.Square
import com.sqftware.gamenight.table.legalMoves
import com.sqftware.gamenight.table.play
import com.sqftware.gamenight.table.seats
import com.sqftware.gamenight.table.sensibleMove
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StrategoTest : GameContract<StrategoState>(Stratego) {
    private val ann = Seat(0)
    private val bob = Seat(1)

    override val seeds = 1L..3L

    /** One that is done setting up before long. */
    override fun choose(snapshot: Snapshot, random: Random): Move = checkNotNull(snapshot.sensibleMove(random))

    private fun at(name: String) = Square(name[0] - 'a', name.drop(1).toInt() - 1)

    /** Ann's turn, as red, with these and flags in two corners. */
    private fun turn(hers: Map<String, SoldierRole>, his: Map<String, SoldierRole>): StrategoState {
        val men = listOf(ann to hers + ("a1" to FLAG), bob to his + ("j10" to FLAG)).flatMap { (seat, all) -> all.map { (name, role) -> at(name) to Man(seat, role) } }

        return StrategoState(ann, men.toMap(), seed = 1, ready = setOf(ann, bob))
    }

    private fun StrategoState.step(from: String, to: String) = Stratego.play(this, turn, Move.Play(at(from).pile, listOf(0), at(to).pile))

    private fun StrategoState.attack(from: String, to: String) = step(from, to).settled()

    /** Once the fight is over. */
    private fun StrategoState.settled() = generateSequence(this) { Stratego.onward(it) }.last()

    private fun StrategoState.goals(from: String) = Stratego.legalMoves(this, turn).filterIsInstance<Move.Play>().filter { it.from == at(from).pile }.map { it.to.name }.toSet()

    private fun StrategoState.shown(name: String, to: Seat) = Stratego.view(this, to).piles.single { it.id == at(name).pile }.pieces.single() as Soldier

    /** What is left of an attack by [role] on [other]: who is on the square attacked, and whether the one it came from is empty. */
    private fun fought(role: SoldierRole, other: SoldierRole) = turn(mapOf("e5" to role), mapOf("e6" to other, "j9" to SCOUT)).attack("e5", "e6").run { men[at("e6")] to (at("e5") !in men) }

    @Test
    fun eachSeatStartsWithItsWholeArmyOnItsOwnSideAndItsFlagAtTheBack() {
        for (seed in 1L..50L) {
            val start = Stratego.start(2, Rules.DEFAULT, seed)

            for ((seat, rows) in listOf(ann to 0..3, bob to 6..9)) {
                val own = start.men.filterValues { it.seat == seat }

                assertEquals(army, own.values.groupingBy { it.role }.eachCount())
                assertEquals(40, own.keys.count { it.row in rows })
                assertEquals(if (seat == ann) 0 else 9, own.entries.single { it.value.role == FLAG }.key.row)
            }
        }
    }

    @Test
    fun bothArrangeTheirArmiesAtOnceAndThenRedGoesFirst() {
        val start = Stratego.start(2, Rules.DEFAULT, seed = 1)
        val (one, two) = start.men.filterValues { it.seat == bob }.entries.let { own -> own.first() to own.first { it.value != own.first().value } }

        val swapped = Stratego.play(start, bob, Move.Swap(one.key.pile, 0, two.key.pile, 0))
        assertEquals(two.value to one.value, swapped.men[one.key] to swapped.men[two.key])

        val shuffled = Stratego.play(start, ann, Stratego.shuffle)
        assertNotEquals(start.men, shuffled.men)
        assertNotEquals(shuffled.men, Stratego.play(shuffled, ann, Stratego.shuffle).men)
        assertEquals(start.men.filterValues { it.seat == bob }, shuffled.men.filterValues { it.seat == bob })

        val half = Stratego.play(start, ann, Stratego.start)
        assertTrue(Stratego.legalMoves(half, ann).isEmpty())
        assertEquals("is still arranging", Stratego.view(half, ann).notice?.text)

        val ready = Stratego.play(half, bob, Stratego.start)
        assertEquals(setOf(ready.red), seats(2).filterTo(mutableSetOf()) { Stratego.legalMoves(ready, it).isNotEmpty() })
    }

    @Test
    fun aPieceMovesOneSquareForwardBackOrSidewaysAndNeverIntoALake() {
        val state = turn(mapOf("e5" to CAPTAIN, "c4" to MINER, "b1" to BOMB), mapOf("j9" to SCOUT))

        assertEquals(setOf("e4", "e6", "f5"), state.goals("e5"))
        assertEquals("c5 is a lake", setOf("b4", "d4", "c3"), state.goals("c4"))
        assertEquals(emptySet<String>(), state.goals("a1") + state.goals("b1"))
    }

    @Test
    fun aScoutGoesAsFarAsTheWayIsClearAndMayAttackAtTheEndOfIt() {
        val state = turn(mapOf("e1" to SCOUT, "g1" to MINER), mapOf("e8" to BOMB, "e9" to MINER))

        assertEquals(setOf("f1", "b1", "c1", "d1", "e2", "e3", "e4", "e5", "e6", "e7", "e8"), state.goals("e1"))
    }

    @Test
    fun aScoutGoesUpToWhatItAttacks() {
        val during = turn(mapOf("e1" to SCOUT), mapOf("e8" to MINER)).step("e1", "e8")

        assertEquals(Man(ann, SCOUT) to null, during.men[at("e7")] to during.men[at("e1")])
        assertEquals(Man(bob, MINER) to true, during.settled().run { men[at("e8")] to (at("e7") !in men) })
    }

    @Test
    fun theHigherRankWinsTheSquareAndEqualOnesAreBothOut() {
        assertEquals(Man(ann, CAPTAIN) to true, fought(CAPTAIN, LIEUTENANT))
        assertEquals(Man(bob, CAPTAIN) to true, fought(SERGEANT, CAPTAIN))
        assertEquals(null to true, fought(CAPTAIN, CAPTAIN))
    }

    @Test
    fun aBombTakesAllButAMiner() {
        assertEquals(Man(bob, BOMB) to true, fought(MARSHAL, BOMB))
        assertEquals(Man(ann, MINER) to true, fought(MINER, BOMB))
    }

    @Test
    fun aSpyTakesTheMarshalOnlyByAttackingIt() {
        assertEquals(Man(ann, SPY) to true, fought(SPY, MARSHAL))
        assertEquals(Man(ann, MARSHAL) to true, fought(MARSHAL, SPY))
        assertEquals(Man(bob, GENERAL) to true, fought(SPY, GENERAL))
    }

    @Test
    fun bothPiecesOfAnAttackAreShownToEveryoneAndThenTheWinnerIsHiddenAgain() {
        val before = turn(mapOf("e5" to CAPTAIN), mapOf("e6" to MINER, "j9" to SCOUT))
        assertEquals(Soldier(Dye.RED), before.shown("e5", to = bob))
        assertEquals(Soldier(Dye.RED, CAPTAIN), before.shown("e5", to = ann))

        val during = before.step("e5", "e6")
        assertEquals(Soldier(Dye.RED, CAPTAIN) to Soldier(Dye.BLUE, MINER), during.shown("e5", to = bob) to during.shown("e6", to = ann))
        assertEquals("attacks: Captain against Miner", during.said?.text)

        val won = checkNotNull(Stratego.onward(during))
        assertEquals("before it goes there", Man(ann, CAPTAIN) to null, won.men[at("e5")] to won.men[at("e6")])
        assertEquals("loses a Miner to a Captain", won.said?.text)

        val after = won.settled()
        assertEquals(Soldier(Dye.RED), after.shown("e6", to = bob))
        assertEquals(listOf(Soldier(Dye.BLUE, MINER)), Stratego.view(after, ann).piles.single { it.id == Stratego.lost(bob) }.pieces)
        assertEquals(bob, after.turn)
    }

    @Test
    fun capturingTheFlagWinsAndShowsEverything() {
        val won = turn(mapOf("j9" to SCOUT), mapOf("a10" to MARSHAL)).attack("j9", "j10")

        assertEquals(Outcome(listOf(setOf(ann), setOf(bob))), Stratego.outcome(won))
        assertEquals(Soldier(Dye.BLUE, MARSHAL), won.shown("a10", to = ann))
    }

    @Test
    fun aSeatThatCannotMoveLoses() {
        val won = turn(mapOf("e5" to CAPTAIN), mapOf("e6" to MINER)).attack("e5", "e6")

        assertEquals(Outcome(listOf(setOf(ann), setOf(bob))), Stratego.outcome(won))
        assertEquals(Outcome(listOf(setOf(ann, bob))), Stratego.outcome(turn(mapOf("e5" to MINER), mapOf("e6" to MINER)).attack("e5", "e6")))
    }

    @Test
    fun aPieceMayNotGoBackAndForthMoreThanThreeTimes() {
        val start = turn(mapOf("e1" to CAPTAIN), mapOf("j9" to CAPTAIN))
        val third = start.step("e1", "e2").step("j9", "i9").step("e2", "e1").step("i9", "h9").step("e1", "e2").step("h9", "g9")

        assertFalse("e1" in third.goals("e2"))
        assertTrue("e3" in third.goals("e2"))
        assertTrue("to attack", "e1" in third.copy(men = third.men + (at("e1") to Man(bob, SCOUT))).goals("e2"))
        assertTrue("once it has been elsewhere", "e2" in third.step("e2", "e3").step("g9", "f9").goals("e3"))
    }

    @Test
    fun manyTurnsWithoutAnAttackAreADraw() {
        val quiet = turn(mapOf("e1" to CAPTAIN), mapOf("j9" to CAPTAIN)).copy(quiet = Stratego.QUIET - 1)

        assertEquals(Outcome(listOf(setOf(ann, bob))), Stratego.outcome(quiet.step("e1", "e2")))
    }

    @Test
    fun aDrawMayBeOfferedAndASeatMayResign() {
        val state = turn(mapOf("e1" to CAPTAIN), mapOf("j9" to CAPTAIN))
        assertEquals(Outcome(listOf(setOf(ann, bob))), Stratego.outcome(Stratego.play(Stratego.play(state, ann, EarlyEnd.DRAW.ask), bob, EarlyEnd.DRAW.yes)))
        assertNull(Stratego.outcome(Stratego.play(state, ann, EarlyEnd.RESIGNING.ask)))
    }

    /** All that a seat is sent is the same whatever the other's hidden pieces are. */
    @Test
    fun nothingASeatIsShownDependsOnWhatItMayNotSee() {
        for (match in playthroughs().flatMap { it.matches.filterIndexed { index, _ -> index % 7 == 0 } }) {
            val state = match.state
            if (state.fight != null || state.winners.isNotEmpty()) continue

            for (seat in seats(2)) {
                val (theirs, own) = state.men.entries.partition { it.value.seat != seat }
                val mixed = own.associate { it.key to it.value } + theirs.map { it.key }.zip(theirs.map { it.value }.shuffled(Random(1)))
                val other = state.copy(men = mixed)

                assertEquals(Stratego.view(state, seat), Stratego.view(other, seat))
                assertEquals(Stratego.legalMoves(state, seat), Stratego.legalMoves(other, seat))
            }
        }
    }

    @Test
    fun eachSeatSeesTheBoardFromItsOwnSideAndNothingInTheLakes() {
        val state = Stratego.start(2, Rules.DEFAULT, seed = 1)
        fun cell(seat: Seat) = Stratego.view(state, seat).piles.single { it.id == at("a1").pile }.place as PilePlace.Cell

        assertEquals(0 to 9, cell(ann).run { column to row })
        assertEquals(9 to 0, cell(bob).run { column to row })
        assertEquals(92, Stratego.view(state, ann).piles.count { it.place is PilePlace.Cell })
    }
}
