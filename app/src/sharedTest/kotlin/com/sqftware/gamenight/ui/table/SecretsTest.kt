package com.sqftware.gamenight.ui.table

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sqftware.gamenight.makeByTouch
import com.sqftware.gamenight.settle
import com.sqftware.gamenight.show
import com.sqftware.gamenight.shows
import com.sqftware.gamenight.table.Deck
import com.sqftware.gamenight.table.Move
import com.sqftware.gamenight.table.Notice
import com.sqftware.gamenight.table.PiecePlace
import com.sqftware.gamenight.table.PileId
import com.sqftware.gamenight.table.PileLayout
import com.sqftware.gamenight.table.PileView
import com.sqftware.gamenight.table.Print
import com.sqftware.gamenight.table.PrintedCard
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.TableView
import com.sqftware.gamenight.table.named
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A game whose seats keep secrets from whoever might look over their shoulder, and speak of each other. */
@RunWith(AndroidJUnit4::class)
class SecretsTest {
    @get:Rule
    val compose = createComposeRule()

    private val ann = Seat(0)
    private val bea = Seat(1)
    private val middle = PileId("middle")
    private val hand = PileId("hand", ann)
    private val lose = Move.Play(hand, listOf(1), middle, word = "Lose")

    private val view = TableView(
        listOf(
            PileView(middle, "Middle", PileLayout.ROW, emptyList()),
            PileView(hand, "", PileLayout.SPREAD, listOf(null, null), secret = listOf(PrintedCard(Print.DUKE), PrintedCard(Print.CONTESSA))),
            PileView(PileId("hand", bea), "", PileLayout.SPREAD, listOf(null, null)),
        ),
        Notice("steals from ${bea.named}", ann),
        deck = Deck.COURT,
    )

    private fun show(vararg moves: Move): WrittenLink {
        val link = WrittenLink(ann, view, moves.toList())
        compose.show { TableScreen(listOf(Player(ann, "Ann"), Player(bea, "Bea")), listOf(link), Role.Guest("Bea", onLeave = {})) }
        compose.settle()

        return link
    }

    private val isSeen get() = compose.onAllNodes(hasContentDescription("Duke"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun secretsAreSeenAndPlayedOnlyInAPeekWhichEndsWithTheMove() {
        val link = show(lose, Move.Say("Pass"))
        assertFalse(isSeen)
        assertTrue(compose.shows("Pass"))
        assertFalse(compose.shows(hasTestTag(buttonTag(lose))))

        compose.onNode(hasContentDescription("Show hand")).performClick()
        compose.waitForIdle()
        assertTrue(isSeen)

        compose.makeByTouch(lose)
        compose.waitForIdle()
        assertEquals(listOf<Move>(lose), link.played)
        assertFalse(isSeen)
    }

    @Test
    fun aTapOnSecretsOnlyPeeksAtThem() {
        val link = show(lose)

        compose.onNodeWithTag(pileTag(hand)).performClick()
        compose.waitForIdle()
        assertTrue(isSeen)
        assertEquals(emptyList<Move>(), link.played)
        assertFalse(compose.shows(hasTestTag(buttonTag(lose))))
    }

    @Test
    fun aSeatThatCanOnlyPlaySecretsIsToldToPeek() {
        show(lose)
        assertTrue(compose.shows("Tap or hold to look"))
    }

    @Test
    fun aSeatIsPointedAtByItsNameOrItsPiles() {
        val point = Move.Point(bea)
        val link = show(point)

        assertTrue(compose.shows("Tap a player"))
        compose.onNodeWithTag(seatTag(bea)).performClick()
        compose.settle()
        compose.onNodeWithTag(pileTag(PileId("hand", bea))).performClick()
        assertEquals(listOf<Move>(point, point), link.played)
    }

    @Test
    fun aSeatPointsAtItselfByItsNameAndNotByItsSecrets() {
        val point = Move.Point(ann)
        val link = show(point)

        repeat(2) {
            compose.onNodeWithTag(pileTag(hand)).performClick()
            compose.settle()
            assertTrue(isSeen)
        }
        assertEquals(emptyList<Move>(), link.played)

        compose.onNode(hasText("Ann") and hasClickAction()).performClick()
        assertEquals(listOf<Move>(point), link.played)
    }

    @Test
    fun whatIsPlayedFromSecretsIsNotSeenOnItsWay() {
        assertNull(view.peeked.inSight(PiecePlace(hand, 1)))
        assertEquals(PrintedCard(Print.CONTESSA), view.peeked[PiecePlace(hand, 1)])
    }

    @Test
    fun aSeatSpokenOfGoesByItsName() {
        show()
        assertTrue(compose.shows("Ann steals from Bea"))
    }
}
