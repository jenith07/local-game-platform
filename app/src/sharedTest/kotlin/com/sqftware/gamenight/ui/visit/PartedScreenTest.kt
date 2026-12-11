package com.sqftware.gamenight.ui.visit

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sqftware.gamenight.back
import com.sqftware.gamenight.platform.OpenTable
import com.sqftware.gamenight.platform.Parting
import com.sqftware.gamenight.platform.Sign
import com.sqftware.gamenight.show
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PartedScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var rejoined = 0
    private var left = 0

    private val anns = OpenTable("a", Sign("Ann", "War"))
    private val typed = OpenTable("10.0.2.2", sign = null)
    private var parted by mutableStateOf(anns to Parting.ENDED)

    private fun show(why: Parting) {
        parted = anns to why
        compose.show { PartedScreen(parted.first, parted.second, onRejoin = { rejoined++ }, onLeave = { left++ }) }
    }

    @Test
    fun eachWayOfPartingIsSaidOfATableByItsHostsNameOrByWhereItIs() {
        show(Parting.FULL)

        val said = listOf(
            (anns to Parting.FULL) to listOf("Ann's table is full."),
            (anns to Parting.UNDER_WAY) to listOf("A game is under way at Ann's table.", "You can join once Ann is back in the lobby."),
            (anns to Parting.OTHER_VERSION) to listOf("This phone and Ann's have different versions of Game Night.", "Update Game Night on both phones."),
            (anns to Parting.ENDED) to listOf("Ann closed the table."),
            (anns to Parting.UNREACHABLE) to listOf("Could not reach Ann's table."),
            (anns to Parting.LOST) to listOf("Lost the connection to Ann's table."),
            (anns.copy(far = true) to Parting.OLD_INVITE) to listOf("This invite is an old one.", "It was to a table that has closed. Ask Ann for a new invite."),
            // A name starts a sentence as its player wrote it
            (OpenTable("a", Sign("ann", "War")) to Parting.ENDED) to listOf("ann closed the table."),
            (typed to Parting.FULL) to listOf("The table at 10.0.2.2 is full."),
            (typed to Parting.UNDER_WAY) to listOf("A game is under way at the table at 10.0.2.2.", "You can join once the host is back in the lobby."),
            (typed to Parting.OTHER_VERSION) to listOf("This phone and the host's have different versions of Game Night."),
            (typed to Parting.ENDED) to listOf("The host closed the table."),
            (typed to Parting.UNREACHABLE) to listOf("Could not reach the table at 10.0.2.2.", "Check that this phone is on the same Wi-Fi as the host's, or on its hotspot."),
            (typed to Parting.LOST) to listOf(
                "Lost the connection to the table at 10.0.2.2.",
                "Check that this phone is still on the same Wi-Fi as the host's, or on its hotspot, then rejoin.",
            ),
            (anns.copy(far = true) to Parting.LOST) to listOf("Check that both this phone and Ann's are online, then rejoin."),
        )
        for ((now, lines) in said) {
            parted = now
            lines.forEach { compose.onNodeWithText(it).assertExists() }
        }
    }

    @Test
    fun aTableNeverSatAtOffersNoWayBackIn() {
        show(Parting.UNREACHABLE)

        compose.onNodeWithText("Rejoin").assertDoesNotExist()
        compose.onNodeWithText("OK").performClick()

        assertEquals(1, left)
    }

    @Test
    fun aSeatWhoseLineDroppedCanBeRejoinedOrLeft() {
        show(Parting.LOST)

        compose.onNodeWithText("Rejoin").performClick()
        assertEquals(1, rejoined)

        compose.onNodeWithText("Leave").performClick()
        assertEquals(1, left)
    }

    @Test
    fun joiningSaysWhichTableByItsHostOrByWhereItIs() {
        var table by mutableStateOf(anns)
        compose.show { JoiningScreen(table, onLeave = {}) }

        compose.onNodeWithText("Joining Ann's table…").assertExists()

        table = typed
        compose.onNodeWithText("Joining the table at 10.0.2.2…").assertExists()
    }

    @Test
    fun backLeaves() {
        show(Parting.ENDED)

        compose.back()

        assertEquals(1, left)
    }
}
