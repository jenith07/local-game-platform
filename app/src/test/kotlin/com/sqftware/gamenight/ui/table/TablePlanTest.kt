package com.sqftware.gamenight.ui.table

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.sqftware.gamenight.cards.twoJokers
import com.sqftware.gamenight.platform.TestStore
import com.sqftware.gamenight.table.Card
import com.sqftware.gamenight.table.Deck
import com.sqftware.gamenight.table.Direction
import com.sqftware.gamenight.table.Fact
import com.sqftware.gamenight.table.Notice
import com.sqftware.gamenight.table.Peg
import com.sqftware.gamenight.table.PieceKind
import com.sqftware.gamenight.table.PileId
import com.sqftware.gamenight.table.PileLayout
import com.sqftware.gamenight.table.PilePlace
import com.sqftware.gamenight.table.PileView
import com.sqftware.gamenight.table.Rank
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.Suit
import com.sqftware.gamenight.table.TableView
import com.sqftware.gamenight.table.seats
import com.sqftware.gamenight.ui.Wording
import com.sqftware.gamenight.ui.pieces.CARD_ASPECT
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TablePlanTest {
    private val seven = Card(Rank.SEVEN, Suit.HEARTS)

    private fun hand(seat: Seat, vararg cards: Card?) = PileView(PileId("hand", seat), "Hand", PileLayout.SPREAD, cards.toList())

    private fun down(seat: Seat, count: Int = 3) = PileView(PileId("down", seat), "Down", PileLayout.ROW, List(count) { null })

    private fun up(seat: Seat, count: Int = 3) = PileView(PileId("up", seat), "Up", PileLayout.ROW, List(count) { seven }, PilePlace.Over(PileId("down", seat)))

    private fun played(seat: Seat, count: Int = 1) = PileView(PileId("played", seat), "Played", PileLayout.ROW, List(count) { seven }, PilePlace.InMiddle)

    private fun stack(name: String, seat: Seat? = null) = PileView(PileId(name, seat), name, PileLayout.STACK, List(9) { null })

    private fun plan(vararg piles: PileView, here: Set<Int> = setOf(0), players: Int = 2, order: HandOrder = HandOrder.RANK, deck: Deck = Deck.PLAYING) =
        TablePlan(TableView(piles.toList(), deck = deck), seats(players).map { SeatUi(it, "P${it.index}", toAct = false, here = it.index in here) }, order)

    private val Group.names get() = spots.map { it.pile.id.name }

    private val ann = Seat(0)
    private val bea = Seat(1)

    @Test
    fun theSeatPlayedHereIsNearAndTheOthersFollowItInTurnAcrossTheTable() {
        val plan = plan(here = setOf(2), players = 4)

        assertEquals(Seat(2), plan.near.seat)
        assertEquals(listOf(3, 0, 1), plan.farTable.groups.map { it.seat?.seat?.index })
    }

    @Test
    fun manySeatsAcrossTheTableTakeTwoRowsInTurn() {
        fun rows(players: Int) = plan(players = players).run { listOfNotNull(farTable, farSecond) }.map { row -> row.groups.map { it.seat?.seat?.index } }

        assertEquals(listOf(listOf(1, 2, 3, 4)), rows(5))
        assertEquals(listOf(listOf(1, 2, 3, 4), listOf(5, 6, 7)), rows(8))
    }

    @Test
    fun onlyFarSeatsPlayedHereAreReadFromAcrossTheTable() {
        assertEquals(listOf(true), plan(here = setOf(0, 1)).farTable.groups.map { it.turned })
        assertEquals(listOf(false), plan(here = setOf(0)).farTable.groups.map { it.turned })
    }

    @Test
    fun eachPileLiesWhereItsGameSaysAndOnePileOverAnother() {
        val plan = plan(hand(ann, seven), up(ann), down(ann), played(ann), stack("deck", bea), played(bea), stack("pile"), stack("burned").copy(layout = PileLayout.ASIDE))

        assertEquals("hand", plan.hand?.pile?.id?.name)
        assertEquals(listOf(Spot(down(ann), over = up(ann))), plan.nearTable.groups.single().spots)
        assertEquals(listOf("played"), plan.nearMiddle.groups.single().names)
        assertEquals(listOf(listOf("deck")), plan.farTable.groups.map { it.names })
        assertEquals(listOf(listOf("played")), plan.farMiddle.groups.map { it.names })
        assertEquals(listOf("pile"), plan.shared.groups.single().names)
        assertEquals(listOf("burned"), plan.aside.map { it.id.name })
    }

    @Test
    fun aHandIsFannedOnlyWhereItsCardsAreNotSeen() {
        val plan = plan(hand(ann, seven), hand(bea, *arrayOfNulls(12)))

        val fan = plan.farTable.groups.single().spots.single()
        assertTrue(fan.fanned)
        assertEquals((0..9).toList(), fan.shown)

        assertFalse(plan(hand(bea, seven)).farTable.groups.single().spots.single().fanned)
        assertNull(plan(stack("deck", ann)).hand)
    }

    @Test
    fun aHandIsInRankOrderWhileItsCardsKeepThePositionsMovesName() {
        val nine = seven.copy(rank = Rank.NINE)

        assertEquals(listOf(1, 3, 2, 0), plan(hand(ann, nine, seven.copy(suit = Suit.CLUBS), seven.copy(suit = Suit.SPADES), seven)).hand?.shown)
        assertEquals("cards nobody owns stay as they were laid", listOf(0, 1), plan(hand(ann).copy(id = PileId("run"), pieces = listOf(nine, seven))).shared.groups.single().spots.single().shown)
    }

    @Test
    fun aHandInSuitOrderTurnsFromBlackToRed() {
        val hand = hand(ann, seven.copy(suit = Suit.DIAMONDS), seven.copy(suit = Suit.CLUBS), seven, seven.copy(suit = Suit.SPADES), seven.copy(rank = Rank.TWO))

        assertEquals(listOf(1, 0, 3, 4, 2), plan(hand, order = HandOrder.SUIT).hand?.shown)
    }

    @Test
    fun jokersAreLastInAHandWhateverItIsSortedBy() {
        val hand = hand(ann, *twoJokers.toTypedArray(), seven)

        assertEquals(listOf(2, 0, 1), plan(hand).hand?.shown)
        assertEquals(listOf(2, 1, 0), plan(hand, order = HandOrder.SUIT).hand?.shown)
    }

    @Test
    fun eachGamesHandIsSortedAsItLastWas() {
        val orders = HandOrders(TestStore())
        orders["Hearts"] = HandOrder.SUIT

        assertEquals(listOf(HandOrder.SUIT, null), listOf(orders["Hearts"], orders["War"]))
    }

    @Test
    fun whatTheTableKeepsIsToldToThoseItIsOf() {
        val view = TableView(emptyList(), facts = listOf(Fact("Trump", "spades"), Fact("Score", "45", setOf(ann, Seat(2))), Fact("Bid", "3", setOf(ann)), Fact("Dealer", seats = setOf(bea))))

        // A space written _ is one no line is broken at
        fun said(seat: Seat?) = view.factsOf(seat).map { it.replace('\u00A0', '_') }

        assertEquals(listOf("Trump_spades"), said(seat = null))
        assertEquals(listOf(listOf("Score_45", "Bid_3"), listOf("Dealer"), listOf("Score_45"), emptyList()), seats(4).map(::said))
    }

    @Test
    fun aSuitInWhatTheGameSaysIsAskedForAsPlainTypeAndNotAsAnEmoji() =
        assertEquals("Bea lays 7♠\uFE0E, 8♠\uFE0E, red joker", Notice("lays 7♠, 8♠, red joker", bea).about("Bea", Wording()))

    @Test
    fun aPileIsNamedIfItIsSquaredUpAndItsGameHasANameForIt() {
        assertTrue(Spot(stack("deck")).named)
        assertFalse(Spot(stack("deck").copy(label = "")).named)
        assertFalse(Spot(down(ann)).named)
    }

    @Test
    fun moreOfASquaredUpPileThanOfARowShowsFromUnderAnother() = assertTrue(Spot(stack("top", ann), stack("bottom", ann)).heightInCards > Spot(down(ann), up(ann)).heightInCards)

    @Test
    fun aStackShowsItsTop() = assertEquals(listOf(8), Spot(stack("deck")).shown)

    @Test
    fun aCoveredRowHasAPlaceForEveryCardOverOrUnder() {
        assertEquals(3, Spot(down(ann, 3), up(ann, 1)).places)
        assertEquals(3, Spot(down(ann, 1), up(ann, 3)).places)
    }

    @Test
    fun aRowIsAsLongAsItWasBeforeCardsLeftGapsInIt() {
        assertEquals(3, Spot(down(ann, 1).copy(gaps = setOf(1, 2))).places)
        assertEquals(3, Spot(down(ann, 0), up(ann, 1).copy(gaps = setOf(0, 2))).places)
    }

    @Test
    fun aBoardOfPegsIsApartFromThePilesInTheMiddle() {
        val board = PileView(PileId("board"), "Board", PileLayout.ROW, listOf(Peg(track = 0, hole = 0)), kind = PieceKind.PEG)
        val plan = plan(board, stack("deck"))

        assertEquals(listOf(board), plan.wholes)
        assertEquals(listOf("deck"), plan.shared.groups.single().names)
    }

    @Test
    fun onlyInTheMiddleIsAnEmptyPileNothingToSee() {
        assertTrue(Spot(played(ann, 0)).vacant)
        assertFalse(Spot(played(ann, 1)).vacant)
        assertFalse(Spot(down(ann, 0)).vacant)
    }

    private fun fit(width: Int, height: Int, vararg groups: Group) = Strip(groups.toList()).let { it.fit(width.dp * groups.size + Gap * 2 * (groups.size - 1), height.dp, name = 16.dp, middle = 72.dp) }

    private fun group(vararg spots: Spot) = Group(null, spots.toList())

    private val fan = Spot(hand(bea, null, null, null), fanned = true)
    private val covered = Spot(down(bea), up(bea))
    private val named = Spot(stack("deck"))

    @Test
    fun pilesTakeTheLinesThatLeaveTheirCardsWidest() {
        assertEquals("side by side where it is wide", 1, fit(400, 80, group(fan, covered)).lines)
        assertEquals("one over the other where it is narrow", 2, fit(80, 200, group(fan, covered)).lines)
    }

    @Test
    fun aRowOverlapsOnlyWhereThatLetsItsCardsBeWider() {
        fun step(width: Int, height: Int) = fit(width, height, group(covered)).let { it.card to group(covered).inLines(it.lines, clear = true).single().step(width.dp, it.card) }

        step(400, 400).let { (card, step) -> assertEquals(card + Gap, step) }
        step(80, 200).let { (card, step) ->
            assertTrue("$step of $card", step < card && step >= card * PEEK)
            assertTrue("wider than three side by side", card * 3 > 80.dp)
        }
    }

    @Test
    fun besideOtherPilesTheCardsOfOneAlwaysOverlap() {
        val run = Spot(PileView(PileId("run"), "", PileLayout.ROW, List(2) { seven }))
        fun isOverlapping(vararg groups: Group) = Strip(groups.toList()).let { it.lines(groups.first(), 1).single().step(800.dp, 70.dp) < 70.dp }

        assertFalse("alone", isOverlapping(group(run)))
        assertTrue(isOverlapping(group(run, run)))
        assertTrue("beside another seat's", isOverlapping(group(run), group(run)))
        assertFalse("joined with all there is", isOverlapping(group(run, run).copy(joined = true)))
    }

    private fun dice(seat: Seat, count: Int) = PileView(PileId("dice", seat), "", PileLayout.ROW, List(count) { null }, kind = PieceKind.DIE)

    @Test
    fun manyDiceAtOneOfSeveralSeatsAcrossTheTableLieInTwoRowsWithTheShortOneInTheMiddle() {
        fun spots(players: Int, count: Int) = plan(*seats(players).map { dice(it, count) }.toTypedArray(), players = players).run { nearTable.groups + farTable.groups }.map { it.spots.single() }

        val (near, far) = spots(players = 3, count = 5)
        assertEquals(listOf(3, 5), listOf(far.places, near.places))
        assertEquals(listOf(Offset(0f, 0f), Offset(1f, 0f), Offset(2f, 0f), Offset(0.5f, 1f), Offset(1.5f, 1f)), (0..4).map(far::inRows))
        assertEquals(2 + ROWS_APART, far.heightInCards, 0.001f)
        assertEquals("a die is as high as it is wide", 1f, near.heightInCards, 0.001f)

        assertEquals("few enough for one row", 3, spots(players = 3, count = 3).last().places)
        assertEquals("the only seat across the table", 5, spots(players = 2, count = 5).last().places)
    }

    @Test
    fun cardsThatAreAllFaceLieClearOfEachOtherInAsManyRowsAsTheyTakeAndEachPileOnALineOfItsOwn() {
        fun seats(deck: Deck) = plan(*seats(3).flatMap { listOf(down(it, 1), down(it, 7).copy(id = PileId("numbers", it))) }.toTypedArray(), players = 3, deck = deck).run { nearTable.groups + farTable.groups }

        val (near, far) = seats(Deck.DECO)
        assertEquals(listOf(7 to 1, 3 to 3), listOf(near, far).map { it.spots.last() }.map { it.places to it.rows })
        assertTrue("each row on the foot of the one above", far.spots.last().heightInCards < CARD_ASPECT * 3)

        val lines = near.inLines(1, clear = false)
        assertEquals(listOf(1, 1), lines.map { it.spots.size })
        assertTrue(lines.last().run { step(300.dp, widest(300.dp, overlapping = true)) >= widest(300.dp, overlapping = true) })

        assertEquals("of any other deck", 1, seats(Deck.OVAL).last().run { inLines(1, clear = false).size * spots.last().rows })
    }

    @Test
    fun diceLieClearOfEachOtherHoweverLittleRoomThereIs() {
        val line = Line(listOf(Spot(dice(ann, 6))), joined = false, clear = false)
        val die = line.widest(200.dp, overlapping = true)

        assertEquals((die + Gap).value, line.step(200.dp, die).value, 0.01f)
        assertEquals(200f, (die * 6 + Gap * 5).value, 0.01f)
    }

    @Test
    fun onlyAPileJoinedToTheNextIsCoveredByIt() {
        fun showing(joined: Boolean) = Line(listOf(named, covered), joined, clear = false).showing(step = 30.dp, card = 70.dp)

        assertEquals(listOf(30.dp, 70.dp), listOf(showing(joined = true), showing(joined = false)))
    }

    /** As on a phone of 411 by 891. */
    @Test
    fun aWarBetweenFourIsFoughtWithCardsAsLargeAsABattle() {
        val stake = stack("stake", bea).copy(place = PilePlace.InMiddle)
        fun fit(staked: Int, turned: Int) = plan(stake.copy(pieces = List(staked) { null }), played(bea, turned), players = 4).farMiddle.fit(387.dp, 130.dp, name = 16.dp, TableCard)

        assertEquals(Fit(lines = 1, TableCard), fit(staked = 0, turned = 1))
        assertEquals(fit(staked = 0, turned = 1), fit(staked = 3, turned = 2))
    }

    @Test
    fun theMostCrowdedOfSeveralGroupsDecidesForAll() =
        assertEquals(fit(80, 100, group(fan, covered)), fit(80, 100, group(fan, covered), group(), group(fan, Spot(down(bea, 1)))))

    @Test
    fun whateverTheRoomItsPilesFitIt() {
        for (width in 60..400 step 20) {
            for (height in 60..400 step 20) {
                val group = group(named, covered)
                val fit = fit(width, height, group)
                val lines = Strip(listOf(group)).lines(group, fit.lines)
                val wide = lines.maxOf { line -> line.spots.fold(Gap * (line.spots.size - 1)) { sum, spot -> sum + fit.card * spot.firstInCards + line.step(width.dp, fit.card) * (spot.places - 1) } }
                val high = lines.fold(Gap * (lines.size - 1)) { sum, line -> sum + fit.card * line.spots.maxOf { it.heightInCards } + if (line.spots.any { it.named }) 16.dp else 0.dp }

                assertTrue("$wide of $width", wide.value <= width + 0.01f)
                assertTrue("$high of $height", high.value <= height + 0.01f)
                assertTrue(fit.card <= 72.dp)
            }
        }
    }

    @Test
    fun rowsInTheMiddleGiveWayToTheNamesOfThePilesBesideThem() {
        val rows = List(4) { PileView(PileId("row$it"), "", PileLayout.ROW, List(9) { seven }) }
        val strip = plan(stack("deck"), stack("discard"), *rows.toTypedArray()).shared
        val fit = strip.fit(336.dp, 200.dp, name = 16.dp, TableCard)

        for (line in strip.lines(strip.groups.single(), fit.lines)) {
            val wide = line.spots.fold(Gap * (line.spots.size - 1)) { sum, spot -> sum + if (spot.named) 48.dp else fit.card + line.step(336.dp, fit.card) * (spot.places - 1) }

            assertTrue("$wide with cards of ${fit.card}", fit.card < 48.dp && wide.value < 336.01f)
        }
    }

    @Test
    fun pilesInTheMiddleOfOneOwnerLieOnOneLine() {
        val rows = listOf(ann, bea, bea, Seat(2)).mapIndexed { index, seat -> PileView(PileId("row$index"), "", PileLayout.ROW, List(3) { seven }, PilePlace.Owned(seat)) }
        val strip = plan(stack("deck"), *rows.toTypedArray(), players = 3).shared

        assertEquals(listOf(listOf("deck", "row0"), listOf("row1", "row2", "row3")), strip.lines(strip.groups.single(), count = 2).map { line -> line.spots.map { it.pile.id.name } })
        assertEquals(listOf(null, "P0", "P1", "P2"), strip.groups.single().spots.byOwner.map { it.first().owner?.name })
    }

    @Test
    fun whatEveryonePlaysToHasALineOfItsOwnHoweverFewItHolds() {
        fun strip(count: Int) = plan(stack("deck"), stack("starter"), PileView(PileId("count"), "", PileLayout.ROW, List(count) { seven }, PilePlace.InMiddle)).shared

        for (count in listOf(0, 1, 8)) {
            assertEquals(listOf(listOf("deck", "starter"), listOf("count")), strip(count).run { lines(groups.single(), count = 1) }.map { line -> line.spots.map { it.pile.id.name } })
            assertEquals("with $count", strip(4).height(328.dp, 16.dp, 72.dp), strip(count).height(328.dp, 16.dp, 72.dp))
        }
    }

    /** What a phone of 360 by 640 leaves of its height for the cards on the table, under five names and over a hand. */
    @Test
    fun cardsInTheMiddleAreTheLargestOnTheTableHoweverSmallThePhone() {
        for ((height, name) in listOf(260 to 16, 225 to 21)) {
            for (players in 2..5) {
                val seated = seats(players).flatMap { listOf(hand(it, if (it == ann) seven else null), up(it), down(it)) }
                val plan = plan(*seated.toTypedArray(), stack("deck"), stack("pile"), players = players)
                val middle = plan.middleCard(336.dp, height.dp, name.dp)
                fun card(strip: Strip) = strip.fit(336.dp, strip.height(336.dp, name.dp, middle), name.dp, middle).card

                assertTrue("$middle with $players", middle >= 40.dp)
                assertEquals(middle.value, card(plan.shared).value, 0.01f)
                assertTrue("a far seat's are ${card(plan.farTable)}", card(plan.farTable) < middle)
                assertTrue("this seat's are ${card(plan.nearTable)}", card(plan.nearTable) < middle)
                assertTrue("all of it fits", plan.strips.sumOf { it.height(336.dp, name.dp, middle).value.toDouble() } <= height)
            }
        }
    }

    private fun around(vararg lengths: Int) = Direction.entries.zip(lengths.toList()) { direction, length ->
        PileView(PileId("$direction"), "", PileLayout.ROW, List(length) { seven }, PilePlace.Around(PileId("deck"), direction))
    }

    /** Kings in the Corner, as its piles grow: on a phone of 360 by 640, over a hand. */
    @Test
    fun pilesAroundAnotherAreLargeEnoughToRead() {
        fun fit(vararg lengths: Int): Fit {
            val plan = plan(stack("deck"), *around(*lengths).toTypedArray(), hand(ann, seven), hand(bea, null, null), players = 2)
            val middle = plan.middleCard(336.dp, 280.dp, 16.dp)

            assertEquals(listOf("deck"), plan.shared.groups.single().names)
            return plan.shared.fit(336.dp, plan.shared.height(336.dp, 16.dp, middle), 16.dp, middle)
        }

        val start = fit(1, 0, 1, 0, 1, 0, 1, 0)
        val short = fit(2, 0, 3, 0, 2, 0, 5, 0)
        val long = fit(13, 4, 8, 1, 13, 3, 1, 9)

        assertTrue("$start", start.card >= 48.dp)
        assertTrue("$short", short.card >= 40.dp && short.most > 5)
        assertTrue("$long", long.card >= 38.dp && long.most < 13)
    }

    @Test
    fun aSqueezedPileStillShowsItsFirstCardsRankAndAllOfItsLast() {
        val pile = spokes(13).single()
        val squeezed = pile.copy(most = 4)

        assertEquals(spokes(4).single().length, squeezed.length, 0.001f)
        assertEquals(listOf(0f, PEEK), listOf(0, 1).map(squeezed::start))
        assertEquals(squeezed.length - CARD_ASPECT, squeezed.start(12), 0.001f)
        assertEquals(PEEK * 7, pile.start(7), 0.001f)
    }

    private fun spokes(vararg lengths: Int) = around(*lengths).map { Spoke(it, (it.place as PilePlace.Around).direction) }

    @Test
    fun cardsAroundAPileHaveTheirTopsTowardIt() {
        val turns = spokes(1, 1, 1, 1, 1, 1, 1, 1).map { ((it.turn + 180).mod(360f) - 180).roundToInt() }

        // From straight up, clockwise
        assertEquals(listOf(-180, -135, -90, -45, 0, 45, 90, 135), turns)
    }

    @Test
    fun pilesAroundAnotherLieClearOfItAndOfEachOtherHoweverLong() {
        fun Spoke.covers(point: Offset): Boolean {
            val turned = turn * PI.toFloat() / 180
            val (x, y) = point - middle

            return abs(x * cos(turned) + y * sin(turned)) < 0.5f && abs(y * cos(turned) - x * sin(turned)) < length / 2
        }

        val spokes = spokes(13, 1, 13, 13, 1, 13, 13, 13)
        val grid = (-80..80).map { it / 10f }
        for (point in grid.flatMap { x -> grid.map { y -> Offset(x, y) } }) {
            val covering = spokes.filter { it.covers(point) }
            val deck = abs(point.x) < 0.5f && abs(point.y) < CARD_ASPECT / 2

            assertTrue("$point is under $covering", covering.size <= if (deck) 0 else 1)
            assertTrue("$point is out of bounds", covering.all { point in it.bounds.inflate(0.01f) })
        }
    }

    /** As many melds as Rummy can have, in what each screen leaves for the cards on the table of five. */
    @Test
    fun tenRunsInTheMiddleCanBeReadAtATableOfFive() {
        val rooms = mapOf("a phone of 360 by 640" to (336 to 240), "in large text" to (336 to 205), "on its side" to (345 to 186), "a tablet" to (616 to 400))
        val ways = mapOf("as they come" to listOf(8, 4, 3, 3, 4, 3, 3, 6, 3, 3), "the long ones together" to listOf(3, 3, 3, 3, 3, 3, 10, 7, 4, 3))

        for ((screen, room) in rooms) {
            for ((way, lengths) in ways) {
                val runs = lengths.mapIndexed { at, length -> PileView(PileId("run$at"), "", PileLayout.ROW, List(length) { seven }) }
                val hands = seats(5).map { if (it == ann) hand(it, seven) else hand(it, null, null, null) }
                val plan = plan(stack("deck"), stack("discard"), *runs.toTypedArray(), *hands.toTypedArray(), players = 5)
                val (width, height) = room.first.dp to room.second.dp
                val middle = plan.middleCard(width, height, 16.dp)
                val fit = plan.shared.fit(width, plan.shared.height(width, 16.dp, middle), 16.dp, middle)

                assertTrue("$screen, $way: $fit", fit.lines > 1 && fit.card >= 28.dp)
                assertTrue("$screen, $way: all of it fits", plan.strips.sumOf { it.height(width, 16.dp, middle).value.toDouble() } <= height.value)
            }
        }
    }

    /** Golf, on the same phone as Kings in the Corner. */
    @Test
    fun columnsOfTwoPilesFitAtFiveSeats() {
        val columns = seats(5).flatMap { seat ->
            (1..3).flatMap { listOf(stack("top$it", seat).copy(label = "", pieces = listOf(null)), stack("bottom$it", seat).copy(label = "", pieces = listOf(null), place = PilePlace.Over(PileId("top$it", seat)))) } +
                stack("drawn", seat).copy(label = "", pieces = emptyList())
        }
        val plan = plan(*columns.toTypedArray(), stack("deck"), stack("discard"), players = 5)
        val middle = plan.middleCard(336.dp, 400.dp, 16.dp)
        fun card(strip: Strip) = strip.fit(336.dp, strip.height(336.dp, 16.dp, middle), 16.dp, middle).card

        assertTrue("this seat's are ${card(plan.nearTable)}", card(plan.nearTable) >= 44.dp)
        assertTrue("a far seat's are ${card(plan.farTable)}", card(plan.farTable) >= 20.dp)
    }

    @Test
    fun onlyOnAPhoneOnItsSideIsTheNearSeatBesideTheTable() {
        assertTrue("a phone on its side", isBeside(800.dp, 360.dp))
        assertFalse("a phone", isBeside(360.dp, 640.dp))
        assertFalse("half a phone's screen", isBeside(360.dp, 400.dp))
        assertFalse("a tablet", isBeside(1280.dp, 752.dp))
    }

    /** What a phone of 360 by 800 on its side leaves beside the near seat, under four names. */
    @Test
    fun cardsInTheMiddleAreLargeEnoughToReadOnAPhoneOnItsSide() {
        val seated = seats(5).flatMap { listOf(hand(it, if (it == ann) seven else null), up(it), down(it)) }
        val plan = plan(*seated.toTypedArray(), stack("deck"), stack("pile"), players = 5)
        val middle = plan.middleCard(430.dp, 230.dp, 16.dp, plan.strips - plan.nearTable)

        assertTrue("$middle", middle >= 48.dp)
    }

    @Test
    fun diceAloneAreLargeOnlyWhereThereIsRoomOverThemForWhatTheyComeTo() {
        val plan = plan(PileView(PileId("dice"), "", PileLayout.ROW, List(2) { null }, kind = PieceKind.DIE), players = 8)

        assertTrue("a phone", plan.middleCard(336.dp, 400.dp, 16.dp) > TableCard)
        assertEquals("a phone on its side", TableCard, plan.middleCard(430.dp, 100.dp, 16.dp))
    }

    @Test
    fun onceThereIsNoHandTheCardsAtItsSeatAreAsLargeAsThoseInTheMiddle() {
        val plan = plan(hand(ann), up(ann), down(ann), stack("deck"))
        val middle = plan.middleCard(336.dp, 400.dp, 16.dp)

        assertEquals(middle, plan.nearTable.fit(336.dp, 400.dp, 16.dp, middle).card)
    }

    @Test
    fun aHeapShowsItsLastFourCardsInRoomItHasFromTheFirst() {
        fun heap(count: Int) = Spot(PileView(PileId("pile"), "Pile", PileLayout.HEAP, List(count) { seven }))

        assertEquals(listOf(3, 4, 5, 6), heap(7).shown)
        assertEquals(listOf(0), heap(1).shown)
        assertEquals(heap(7).bounds, heap(0).bounds)
        assertTrue(heap(1).named)
    }

    @Test
    fun noTwoOfTheCardsAHeapShowsLieAlike() {
        val heap = PileView(PileId("pile"), "Pile", PileLayout.HEAP, List(9) { seven })

        assertTrue(Spot(heap).shown.map(heap::lean).let { it == it.distinct() })
        assertEquals(0f, heap.copy(layout = PileLayout.ROW).lean(1))
    }
}
