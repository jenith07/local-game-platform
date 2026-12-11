package com.sqftware.gamenight.table

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The table offers what the legal moves allow and nothing else, whatever game they come from. */
class PickingTest {
    private val ann = Seat(0)
    private val hand = PileId("hand", ann)
    private val unseen = PileId("unseen", ann)
    private val laid = PileId("laid", ann)
    private val heap = PileId("heap")
    private val other = PileId("other")

    private val three = Card(Rank.THREE, Suit.CLUBS)
    private val sevens = listOf(Card(Rank.SEVEN, Suit.HEARTS), Card(Rank.SEVEN, Suit.SPADES))
    private val nine = Card(Rank.NINE, Suit.DIAMONDS)

    /** A hand of 3, 7, 7, 9 over three cards nobody sees, beside a heap. */
    private fun view(inHand: List<Card?> = listOf(three) + sevens + nine, onHeap: List<Card?> = listOf(Card(Rank.SIX, Suit.CLUBS))) = TableView(
        listOf(
            PileView(hand, "Hand", PileLayout.ROW, inHand),
            PileView(unseen, "Unseen", PileLayout.ROW, listOf(null, null, null)),
            PileView(laid, "Laid", PileLayout.ROW, emptyList()),
            PileView(heap, "Heap", PileLayout.STACK, onHeap),
            PileView(other, "Other", PileLayout.STACK, emptyList()),
        ),
    )

    private fun play(vararg positions: Int, from: PileId = hand, to: PileId = heap) = Move.Play(from, positions.toList(), to)

    /** Either seven, both of them, or the nine: the three beats nothing. */
    private val aboveTheSix = listOf(play(1), play(2), play(1, 2), play(3))

    /** Touches cards one after another, as a player does, each against what the touch before it left picked. */
    private fun touching(moves: List<Move>, vararg positions: Int, pile: PileId = hand, view: TableView = view()): Offer =
        positions.fold(Offer(view, moves)) { offer, position -> Offer(view, moves, offer.touch(pile, position)) }

    private val write = Move.Write("Guess", least = 2, most = 4, spaced = true)

    /** Types keys one after another, each after what the last one left typed. */
    private fun typing(keys: String, vararg moves: Move): Offer = keys.fold(Offer(view(), moves.toList(), chosen = write)) { offer, key -> Offer(view(), moves.toList(), chosen = offer.type(key)) }

    @Test
    fun wordsAreTypedALetterAtATimeWithASpaceBetweenThem() {
        assertEquals(listOf("", "A", "A B", "AB", "ABCD"), listOf(" ", " A", "A  B", "ABC${Offer.BACK}", "ABCDE").map { typing(it, write).typed?.text })
        assertNull(typing("A", write).written)
        assertEquals("typed with a space after it", write.copy(text = "AB"), typing("AB ", write).written)
    }

    @Test
    fun onlyWhatWasAskedForCanBeWritten() {
        assertEquals(listOf(true, true), listOf("AB", "A B").map { write.covers(write.copy(text = it)) })
        assertEquals(emptyList<String>(), listOf("", "A", "ABCDE", "  ", " AB", "ab", "A1", "A  B").filter { write.covers(write.copy(text = it)) })
        assertFalse(write.copy(spaced = false).covers(write.copy(spaced = false, text = "A B")))
        assertFalse(write.covers(write.copy(most = 9, text = "ABCDE")))
    }

    @Test
    fun aLetterIsSaidByItsKeyIfThereAreAny() {
        val call = Move.Say("E")
        val keyed = Offer(view().copy(hasKeyboard = true), listOf(call))

        assertEquals(mapOf('E' to call), keyed.keys)
        assertEquals(emptyList<Move>(), keyed.says)
        assertEquals(listOf(call), Offer(view(), listOf(call)).says)
    }

    @Test
    fun whatIsThereToStartFromIsTypedOver() {
        val begun = write.copy(text = "ABC")

        assertEquals("AB", Offer(view(), listOf(begun)).type(Offer.BACK)?.text)
        assertEquals("AB", Offer(view(), listOf(begun), chosen = begun.copy(text = "AB")).typed?.text)
    }

    @Test
    fun whatIsTypedIsReadWithWhatIsStillToCome() {
        assertEquals(listOf("_", "AB_", "ABCD"), listOf("", "AB", "ABCD").map { write.copy(text = it).line })
        assertEquals(listOf("_E _T", "HE _T", "HE IT"), listOf("", "H", "HI").map { Move.Write("Guess", 2, 2, text = it, blanks = "_E _T").line })
    }

