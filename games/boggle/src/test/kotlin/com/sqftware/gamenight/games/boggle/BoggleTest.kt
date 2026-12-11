package com.sqftware.gamenight.games.boggle

import com.sqftware.gamenight.table.Fact
import com.sqftware.gamenight.table.GameContract
import com.sqftware.gamenight.table.LetterDie
import com.sqftware.gamenight.table.Match
import com.sqftware.gamenight.table.Move
import com.sqftware.gamenight.table.Rules
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.Snapshot
import com.sqftware.gamenight.table.Written
import com.sqftware.gamenight.table.legalMoves
import com.sqftware.gamenight.table.letterDice
import com.sqftware.gamenight.table.nextRound
import com.sqftware.gamenight.table.play
import com.sqftware.gamenight.table.sensibleMove
import kotlin.random.Random
import kotlin.time.Duration.Companion.minutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoggleTest : GameContract<BoggleState>(Boggle) {
    private val ann = Seat(0)
    private val bea = Seat(1)

    override val seeds = 1L..2L

    override fun choose(snapshot: Snapshot, random: Random): Move = checkNotNull(snapshot.sensibleMove(random))

    /** With Ann to have shaken, and the lid off. */
    private fun shaken(letters: String = "STAR EINE QTSG XZVU", rules: Rules = Rules.DEFAULT) = Boggle.start(2, rules, seed = 0).copy(shakes = 1, isShaken = true, tray = letterDice(letters))

    private fun BoggleState.write(seat: Seat, vararg words: String) = words.fold(this) { state, word -> Boggle.play(state, seat, Boggle.write.copy(text = word)) }

    private fun BoggleState.say(seat: Seat, move: Move) = Boggle.play(this, seat, move)

    private fun BoggleState.timeUp() = Boggle.timeUp(this)

    private fun BoggleState.paper(seat: Seat) = Boggle.view(this, seat).piles.single { it.id == Boggle.paper }.pieces

    private val BoggleState.points get() = scores.mapKeys { it.key.single() }

    @Test
    fun theLettersAreSeenOnceTheTrayHasBeenShakenAndItsLidIsOff() {
        val dealt = Boggle.start(2, Rules.DEFAULT, seed = 0)
        assertEquals(listOf(listOf(Boggle.shake), emptyList()), listOf(ann, bea).map { Boggle.legalMoves(dealt, it) })

        val shaken = dealt.say(ann, Boggle.shake).say(ann, Boggle.shake)
        assertTrue(Boggle.view(shaken, ann).piles.first().pieces.all { it == null })
        assertNull(Boggle.timer(shaken))

        val lifted = shaken.say(ann, Boggle.lift)
        assertEquals(16, Boggle.view(lifted, bea).piles.first().pieces.filterIsInstance<LetterDie>().size)
        assertEquals(3.minutes, Boggle.timer(lifted))
    }

    @Test
    fun wordsAreWrittenFasterThanTheirPlayerSeesThemOnTheList() {
        val lifted = Match.start(Boggle, players = 2, Rules.DEFAULT, seed = 0).play(ann, Boggle.shake, seen = 0)?.play(ann, Boggle.lift, seen = 1)
        val written = lifted?.play(ann, Boggle.write.copy(text = "STAR"), seen = 2)?.play(ann, Boggle.write.copy(text = "TIN"), seen = 2)

        assertEquals(listOf("STAR", "TIN"), written?.state?.found?.get(ann))
    }

    @Test
    fun eachSeatSeesItsOwnListAloneAndAWordIsOnItOnce() {
        val written = shaken().write(ann, "STAR", "TIN", "STAR").write(bea, "TAR")

        assertEquals(listOf(Written("STAR"), Written("TIN")), written.paper(ann))
        assertEquals(listOf(Written("TAR")), written.paper(bea))
    }

    @Test
    fun everyListIsReadOutInTurnOnceTimeIsUp() {
        val read = shaken().write(ann, "STAR", "TIN").write(bea, "TAR", "STAR").timeUp()

        for (seat in listOf(ann, bea)) {
            assertEquals(listOf(Written("TAR"), Written("STAR", isCrossed = true)), read.paper(seat))
        }
        assertEquals(listOf(emptyList(), listOf(Boggle.nextList)), listOf(ann, bea).map { Boggle.legalMoves(read, it) })
        assertEquals(mapOf(ann to 0, bea to 1), read.points)

        val next = read.say(bea, Boggle.nextList)
        assertEquals(listOf(Written("STAR", isCrossed = true), Written("TIN")), next.paper(bea))
        assertEquals(mapOf(ann to 1, bea to 1), next.points)
        assertEquals(listOf(nextRound), Boggle.legalMoves(next, ann))
    }

    @Test
    fun whatIsNoWordOrNotInTheTrayIsCrossedOff() {
        // There is but the one A
        val read = shaken().write(ann, "TIN", "STA", "RAT", "ATLAS").timeUp()

        assertEquals(listOf(false, true, false, true), read.paper(ann).map { (it as Written).isCrossed })
        assertEquals(Fact("Not a word:", "STA, ATLAS"), Boggle.view(read, bea).facts.first())
        assertEquals(2, read.points[ann])
    }

    @Test
    fun longerWordsScoreMore() {
        for ((word, points) in mapOf("RAN" to 1, "STAR" to 0, "RANG" to 1, "RANGE" to 2, "RANGER" to 3, "STRANGE" to 5, "STRANGER" to 11, "STRANGERS" to 11)) {
            assertEquals(word, points, shaken("STRA REGN SXXX XXXX").write(ann, word).timeUp().points[ann])
        }
    }

    @Test
    fun aQIsAQu() = assertEquals(2, shaken("QIXX XETX XXXX XXXX").write(ann, "QUIET").timeUp().points[ann])

    @Test
    fun whoeverIsDoneMayStillFindAWordAndOnceAllAreDoneTimeIsUp() {
        val done = shaken().say(ann, Boggle.stop).write(ann, "TIN")
        assertEquals(listOf(Boggle.write), Boggle.legalMoves(done, ann))
        assertEquals(setOf(bea), Boggle.waitingOn(done, setOf(ann, bea)))
        assertEquals(1, done.say(bea, Boggle.stop).points[ann])
    }

    @Test
    fun aRoundWithNoWordsIsFollowedByAnother() {
        val next = shaken().timeUp()

        assertEquals(listOf(Boggle.shake), Boggle.legalMoves(next, bea))
        assertNull(Boggle.timer(next))
    }

    @Test
    fun theFirstToEnoughPointsWinsOnceEveryListIsRead() {
        val near = shaken().copy(scores = mapOf(setOf(ann) to 49, setOf(bea) to 50)).write(ann, "STAR", "TIN").write(bea, "RAT").timeUp()
        val over = near.say(bea, Boggle.nextList).say(ann, Boggle.finish)

        assertEquals(listOf(setOf(ann, bea)), Boggle.outcome(over)?.places)
    }

    @Test
    fun oneRoundMayBeAll() {
        val over = shaken(rules = Rules.DEFAULT.with(Boggle.pointsOption, 0)).write(ann, "TIN").timeUp().say(ann, Boggle.finish)

        assertEquals(listOf(setOf(ann), setOf(bea)), Boggle.outcome(over)?.places)
    }

    @Test
    fun aWordWrittenAsTimeRunsOutIsTooLate() {
        val match = generateSequence(Match.start(Boggle, 2, Rules.DEFAULT, seed = 0)) { it.play(ann, if (it.version == 0) Boggle.shake else Boggle.lift, it.version) }.elementAt(2)
        val found = checkNotNull(match.play(ann, Boggle.write.copy(text = "TIN"), match.version))

        assertFalse(found.timeUp().accepts(bea, Boggle.write.copy(text = "TIN"), found.version))
    }
}
