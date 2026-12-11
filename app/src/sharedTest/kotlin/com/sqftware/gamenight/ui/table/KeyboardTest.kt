package com.sqftware.gamenight.ui.table

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sqftware.gamenight.makeByTouch
import com.sqftware.gamenight.show
import com.sqftware.gamenight.table.Gallows
import com.sqftware.gamenight.table.Move
import com.sqftware.gamenight.table.PieceKind
import com.sqftware.gamenight.table.PileId
import com.sqftware.gamenight.table.PileLayout
import com.sqftware.gamenight.table.PileView
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.TableView
import com.sqftware.gamenight.table.Written
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Letters called and words typed on the table's own keys, beside a sheet of paper. */
@RunWith(AndroidJUnit4::class)
class KeyboardTest {
    @get:Rule
    val compose = createComposeRule()

    private val ann = Seat(0)
    private val paper = PileView(PileId("paper"), "Paper", PileLayout.ROW, listOf(Gallows(6), Written("B_N_N_"), Written("E", isCrossed = true)), kind = PieceKind.PAPER)
    private val guess = Move.Write("Guess it", least = 3, most = 3, blanks = "B_N_N_")
    private val think = Move.Write("Use this word", least = 2, most = 24, spaced = true)
    private val played = mutableListOf<Move>()
    private var moves by mutableStateOf(emptyList<Move>())

    private fun show(vararg offered: Move) {
        moves = offered.toList()
        compose.show {
            GameTable(TableUi(TableView(listOf(paper), hasKeyboard = true), listOf(SeatUi(ann, "Ann", toAct = moves.isNotEmpty(), here = true), SeatUi(Seat(1), "Bea", toAct = false, here = false)), mapOf(ann to moves)), onMove = { _, move -> played += move })
        }
    }

    private fun key(key: Char) = compose.onNodeWithTag(keyTag(key))

    @Test
    fun aLetterIsCalledByItsKeyAndOneThatCannotBeHasADeadKey() {
        show(*"BANX".map { Move.Say("$it") }.toTypedArray())

        key('E').assertIsNotEnabled()
        key('X').performClick()
        assertEquals(listOf<Move>(Move.Say("X")), played)
    }

    @Test
    fun blanksAreFilledInAndOnlyAllOfThemCanBeSent() {
        show(guess)

        key('A').performClick()
        compose.onNodeWithTag(TYPED_TAG).assertTextEquals("BAN_N_")
        compose.onNodeWithText("Guess it").assertIsNotEnabled()

        compose.makeByTouch(guess.copy(text = "AAA"))
        assertEquals(listOf<Move>(guess.copy(text = "AAA")), played)
    }

    @Test
    fun aPhraseIsTypedWithSpacesAndLettersTakenBackAndIsGoneOnceSent() {
        show(think)

        "ICY".forEach { key(it).performClick() }
        compose.onNodeWithTag(keyTag('\b')).performClick()
        "E CREAM".forEach { key(it).performClick() }
        compose.onNodeWithTag(TYPED_TAG).assertTextEquals("ICE CREAM_")

        compose.onNodeWithText("Use this word").performClick()
        assertEquals(listOf<Move>(think.copy(text = "ICE CREAM")), played)
        compose.onNodeWithTag(TYPED_TAG).assertTextEquals("_")
    }

    @Test
    fun theKeysAreThereWhileOthersPlay() {
        show()

        key('A').assertIsNotEnabled()
    }
}