    @Test
    fun onlyACardSomePlayHoldsCanBePicked() {
        val offer = Offer(view(), aboveTheSix)

        assertEquals(listOf(false, true, true, true), (0..3).map { offer.canTouch(hand, it) })
        assertFalse(offer.canTouch(unseen, 0))
        assertNull(offer.touch(hand, 0))
        assertNull(offer.pick)
    }

    @Test
    fun aCardJoinsThePickIfSomePlayHoldsItWithEverythingPickedAlready() {
        assertEquals(setOf(1, 2), touching(aboveTheSix, 1).touch(hand, 2)?.positions)
    }

    @Test
    fun aCardNoPlayHoldsWithAnythingPickedReplacesThePick() {
        assertEquals(setOf(3), touching(aboveTheSix, 1).touch(hand, 3)?.positions)
        assertEquals(setOf(3), touching(aboveTheSix, 1, 2).touch(hand, 3)?.positions)
    }

    @Test
    fun aCardThatCouldBePlayedWithOnlySomeOfThePickLeavesItAsItIs() {
        val pairs = listOf(play(0, 1), play(1, 2))
        val offer = touching(pairs, 0, 1)

        assertEquals(setOf(0, 1), offer.touch(hand, 2)?.positions)
        assertFalse(offer.canTouch(hand, 2))
        assertTrue(offer.canPlay(hand, 2))
        // Once the card it does not go with is put back, it can join
        assertEquals(setOf(1, 2), touching(pairs, 0, 1, 0).touch(hand, 2)?.positions)
    }

    @Test
    fun aCardNoPlayHoldsLeavesThePickAsItIs() {
        assertEquals(setOf(1), touching(aboveTheSix, 1).touch(hand, 0)?.positions)
    }

    @Test
    fun aPickThatIsTheWholeOfAPlayIsReadyToPlay() {
        assertEquals(emptyMap<PileId, Move>(), Offer(view(), aboveTheSix).ready)
        assertEquals(mapOf(heap to play(1)), touching(aboveTheSix, 1).ready)
        assertEquals(mapOf(heap to play(1, 2)), touching(aboveTheSix, 2, 1).ready)
    }

    @Test
    fun aPickedCardIsPutBackByTouchingItAgain() {
        val offer = touching(aboveTheSix, 1, 2, 1)

        assertEquals(setOf(2), offer.pick?.positions)
        assertFalse(offer.isPicked(hand, 1))
        assertNull(touching(aboveTheSix, 1, 1).pick)
    }

    @Test
    fun aPlayOfSeveralCardsIsReadyOnlyOnceAllOfThemArePicked() {
        // Any three of six, as when a hand is thinned before play
        val six = List(6) { Card(Rank.entries[it], Suit.CLUBS) }
        val anyThree = (0..5).flatMap { a -> (a + 1..5).flatMap { b -> (b + 1..5).map { c -> play(a, b, c, to = laid) } } }
        val view = view(inHand = six)

        assertEquals(emptyMap<PileId, Move>(), touching(anyThree, 0, 4, view = view).ready)

        val full = touching(anyThree, 0, 4, 2, view = view)
        assertEquals(mapOf(laid to play(0, 2, 4, to = laid)), full.ready)
        assertEquals(listOf(true, false, true, false, true, false), (0..5).map { full.isPicked(hand, it) })
        // One card too many costs the player none of the three
        assertEquals(setOf(0, 2, 4), full.touch(hand, 5)?.positions)
    }

    @Test
    fun aPlayOfAnyFewCardsIsReadyWithEachNumberOfThemUpToTheMost() {
        val anyTwo = Move.Play(hand, listOf(0, 1, 2, 3), heap, most = 2)

        assertEquals(mapOf(heap to anyTwo.copy(positions = listOf(3))), touching(listOf(anyTwo), 3).ready)

        val full = touching(listOf(anyTwo), 3, 0)
        assertEquals(mapOf(heap to anyTwo.copy(positions = listOf(0, 3))), full.touches)
        assertEquals(setOf(0, 3), full.touch(hand, 1)?.positions)
    }

    @Test
    fun aPickThatMayGoToMoreThanOnePileGoesToTheOneTouched() {
        val bea = PileId("hand", Seat(1))
        val eachWay = listOf(heap, other, bea).associateWith { play(1, to = it) }

        assertEquals(eachWay, touching(eachWay.values.toList(), 1).ready)
        assertEquals(eachWay, touching(eachWay.values.toList(), 1).touches)
    }

