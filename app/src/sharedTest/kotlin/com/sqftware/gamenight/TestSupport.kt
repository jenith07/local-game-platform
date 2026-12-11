package com.sqftware.gamenight

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.graphics.Bitmap
import android.os.Build
import android.view.accessibility.AccessibilityWindowInfo
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import com.sqftware.gamenight.device.Access
import com.sqftware.gamenight.device.Preferences
import com.sqftware.gamenight.games.war.War
import com.sqftware.gamenight.platform.Guide
import com.sqftware.gamenight.platform.Place
import com.sqftware.gamenight.platform.SavedPlayerName
import com.sqftware.gamenight.platform.SeatLink
import com.sqftware.gamenight.platform.Standing
import com.sqftware.gamenight.platform.TestStore
import com.sqftware.gamenight.table.Move
import com.sqftware.gamenight.table.Offer
import com.sqftware.gamenight.table.Notice
import com.sqftware.gamenight.table.Outcome
import com.sqftware.gamenight.table.PileId
import com.sqftware.gamenight.table.PileLayout
import com.sqftware.gamenight.table.PileView
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.Snapshot
import com.sqftware.gamenight.table.TableView
import com.sqftware.gamenight.ui.table.bidTag
import com.sqftware.gamenight.ui.table.buttonTag
import com.sqftware.gamenight.ui.table.keyTag
import com.sqftware.gamenight.ui.table.lineTag
import com.sqftware.gamenight.ui.table.pieceTag
import com.sqftware.gamenight.ui.table.seatTag
import com.sqftware.gamenight.ui.table.pileTag
import com.sqftware.gamenight.ui.theme.GameNightTheme
import java.io.File
import kotlin.math.abs
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertTrue
import org.junit.rules.ExternalResource

/** A deal of two-player War that goes to war and still ends in 68 cards. */
const val SHORT_GAME = 700L

/** A player called [name]: one they chose, unless they are still to choose and go by the phone's. */
fun playerName(name: String, isChosen: Boolean = true) = SavedPlayerName(if (isChosen) TestStore("name" to name) else TestStore(), device = name)

/** The real app's player has chosen the name [name]. */
class Named(private val name: String) : ExternalResource() {
    private val saved = Preferences(ApplicationProvider.getApplicationContext(), "player")

    override fun before() {
        saved["name"] = name
    }

    override fun after() {
        saved["name"] = null
    }
}

/** Has nothing to ask the player, until a test has it ask for something. */
class TestAccess(var allowed: Boolean = true) : Access {
    var asked = 0
        private set

    override fun missing(): String? {
        asked++

        return "undeclared".takeUnless { allowed }
    }
}

/** Refuses everything the app asks its player for, as the device does what an app never declared. */
object Refusals : ActivityResultRegistryOwner {
    override val activityResultRegistry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
            dispatchResult(requestCode, false)
        }
    }
}

/** Gives the app what a player is asked for from Android 17, which is the first to know of it. */
fun allowTheLocalNetwork() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
        allow(Manifest.permission.ACCESS_LOCAL_NETWORK)
    }
}

fun allowNotifications() = allow(Manifest.permission.POST_NOTIFICATIONS)

private fun allow(permission: String) {
    val instrumentation = InstrumentationRegistry.getInstrumentation()

    instrumentation.uiAutomation.grantRuntimePermission(instrumentation.targetContext.packageName, permission)
}

/**
 * [seat]'s link to a table where each of [seats] has a deck and nobody is offered a move: one that is over if it is
 * given an [outcome]. For a screen that needs a table to show and nothing to happen at it.
 */
fun stillTable(seat: Seat, seats: List<Seat>, outcome: Outcome? = null, notice: Notice? = null): SeatLink {
    val view = TableView(seats.map { PileView(PileId("deck", it), "Deck", PileLayout.STACK, listOf(null)) }, notice)

    return object : SeatLink {
        override val seat = seat
        override val snapshots = MutableStateFlow(Snapshot(version = 0, view, moves = emptyList<Move>(), offeredSince = 0, toAct = emptySet(), outcome))

        override fun play(move: Move, seen: Int) = Unit
    }
}

/** A seat in the lobby of a table of War. */
fun lobby(vararg players: String, seat: Int = 0, guide: Guide = Guide(), standings: List<Standing> = emptyList()) =
    Place("War", players.toList(), Seat(seat), link = null, away = emptySet(), guide, standings)

/** Shows [screen] as the app does. */
fun ComposeContentTestRule.show(screen: @Composable () -> Unit) = setContent { GameNightTheme(content = screen) }

