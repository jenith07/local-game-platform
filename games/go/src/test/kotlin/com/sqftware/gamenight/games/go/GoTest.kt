package com.sqftware.gamenight.games.go

import com.sqftware.gamenight.table.Dye
import com.sqftware.gamenight.table.EarlyEnd
import com.sqftware.gamenight.table.GameContract
import com.sqftware.gamenight.table.Glow
import com.sqftware.gamenight.table.Move
import com.sqftware.gamenight.table.Orb
import com.sqftware.gamenight.table.Outcome
import com.sqftware.gamenight.table.PilePlace
import com.sqftware.gamenight.table.Rules
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.Snapshot
import com.sqftware.gamenight.table.Square
import com.sqftware.gamenight.table.legalMoves
import com.sqftware.gamenight.table.other
import com.sqftware.gamenight.table.play
import com.sqftware.gamenight.table.sensibleMove
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoTest : GameContract<GoState>(Go) {
    private val ann = Seat(0)
    private val bob = Seat(1)

    override val seeds = 1L..1L

    /** One that passes now and then, or a board is filled and emptied over and over. */
    override fun choose(snapshot: Snapshot, random: Random): Move = checkNotNull(snapshot.sensibleMove(random))

    /** Ann's turn, as black, with the stones as in [rows], hers being X, in the far left corner of a board of nine lines. */
    private fun turn(vararg rows: String): GoState {
        val stones = rows.flatMapIndexed { down, row -> row.mapIndexedNotNull { column, sign -> mapOf('X' to ann, 'O' to bob)[sign]?.let { Square(column, 8 - down) to it } } }.toMap()

        return GoState(9, ann, stones, past = setOf(stones.stamp), said = null)
    }

    private fun at(name: String) = Square(name[0] - 'a', name.drop(1).toInt() - 1)

    private fun place(seat: Seat, name: String) = Move.Play(Go.bowl(seat), listOf(0), at(name).pile)

    private fun GoState.place(name: String) = Go.play(this, turn, place(turn, name))

    private fun GoState.take(name: String) = Go.play(this, turn, Move.Take(at(name).pile, Go.lid(turn)))

    private fun GoState.say(seat: Seat, said: Move.Say) = Go.play(this, seat, said)

    private fun GoState.agree(seat: Seat) = say(seat, Go.agree(this))

    private fun GoState.mayPlace(name: String) = place(turn, name) in Go.legalMoves(this, turn)

    /** Once both have passed. */
    private fun GoState.counted() = say(turn, Go.pass).run { say(turn, Go.pass) }

    private fun GoState.mark(seat: Seat, name: String) = Go.play(this, seat, Go.mark(at(name)))

    @Test
    fun aBoardStartsEmptyAndEitherSeatMayBeBlack() {
        val starts = (1L..20L).map { Go.start(2, Rules.DEFAULT, it) }

        assertEquals(setOf(ann, bob), starts.mapTo(mutableSetOf()) { it.black })
        assertTrue(starts.all { it.turn == it.black && it.stones.isEmpty() })
        assertEquals(81 + 2, Go.legalMoves(starts.first(), starts.first().turn).size)
        assertEquals(361 + 4, Go.view(Go.start(2, Rules.DEFAULT.with(Go.sizeOption, 19), seed = 1), ann).piles.size)
    }

    @Test
    fun aStoneGoesOnAnyEmptyCrossingAndThenItIsTheOtherSeatsTurn() {
        val placed = turn("X").place("e5")

        assertEquals(ann, placed.stones[at("e5")])
        assertEquals(bob, placed.turn)
        assertFalse(placed.mayPlace("e5"))
        assertTrue(Go.legalMoves(placed, ann).isEmpty())
        assertEquals(Glow.MOVED, Go.view(placed, bob).piles.single { it.id == at("e5").pile }.glow[0])
    }

    @Test
    fun onALargeBoardAStoneIsPlacedByTheSecondTap() {
        val aimed = Go.start(2, Rules.DEFAULT.with(Go.sizeOption, 19), seed = 1).place("e5")
        assertEquals(setOf(0), Go.view(aimed, aimed.turn).piles.single { it.id == at("e5").pile }.faded)

        val moved = aimed.place("f5")
        assertEquals(emptyMap<Square, Seat>() to moved.black, moved.stones to moved.turn)

        val placed = moved.place("f5")
        assertEquals(mapOf(at("f5") to placed.black) to placed.black.other, placed.stones to placed.turn)
    }

    @Test
    fun aGroupWithNoEmptyCrossingBesideItIsTakenOffByHand() {
        val caught = turn(".OO.", "XXX.").place("a9").place("i1").place("d9")

        assertEquals(setOf(setOf(at("b9"), at("c9"))), caught.captured)
        assertEquals(ann, caught.turn)
        assertEquals(setOf(Move.Take(at("b9").pile, Go.lid(ann)), Move.Take(at("c9").pile, Go.lid(ann))), Go.legalMoves(caught, ann).toSet())
        assertEquals("captures 2 stones", caught.said?.text)

        val taken = caught.take("c9")
        assertNull(taken.stones[at("b9")])
        assertEquals(listOf(2, 0), taken.taken)
        assertEquals(bob, taken.turn)
    }

    @Test
    fun eachGroupCaughtAtOnceIsTakenOffOnItsOwn() {
        val caught = turn("O.OX", "X.X.").place("b8").place("i1").place("b9")

        assertEquals(2, caught.captured.size)
        assertEquals(ann, caught.take("a9").turn)
        assertEquals(bob, caught.take("a9").take("c9").turn)
    }

    @Test
    fun aStoneMayNotBePlacedWhereItOrItsGroupIsCapturedUnlessItCaptures() {
        assertFalse(turn(".O", "O.").mayPlace("a9"))
        assertFalse(turn(".XO", "OO.").mayPlace("a9"))
        assertTrue(turn(".XO", "OOX", "XX.").place("i1").place("i2").mayPlace("a9"))
        assertTrue(turn(".OX", "OX.", "X..").mayPlace("a9"))
    }

    @Test
    fun theBoardMayNotBePutBackAsItWas() {
        val ko = turn(".XO.", "XO.O", ".XO.").place("c8").take("b8")

        assertFalse("retaken at once", ko.mayPlace("b8"))
        assertTrue("retaken later", ko.place("i1").place("i2").mayPlace("b8"))
    }

    @Test
    fun twoPassesInARowEndThePlay() {
        val passed = turn("X").say(ann, Go.pass)
        assertNull(passed.dead)
        assertEquals("passes", passed.said?.text)
        assertNull("not in a row", passed.place("e5").say(ann, Go.pass).dead)

        val over = passed.say(bob, Go.pass)
        assertEquals(emptySet<Square>(), over.dead)
        assertNull(Go.outcome(over))
        assertEquals(setOf(ann, bob), Go.waitingOn(over, setOf(ann, bob)))
    }

    @Test
    fun bothAgreeOnWhichStonesAreDead() {
        val over = turn("XO", "XX").counted()
        val marked = over.mark(bob, "b9")
        assertEquals(setOf(at("b9")), marked.dead)
        assertEquals(setOf(0), Go.view(marked, ann).piles.single { it.id == at("b9").pile }.faded)
        assertEquals("a second tap undoes it", emptySet<Square>(), marked.mark(ann, "b9").dead)

        val half = marked.agree(ann)
        assertEquals(setOf(bob), Go.waitingOn(half, setOf(ann, bob)))
        assertEquals("what was agreed on has changed", emptySet<Seat>() to marked.said, half.mark(bob, "a9").run { agreed to said })
        assertNotEquals(Go.legalMoves(over, ann), Go.legalMoves(marked, ann))
        assertEquals(Outcome(listOf(setOf(ann), setOf(bob))), Go.outcome(half.agree(bob)))
    }

    @Test
    fun eitherMayHaveThemPlayOn() {
        val on = turn("X").counted().mark(ann, "a9").say(bob, Go.playOn)

        assertNull(on.dead)
        assertEquals(ann, on.turn)
        assertNull("two more passes are needed", on.say(ann, Go.pass).dead)
    }

    @Test
    fun eachStoneAndEachEmptyCrossingThatOnlyOneSeatSurroundsIsAPoint() {
        val wall = Array(9) { "...XO...." }
        val end = turn(*wall).counted()

        assertEquals(listOf("Black 36", "White 52½"), Go.view(end, ann).facts.map { "${it.label} ${it.value}" })
        assertEquals("wins, 52½ to 36", end.agree(ann).agree(bob).said?.text)

        assertEquals(listOf(Orb(Dye.BLACK, isMark = true)), Go.view(end, ann).piles.single { it.id == at("a1").pile }.pieces)
    }

    @Test
    fun aDeadStoneIsThePointOfWhoeverSurroundsIt() {
        val wall = Array(9) { if (it == 4) ".O.XO...." else "...XO...." }
        val end = turn(*wall).counted()

        assertEquals(listOf("Black 9", "White 53½"), Go.view(end, ann).facts.map { "${it.label} ${it.value}" })

        val marked = Go.view(end.mark(ann, "b5"), ann)
        assertEquals(listOf("Black 36", "White 52½"), marked.facts.map { "${it.label} ${it.value}" })
        assertEquals(listOf(Orb(Dye.WHITE), Orb(Dye.BLACK, isMark = true)), marked.piles.single { it.id == at("b5").pile }.pieces)
    }

    @Test
    fun aSeatMayResignInItsTurnButNotOfferADraw() {
        val moves = Go.legalMoves(turn("X"), ann)

        assertTrue(EarlyEnd.RESIGNING.ask in moves && EarlyEnd.DRAW.ask !in moves)
        assertEquals(Outcome(listOf(setOf(bob), setOf(ann))), Go.outcome(turn("X").say(ann, EarlyEnd.RESIGNING.ask).say(ann, EarlyEnd.RESIGNING.yes)))
    }

    @Test
    fun eachSeatSeesTheBoardFromItsOwnSide() {
        fun cell(seat: Seat) = Go.view(turn("X"), seat).piles.single { it.id == at("a9").pile }.place as PilePlace.Cell

        assertEquals(0 to 0, cell(ann).run { column to row })
        assertEquals(8 to 8, cell(bob).run { column to row })
    }
}