    @Test
    fun piecesOfNobodysThatAreAllThereIsToPlayToSeveralPilesArePickedAlready() {
        val both = listOf(play(0, from = heap, to = laid), play(0, from = heap, to = other))

        assertEquals(both.associateBy { it.to }, Offer(view(), both).touches)
        for (moves in listOf(listOf(play(1), play(1, to = other)), both.take(1), both + play(3), both + Move.Say("Pass"), both + Move.Take(heap, hand))) {
            assertNull(Offer(view(), moves).pick)
        }
        assertNull(Offer(view(), both, live = emptyList()).pick)
    }

    @Test
    fun aPileAPickCanGoToIsTouchedForThatWhateverElseItCouldBeTouchedFor() {
        val turn = Move.Flip(heap, heap)
        val moves = listOf(play(1), turn, play(1, to = unseen), play(0, from = unseen, to = other))

        assertEquals(mapOf(heap to turn), Offer(view(), moves).touches)
        assertEquals(mapOf(heap to play(1), unseen to play(1, to = unseen)), touching(moves, 1).touches)
    }

    /** The heap goes onto the cards laid or the other pile, which goes nowhere but onto the heap. */
    private val wholePiles = listOf(Move.Take(heap, laid), Move.Take(heap, other), Move.Take(other, heap))

    private fun lifting(moves: List<Move>, vararg piles: PileId): Offer = piles.fold(Offer(view(), moves)) { offer, pile -> Offer(view(), moves, offer.lift(pile)) }

    @Test
    fun aPileWithSeveralPlacesToGoIsLiftedThenLaidOnTheOneTouched() {
        val before = Offer(view(), wholePiles)
        assertEquals(setOf(heap), before.lifts)
        assertEquals("one with a single place to go is moved at a touch", mapOf(other to wholePiles[2]), before.touches)
        assertEquals(listOf(wholePiles[2]), before.pressed)

        val lifted = lifting(wholePiles, heap)
        assertEquals(heap, lifted.pick?.from)
        assertEquals(mapOf(laid to wholePiles[0], other to wholePiles[1]), lifted.touches)
    }

    @Test
    fun aLiftedPileIsPutBackByTouchingItAgainAndForCardsOrAnotherPilePickedInstead() {
        val moves = wholePiles + Move.Take(unseen, heap) + Move.Take(unseen, laid) + aboveTheSix

        assertNull(lifting(moves, heap, heap).pick)
        assertEquals(unseen, lifting(moves, heap, unseen).pick?.from)
        assertEquals(setOf(1), lifting(moves, heap).touch(hand, 1)?.positions)
        assertEquals(heap, touching(moves, 1).lift(heap)?.from)
    }

    @Test
    fun aLiftedPileIsDroppedOnceItHasChangedOrHasNowhereToGo() {
        val picked = lifting(wholePiles, heap).pick

        assertNull(Offer(view(onHeap = emptyList()), wholePiles, picked).pick)
        assertNull(Offer(view(), emptyList(), picked).pick)
    }

    @Test
    fun aPileWithTwoPlacesToGoIsLiftedEvenWhileOneOfThemIsHeld() {
        val (toLaid, toOther) = wholePiles
        val moves = listOf(toLaid, toOther)
        val before = Offer(view(), moves, live = listOf(toLaid))

        assertEquals(setOf(heap), before.lifts)
        assertEquals(emptyMap<PileId, Move>(), before.touches)
        assertEquals(emptyList<Move>(), before.pressed)

        val lifted = Offer(view(), moves, before.lift(heap), live = listOf(toLaid))
        assertEquals("both are places to go", setOf(laid, other), lifted.ready.keys)
        assertEquals("and one can be gone to yet", mapOf(laid to toLaid), lifted.touches)
    }

    @Test
    fun aLoneLiveFlipAmongHeldMovesIsNotAllASeatCanDo() {
        val turn = Move.Flip(unseen, laid)
        val offer = Offer(view(), listOf(turn, Move.Flip(heap, laid)) + aboveTheSix, live = listOf(turn))

        assertNull(offer.onlyTurn)
        assertEquals(mapOf(unseen to turn), offer.touches)
    }