fun ComposeTestRule.shows(what: SemanticsMatcher) = onAllNodes(what).fetchSemanticsNodes().isNotEmpty()

fun ComposeTestRule.shows(text: String) = shows(hasText(text))

private val isOpenTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and isSelected()

/** Touches what reads [text], scrolled to first where it is on a page that scrolls. A tab already open is passed over, since a game may be named as its tab is. */
fun ComposeTestRule.tap(text: String) = onNode(hasText(text) and !isOpenTab).run {
    if (shows(hasText(text) and hasAnyAncestor(hasScrollAction()))) {
        performScrollTo()
    }
    performClick()
}

/** Deals the game being set up to players sharing this phone. */
fun ComposeTestRule.dealHere() {
    tap("Share this phone")
    tap("Deal")
}

/** A button of a dialog, told apart from one with the same words on the screen under it. */
fun ComposeTestRule.inDialog(text: String) = onNode(hasText(text) and hasAnyAncestor(isDialog()))

/** The field a name is typed in, once it has the focus, which it is given only when the device has brought its dialog to the front. */
fun ComposeTestRule.nameField(): SemanticsNodeInteraction {
    val field = hasTestTag("name") and isFocused()

    waitUntil("the name to have the focus", 5_000) { shows(field) }

    return onNode(field)
}

/** Presses back on a screen that has settled, which Espresso waits for by itself only on a device. */
fun ComposeTestRule.back() {
    waitForIdle()
    Espresso.pressBack()
}

/** Lets the moment pass in which what is newly on screen cannot be touched. */
fun ComposeTestRule.settle() {
    waitForIdle()
    mainClock.advanceTimeBy(1_000)
}

/** Touches [seat]'s deck of War, or the button that collects what a seat here has won, once it may be touched, and says whether either was offered. */
fun ComposeTestRule.turnACard(seat: Seat): Boolean {
    val deck = hasTestTag(pileTag(War.deck(seat))) and hasClickAction()

    settle()
    val offered = listOf(deck, hasText("Collect")).firstOrNull { shows(it) }
    if (offered != null) {
        onNode(offered).performClick()
    }

    return offered != null
}

/**
 * Makes [move] at the table on screen as its player would: by touching each card it plays, or the pile it lifts, and then
 * the button that makes it, or where there is none the pile it goes to. [picked] is called once its cards are picked and
 * nothing is yet played.
 */
fun ComposeTestRule.makeByTouch(move: Move, picked: () -> Unit = {}) {
    val button = hasTestTag(buttonTag(move))

    fun press(otherwise: () -> Unit) {
        picked()
        if (shows(button)) onNode(button).performClick() else otherwise()
    }

    settle()

    when (move) {
        is Move.Flip -> touchPile(move.from)

        is Move.Take -> press {
            touchPile(move.from)
            // One that was not lifted has gone already, and a second touch would be a second move
            if (shows(hasTestTag(pileTag(move.from)) and hasStateDescription("Picked"))) touchPile(move.to)
        }

        is Move.Play -> {
            move.positions.forEach { touchPiece(move.from, it) }
            press { touchPile(move.to) }
        }

        is Move.Swap -> {
            touchPiece(move.from, move.position)
            picked()
            touchPiece(move.with, move.other)
        }

        is Move.Roll -> {
            fun die(position: Int) = hasTestTag(pieceTag(move.pile, position))

            // Those kept from the last roll are picked already
            generateSequence(0) { it + 1 }.takeWhile { shows(die(it)) }
                .filter { shows(die(it) and hasStateDescription("Picked")) != it in move.kept }
                .forEach { touchPiece(move.pile, it) }
            press {}
        }

        is Move.Score -> {
            onNodeWithTag(lineTag(move.line)).performClick()
            press {}
        }

        is Move.Point -> onNodeWithTag(seatTag(move.seat)).performClick()

        is Move.Say -> {
            // A bid is chosen first: by what it is of, which starts a turn at the fewest that can be bid of it, and then by more
            move.bid?.let { bid ->
                onNodeWithTag(bidTag(bid)).performClick()
                while (!shows(button)) onNodeWithContentDescription("More").assertIsEnabled().performClick()
            }
            move.word.singleOrNull()?.let { onNodeWithTag(keyTag(it)).performClick() } ?: onNode(button).performClick()
        }

        is Move.Write -> {
            // Over whatever there is to start from
            repeat(move.most) { onNodeWithTag(keyTag(Offer.BACK)).performClick() }
            move.text.forEach { onNodeWithTag(keyTag(it)).performClick() }
            onNodeWithTag(buttonTag(move.copy(text = ""))).performClick()
        }
    }
}

