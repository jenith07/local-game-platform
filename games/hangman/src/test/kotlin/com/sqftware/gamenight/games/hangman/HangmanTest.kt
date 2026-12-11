package com.sqftware.gamenight.games.hangman

import com.sqftware.gamenight.table.Gallows
import com.sqftware.gamenight.table.GameContract
import com.sqftware.gamenight.table.Match
import com.sqftware.gamenight.table.Move
import com.sqftware.gamenight.table.Rules
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.Snapshot
import com.sqftware.gamenight.table.Written
import com.sqftware.gamenight.table.legalMoves
import com.sqftware.gamenight.table.play
import com.sqftware.gamenight.table.sensibleMove
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class HangmanTest : GameContract<HangmanState>(Hangman) {
    override fun choose(snapshot: Snapshot, random: Random): Move = checkNotNull(snapshot.sensibleMove(random))

    private val ann = Seat(0)
    private val bea = Seat(1)
    private val cat = Seat(2)

    private fun dealt(players: Int = 3, rules: Rules = Rules.DEFAULT) = Hangman.start(players, rules, seed = 0)

    private fun HangmanState.write(seat: Seat, text: (Move.Write) -> String) =
        Hangman.legalMoves(this, seat).filterIsInstance<Move.Write>().single().let { Hangman.play(this, seat, it.copy(text = text(it))) }

    private fun HangmanState.set(word: String) = write(setter) { word }

    private fun HangmanState.call(letters: String) = letters.fold(this) { state, letter -> Hangman.play(state, state.guesser!!, Hangman.call(letter)) }

    private fun HangmanState.guess(word: String) = Hangman.play(this, guesser!!, Hangman.solve).run { write(guesser!!) { write -> word.filterIndexed { index, _ -> write.blanks[index] == '_' } } }

    private val HangmanState.next get() = checkNotNull(Hangman.onward(this))

    private val HangmanState.sheet get() = Hangman.view(this, ann).piles.single().pieces
    private val HangmanState.strokes get() = (sheet.first() as Gallows).strokes
    private val HangmanState.lines get() = sheet.drop(1).map { it as Written }
    private val HangmanState.points get() = scores.mapKeys { it.key.single() }

    @Test
    fun aWordIsBlankUntilItsLettersAreCalled() {
        val set = dealt().set("ICE CREAM")
        assertEquals(listOf(Written("___ _____")), set.lines)

        val called = set.call("EX")
        assertEquals(listOf(Written("__E __E__"), Written("X", isCrossed = true)), called.lines)
    }

    @Test
    fun guessersTakeTurnsAndTheSetterNeverGuesses() {
        val set = dealt().set("BANANA")
        assertEquals(listOf(bea, cat, bea), listOf(set, set.call("A"), set.call("AZ")).map { it.guesser })
        assertEquals(emptyList<Move>(), Hangman.legalMoves(set, ann))
    }

    @Test
    fun whoeverIsAboutToGuessTheWordCanThinkAgain() {
        val solving = Hangman.play(dealt().set("BANANA"), bea, Hangman.solve)

        assertEquals(listOf(Hangman.thinkAgain, Hangman.guessWord("______")), Hangman.legalMoves(solving, bea))
        assertEquals(listOf("A"), Hangman.play(solving, bea, Hangman.thinkAgain).call("A").guesses)
    }

    @Test
    fun aLetterIsCalledOnce() {
        val called = dealt(players = 2).set("BANANA").call("AZ")

        assertFalse(Hangman.legalMoves(called, bea).any { it in listOf(Hangman.call('A'), Hangman.call('Z')) })
    }

    @Test
    fun aMissDrawsMoreOfTheManUntilHeHangsForAPointToTheSetter() {
        val set = dealt(players = 2).set("BANANA")
        assertEquals(4, set.strokes)

        val missed = set.call("QWXYZ")
        assertEquals(9, missed.strokes)

        val hanged = missed.call("V")
        assertEquals(10, hanged.strokes)
        assertEquals(mapOf(ann to 1, bea to 0), hanged.points)
        assertEquals(Written("BANANA"), hanged.lines.first())
    }

    @Test
    fun tenMissesDrawTheGallowsToo() {
        val set = dealt(players = 2, Rules.DEFAULT.with(Hangman.missesOption, 10)).set("BANANA")

        assertEquals(0, set.strokes)
        assertEquals(bea, set.call("CDEFGHIJK").guesser)
    }

    @Test
    fun whoeverCallsTheLastLetterScoresAndTheNextPlayerThinksUpAWord() {
        val got = dealt().set("AHA").call("AH")

        assertEquals(mapOf(ann to 0, bea to 0, cat to 1), got.points)
        assertEquals("by Ann, whose word everyone reads", listOf(Written("AHA")), got.lines)
        assertEquals(ann, got.setter)

        assertEquals(listOf(Hangman.setWord), Hangman.legalMoves(got.next, bea))
        assertEquals("on a fresh sheet", emptyList<Written>(), got.next.lines)
    }

    @Test
    fun theRestOfTheWordIsGuessedAndAWrongGuessIsAMiss() {
        val set = dealt().set("ICE CREAM").call("E")
        val wrong = set.guess("ICE CREEM").call("X")
        assertEquals(listOf("ICE CREEM", "X"), wrong.lines.filter { it.isCrossed }.map { it.text })
        assertEquals(6, wrong.strokes)
        assertEquals(cat, wrong.guesser)

        assertEquals(mapOf(ann to 0, bea to 0, cat to 1), wrong.guess("ICE CREAM").points)
    }

    @Test
    fun aWordThatIsNotInTheListCanBeMendedOrUsedAnyway() {
        val asked = dealt().set("RECIEVE")
        assertNull(asked.guesser)
        assertEquals(listOf(Hangman.useAnyway("RECIEVE")), Hangman.legalMoves(asked, ann))

        assertEquals("RECEIVE", asked.set("RECEIVE").word)
        assertEquals(listOf(Hangman.useAnyway("RECEEVE")), Hangman.legalMoves(asked.set("RECEEVE"), ann))
        assertEquals("RECIEVE", asked.set("RECIEVE").word)
        assertEquals("I ATE A PIE", dealt().set("I ATE A PIE").word)
    }

    @Test
    fun theGameEndsOnceEveryoneHasThoughtUpTheirWords() {
        val once = dealt(players = 2, Rules.DEFAULT.with(Hangman.wordsOption, 1)).set("AHA").guess("AHA")

        val hung = once.next.set("OX").guess("XO").call("QWYZV")
        assertEquals("for everyone to read it", Written("OX"), hung.lines.first())
        assertNull(Hangman.outcome(hung))
        assertEquals(listOf(setOf(bea), setOf(ann)), Hangman.outcome(hung.next)?.places)
    }

    @Test
    fun nobodyIsShownTheWordBeforeItIsGuessed() {
        val seats = listOf(ann, bea, cat)
        val asked = Match.start(Hangman, players = 3, Rules.DEFAULT, seed = 0).play(ann, Hangman.setWord.copy(text = "RECIEVE"), seen = 0)!!
        val set = asked.play(ann, Hangman.useAnyway("RECIEVE"), asked.version)!!

        assertEquals(listOf(ann), seats.filter { "RECIEVE" in "${asked.snapshot(it)}" })
        assertEquals(emptyList<Seat>(), seats.filter { "RECIEVE" in "${set.snapshot(it)}" })
        assertEquals("seen by guessers as it is thought up", asked.snapshot(bea).view, Match.start(Hangman, players = 3, Rules.DEFAULT, seed = 0).snapshot(bea).view)
    }
}