    @Test
    fun aCardIsPickedOnlyForAPlayThatIsLiveAndIsPlayableAllTheSame() {
        val offer = Offer(view(), aboveTheSix, live = listOf(play(1)))

        assertEquals(listOf(false, true, false, false), (0..3).map { offer.canTouch(hand, it) })
        assertEquals(listOf(false, true, true, true), (0..3).map { offer.canPlay(hand, it) })

        val picked = Offer(view(), aboveTheSix, offer.touch(hand, 1), live = listOf(play(1), play(2)))
        assertEquals("not joined for a pair that is held, nor put back for it", setOf(1), picked.touch(hand, 2)?.positions)
        assertNull("dropped once none of its plays is live", Offer(view(), aboveTheSix, picked.pick, live = emptyList()).pick)
    }

    @Test
    fun wordsAreOfferedInTheOrderTheGameGivesThem() {
        val words = listOf("Hit", "Stand", "Double").map { Move.Say(it) }

        assertEquals(words, Offer(view(), words + aboveTheSix).says)
        assertEquals(emptyMap<PileId, Move>(), Offer(view(), words).touches)
    }

    @Test
    fun aWordCanBeSaidByTouchingAnyPileItIsSaidAt() {
        val say = Move.Say("Collect", listOf(heap, laid))

        assertEquals(mapOf(heap to say, laid to say), Offer(view(), listOf(say)).touches)
        assertEquals("not yet", emptyMap<PileId, Move>(), Offer(view(), listOf(say), live = emptyList()).touches)
    }

    @Test
    fun aCardNobodySeesIsPickedByItsPlace() {
        val blind = listOf(play(0, from = unseen), play(1, from = unseen), play(2, from = unseen))
        val offer = touching(blind, 1, pile = unseen)

        assertEquals(mapOf(heap to play(1, from = unseen)), offer.ready)
        assertEquals(setOf(0), offer.touch(unseen, 0)?.positions)
    }

    @Test
    fun aCardOfAnotherPileCannotJoinAPickAndSoReplacesIt() {
        val fromEither = listOf(play(1), play(0, from = unseen))

        assertEquals(Pick(unseen, setOf(0), listOf(null, null, null)), touching(fromEither, 1).touch(unseen, 0))
    }

    @Test
    fun aPickIsDroppedWhenItsPileChangesUnderItAndKeptWhenAnotherDoes() {
        val picked = touching(aboveTheSix, 1, 2).pick

        assertEquals(picked, Offer(view(onHeap = emptyList()), aboveTheSix, picked).pick)
        assertNull(Offer(view(inHand = listOf(three) + sevens), aboveTheSix, picked).pick)
    }

    @Test
    fun aPickIsDroppedOnceNoPlayHoldsIt() {
        val picked = touching(aboveTheSix, 1, 2).pick

        assertNull(Offer(view(), listOf(play(3)), picked).pick)
        assertNull(Offer(view(), emptyList(), picked).pick)
    }

    @Test
    fun aPileToTurnOrToTakeIsOfferedAsItIs() {
        val turn = Move.Flip(unseen, laid)
        val take = Move.Take(heap, hand)
        val offer = Offer(view(), listOf(turn, take))

        assertEquals(mapOf(unseen to turn, heap to take), offer.touches)
        assertEquals(listOf(take), offer.pressed)
        assertFalse(offer.picks)
        assertFalse(offer.touchesPiles)
    }

    @Test
    fun aPileWhoseNameIsNotShownIsTakenByTouchAloneUnlessATouchOnItMeansSomethingElse() {
        val take = Move.Take(heap, hand)
        val heaps = view().piles.first { it.id == heap }.let { listOf(it.copy(label = ""), it.copy(layout = PileLayout.ROW)) }

        for (view in heaps.map { changed -> view().run { copy(piles = piles.map { if (it.id == heap) changed else it }) } }) {
            val offer = Offer(view, listOf(take))
            assertEquals(emptyList<Move>(), offer.pressed)
            assertEquals(mapOf(heap to take), offer.touches)
            assertTrue(offer.touchesPiles)

            for (other in listOf(Move.Flip(heap, laid), play(0, from = heap, to = hand))) {
                assertEquals("$other", listOf(take), Offer(view, listOf(take, other)).pressed)
            }
        }
    }

    @Test
    fun thePileAWholePickGoesToIsTouchedToPlayIt() {
        assertEquals(emptyMap<PileId, Move>(), Offer(view(), aboveTheSix).touches)
        assertEquals(mapOf(heap to play(1)), touching(aboveTheSix, 1).touches)
    }