/** Touches [pile] near its top, which no pile lying over it hides, or where it is only touched by its pieces, the first of those. */
fun ComposeTestRule.touchPile(pile: PileId) {
    val first = hasTestTag(pieceTag(pile, 0)) and hasClickAction()

    if (!shows(hasTestTag(pileTag(pile)) and hasClickAction()) && shows(first)) {
        onNode(first).performClick()
    } else {
        onNodeWithTag(pileTag(pile)).performTouchInput { click(Offset(centerX, height * 0.1f)) }
    }
}

/** Touches the card at [position] in [pile] as a player would, scrolling it out of where a long hand packs its cards first. */
fun ComposeTestRule.touchPiece(pile: PileId, position: Int) {
    val card = hasTestTag(pieceTag(pile, position))
    val hand = hasScrollAction() and hasAnyDescendant(card)

    if (shows(hand)) {
        fun scrolled() = onNode(hand).fetchSemanticsNode().config[SemanticsProperties.HorizontalScrollAxisRange].value()

        // A packed card is drawn nearer than it lies, so it takes several scrolls to reach. One at an end never gets to the middle
        do {
            val before = scrolled()
            val off = onNode(card).fetchSemanticsNode().run { positionInRoot.x + size.width / 2 } - onNode(hand).fetchSemanticsNode().boundsInRoot.center.x

            onNode(hand).performSemanticsAction(SemanticsActions.ScrollBy) { it(off, 0f) }
            waitForIdle()
        } while (abs(scrolled() - before) > 1)
    }
    // Near its left edge, which no card lying over it hides
    onNode(card).performTouchInput { click(Offset(width * 0.2f, height * 0.5f)) }
}

/**
 * Makes one [move] after another until [over]. It fails once nothing has moved for [stall], and at a game that
 * goes on and on.
 */
fun ComposeTestRule.playUntil(over: () -> Boolean = { shows("Game over") }, stall: Duration = 10.seconds, move: () -> Boolean) {
    val started = TimeSource.Monotonic.markNow()
    var moved = started

    while (!over()) {
        if (move()) {
            moved = TimeSource.Monotonic.markNow()
        } else {
            Thread.sleep(20)
            // The result shows only once the last play has been on screen a moment
            mainClock.advanceTimeBy(20)
        }

        assertTrue("nothing has moved for $stall, yet the game goes on", moved.elapsedNow() < stall)
        assertTrue("still playing after $LONGEST_GAME", started.elapsedNow() < LONGEST_GAME)
    }
}

private val LONGEST_GAME = 4.minutes

/** What is [drawn], which is the whole screen unless told otherwise. */
fun ComposeTestRule.pixels(drawn: SemanticsNodeInteraction = onRoot()): PixelMap {
    val window = drawn.fetchSemanticsNode().root as ViewRootForTest

    // Drawn afresh, since Robolectric can leave a window that has just opened blank until something in it changes
    runOnUiThread { window.view.invalidate() }

    return drawn.captureToImage().toPixelMap()
}

/** Whether this run was asked for pictures. */
val shotsAskedFor get() = InstrumentationRegistry.getArguments().getString("shots") == "true"

/** How long the keyboard takes to slide up. */
const val KEYBOARD = 2_000L

/** Waits for the keyboard to have slid away: a page moves as it does, out from under a tap. */
fun ComposeTestRule.awaitNoKeyboard() {
    val device = InstrumentationRegistry.getInstrumentation().uiAutomation

    // Android lists its windows only to those who ask for this
    device.serviceInfo?.let { device.serviceInfo = it.apply { flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS } }
    waitUntil("the keyboard to be gone", 5_000) { device.windows.none { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD } }
}

/**
 * Saves a picture of the screen as it is, called [name], with the build's other test output, if pictures were asked for.
 * What was just drawn takes a [moment] to reach the display, which is what is pictured unless the picture is to be [taken] otherwise.
 */
fun ComposeTestRule.shoot(name: String, moment: Long = 500, taken: () -> Bitmap = { InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() }) {
    if (!shotsAskedFor) return

    val folder = File(checkNotNull(InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")) { "nowhere to save pictures" })

    waitForIdle()
    Thread.sleep(moment)
    val shot = taken()

    folder.mkdirs()
    File(folder, "$name.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
}

val SemanticsNode.layout: TextLayoutResult get() = mutableListOf<TextLayoutResult>().also { config[SemanticsActions.GetTextLayoutResult].action?.invoke(it) }.single()