    @Test
    fun noPileIsTouchedToPlayAPickThatIsNotWhole() = assertEquals(emptyMap<PileId, Move>(), touching(listOf(play(1, 2)), 1).touches)

    @Test
    fun noPileIsTouchedToTakeItWhileCardsArePickedOrWhenAnotherMoveIsMeantAsWell() {
        val take = Move.Take(heap, hand)
        val orPlay = listOf(take, play(1, 2))

        assertEquals(mapOf(heap to take), Offer(view(), listOf(take, play(1, 2, to = other))).touches)
        assertEquals(emptyMap<PileId, Move>(), Offer(view(), orPlay).touches)
        assertEquals(emptyMap<PileId, Move>(), touching(orPlay, 1).touches)
        assertEquals(mapOf(heap to play(1, 2)), touching(orPlay, 1, 2).touches)
        assertEquals(emptyMap<PileId, Move>(), Offer(view(), listOf(take, Move.Flip(heap, laid))).touches)
    }

    @Test
    fun aPileWhoseCardsArePickedIsNotTouchedWhole() {
        assertEquals(emptyMap<PileId, Move>(), Offer(view(), listOf(play(0, from = unseen), Move.Flip(unseen, laid))).touches)
    }

    @Test
    fun theChoiceOfPilesToTurnACardOfIsToldByTheNamesTheTableShows() {
        fun turns(vararg piles: PileId, and: List<Move> = emptyList()) = Offer(view(), piles.map { Move.Flip(it, hand) } + and).turns

        assertEquals(listOf("Heap", "Other"), turns(heap, other))
        assertEquals("a row shows no name", listOf("Heap", null), turns(heap, unseen))
        assertEquals("no choice", emptyList<String?>(), turns(heap))
        assertEquals("not all there is to do", emptyList<String?>(), turns(heap, other, and = listOf(play(1))))
    }

    @Test
    fun turningACardIsAllASeatCanDoOnlyWhenEveryMoveTurnsTheSamePile() {
        val turn = Move.Flip(unseen, laid)

        assertEquals(turn, Offer(view(), listOf(turn)).onlyTurn)
        assertNull(Offer(view(), listOf(turn, Move.Flip(heap, laid))).onlyTurn)
        assertNull(Offer(view(), listOf(turn, play(1))).onlyTurn)
        assertNull(Offer(view(), emptyList()).onlyTurn)
    }

    @Test
    fun aCardPickedIsSwappedForTheOneTouchedNextInWhicheverPileItIs() {
        val swaps = listOf(0, 1).flatMap { held -> listOf(0, 1).map { Move.Swap(hand, held, unseen, it) } }

        val fromHand = touching(swaps, 1)
        val fromTable = touching(swaps, 0, pile = unseen)

        assertTrue(fromHand.canTouch(unseen, 0))
        assertFalse(fromHand.canTouch(unseen, 2))
        assertEquals(Move.Swap(hand, 1, unseen, 0), fromHand.swap(unseen, 0))
        assertEquals(Move.Swap(hand, 1, unseen, 0), fromTable.swap(hand, 1))
        assertEquals(setOf(0), fromHand.touch(hand, 0)?.positions)
        assertNull(fromHand.touch(hand, 1))
        assertNull(Offer(view(), swaps).swap(unseen, 0))
        assertEquals(emptyMap<PileId, Move>(), fromHand.ready)
    }

    private fun bidding(vararg bids: Bid) = Offer(view(), listOf(Move.Say("Liar!")) + bids.map { Move.Say("Bid $it", bid = it) })

    @Test
    fun bidsAreChosenFromInTheOrderTheyComeAndOnlyOtherWordsAreSaidByAButtonEach() {
        val offer = bidding(Bid(2, 5), Bid(2, 6), Bid(3, 2))

        assertEquals(listOf(Move.Say("Liar!")), offer.says)
        assertEquals(listOf(Bid(2, 5), Bid(2, 6), Bid(3, 2)), offer.bids.keys.toList())
        assertEquals(Move.Say("Bid ${Bid(3, 2)}", bid = Bid(3, 2)), offer.bids[Bid(3, 2)])
    }

    @Test
    fun theBidChosenIsTheFirstThereIsUntilAnotherIsChosenAndAgainOnceThatIsNoLongerOne() {
        fun chosen(bid: Bid?, of: List<Bid> = listOf(Bid(2, 5), Bid(2, 6), Bid(3, 2))) = Offer(view(), of.map { Move.Say("Bid", bid = it) }, chosen = bid?.let { Move.Say("Bid", bid = it) }).bid

        assertEquals(listOf(Bid(2, 5), Bid(2, 6), Bid(2, 5)), listOf(null, Bid(2, 6), Bid(4, 4)).map { chosen(it) })
        assertNull(chosen(Bid(2, 6), of = emptyList()))
    }

    @Test
    fun aBidOnAnotherFaceIsOfAsManyDiceOrElseOfTheNearestCountThereIs() {
        val offer = bidding(Bid(2, 5), Bid(2, 6), Bid(3, 2), Bid(3, 5), Bid(4, 2))

        assertEquals(Bid(2, 6), offer.nearest(2, Bid(1, 6)))
        assertEquals("no fewer 2s can be bid", Bid(3, 2), offer.nearest(2, Bid(1, 2)))
        assertEquals("nor any more 5s", Bid(3, 5), offer.nearest(4, Bid(1, 5)))
        assertNull(offer.nearest(2, Bid(1, 4)))
    }

    private val dice = PileId("dice")
    private val rollAgain = Move.Roll(dice, listOf(0, 1, 2))
    private val inPencil = listOf(Move.Score("Ones", 1), Move.Score("Sixes", 12))

    /** Three dice of [faces]. */
    private fun rolled(vararg faces: Int) = TableView(listOf(PileView(dice, "", PileLayout.ROW, faces.map(::Die), kind = PieceKind.DIE)))

    @Test
    fun allTheDiceAreRolledButThosePicked() {
        val view = rolled(6, 1, 6)
        fun rolling(vararg kept: Int) = touching(listOf(rollAgain), *kept, pile = dice, view = view).rolling?.kept

        assertEquals(emptyList<Int>(), rolling())
        assertEquals(listOf(0, 2), rolling(2, 0))
        assertEquals("one touched again is put back", listOf(0), rolling(2, 0, 2))
        assertNull("there are none left to roll", rolling(0, 1, 2))
        assertFalse("none may be kept from a first roll", Offer(view, listOf(Move.Roll(dice))).canTouch(dice, 0))
    }

    @Test
    fun diceKeptStayPickedFromRollToRollEvenBeforeTheyCanBeRolledAgain() {
        val kept = touching(listOf(rollAgain), 0, 2, pile = dice, view = rolled(6, 1, 6)).pick
        fun pickedOf(view: TableView, vararg moves: Move) = Offer(view, moves.toList(), kept, live = emptyList()).pick?.positions

        assertEquals(setOf(0, 2), pickedOf(rolled(6, 4, 6), rollAgain))
        assertEquals("one was rolled after all", setOf(0), pickedOf(rolled(6, 4, 5), rollAgain))
        assertNull("there are no rolls left", pickedOf(rolled(6, 4, 6), inPencil.first()))
    }

    @Test
    fun aDieRolledSinceOthersWerePickedCanJoinThem() {
        val kept = touching(listOf(rollAgain), 0, pile = dice, view = rolled(6, 1, 2)).pick
        val joined = Offer(rolled(6, 6, 3), listOf(rollAgain), kept).touch(dice, 1)

        assertEquals(listOf(0, 1), Offer(rolled(6, 6, 3), listOf(rollAgain), joined).rolling?.kept)
    }

    @Test
    fun aLineIsScoredOnOnlyOnceItHasBeenChosenAndWhileItIsStillWorthThat() {
        fun chosen(score: Move.Score?) = Offer(rolled(6, 1, 6), inPencil, chosen = score).score

        assertEquals(inPencil.associateBy { it.line }, Offer(rolled(6, 1, 6), inPencil).scores)
        assertNull(chosen(null))
        assertEquals(inPencil[1], chosen(inPencil[1]))
        assertNull(chosen(Move.Score("Sixes", 18)))
    }

    @Test
    fun aPileThatCardsCanBePlayedToIsTakenByItsButtonAloneIfItHasOne() {
        val take = Move.Take(heap, hand)
        val named = Offer(view(), aboveTheSix + take)
        assertEquals(listOf(take), named.pressed)
        assertEquals(emptyMap<PileId, Move>(), named.touches)

        val move = Move.Take(laid, heap)
        val unnamed = Offer(view(), listOf(play(1, to = laid), move))
        assertEquals(emptyList<Move>(), unnamed.pressed)
        assertEquals(mapOf(laid to move), unnamed.touches)
    }
}
