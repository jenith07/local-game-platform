package com.sqftware.gamenight.table

import com.sqftware.gamenight.cards.cards
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** Moves and views as they cross a line. A change here is a change every app already out there has to follow. */
class TableWireTest {
    private fun written(piece: Piece) = Json.encodeToString(Piece.serializer(), piece)

    @Test
    fun eachKindOfMoveIsWrittenLikeThis() {
        val hand = PileId("hand", Seat(1))
        val pile = PileId("pile")
        val moves = mapOf(
            Move.Flip(PileId("deck", Seat(1)), pile) to """{"type":"flip","from":{"name":"deck","seat":1},"to":{"name":"pile"}}""",
            Move.Flip(pile, hand, "Lay face down") to """{"type":"flip","from":{"name":"pile"},"to":{"name":"hand","seat":1},"word":"Lay face down"}""",
            Move.Play(hand, listOf(0, 2), pile) to """{"type":"play","from":{"name":"hand","seat":1},"positions":[0,2],"to":{"name":"pile"}}""",
            Move.Play(hand, listOf(0, 1), pile, most = 1, word = "Play as 8s") to
                """{"type":"play","from":{"name":"hand","seat":1},"positions":[0,1],"to":{"name":"pile"},"most":1,"word":"Play as 8s"}""",
            Move.Take(pile, hand) to """{"type":"take","from":{"name":"pile"},"to":{"name":"hand","seat":1}}""",
            Move.Take(pile, hand, "Slap") to """{"type":"take","from":{"name":"pile"},"to":{"name":"hand","seat":1},"word":"Slap"}""",
            Move.Swap(hand, 2, pile, 0) to """{"type":"swap","from":{"name":"hand","seat":1},"position":2,"with":{"name":"pile"},"other":0}""",
            Move.Say("Pass") to """{"type":"say","word":"Pass"}""",
            Move.Say("Collect", listOf(pile)) to """{"type":"say","word":"Collect","at":[{"name":"pile"}]}""",
            Move.Say("Bid four 5s", bid = Bid(4, 5)) to """{"type":"say","word":"Bid four 5s","bid":{"count":4,"face":5}}""",
            Move.Say("Bid 3 hearts", bid = Bid(3, suit = Suit.HEARTS)) to """{"type":"say","word":"Bid 3 hearts","bid":{"count":3,"suit":"HEARTS"}}""",
            Move.Say("Bid 3 no trump", bid = Bid(3)) to """{"type":"say","word":"Bid 3 no trump","bid":{"count":3}}""",
            Move.Say("Red", color = CardColor.RED) to """{"type":"say","word":"Red","color":"RED"}""",
            Move.Roll(PileId("dice")) to """{"type":"roll","pile":{"name":"dice"}}""",
            Move.Roll(PileId("dice"), listOf(0, 3)) to """{"type":"roll","pile":{"name":"dice"},"kept":[0,3]}""",
            Move.Point(Seat(1)) to """{"type":"point","seat":1}""",
            Move.Write("Guess", 2, 5) to """{"type":"write","word":"Guess","least":2,"most":5}""",
            Move.Write("Guess", 2, 5, spaced = true, text = "A B") to """{"type":"write","word":"Guess","least":2,"most":5,"spaced":true,"text":"A B"}""",
            Move.Write("Guess", 1, 1, blanks = "B_N") to """{"type":"write","word":"Guess","least":1,"most":1,"blanks":"B_N"}""",
            Move.Score("Full house", 25) to """{"type":"score","line":"Full house","points":25}""",
        )

        for ((move, written) in moves) {
            assertEquals(written, Json.encodeToString(Move.serializer(), move))
            assertEquals(move, Json.decodeFromString(Move.serializer(), written))
        }
    }

    @Test
    fun aPlayThatNamesItsCardsInAnotherOrderOrTwiceIsNoMove() {
        val hand = PileId("hand", Seat(1))
        val pile = PileId("pile")

        assertThrows(IllegalArgumentException::class.java) { Move.Play(hand, listOf(2, 0), pile) }
        assertThrows(IllegalArgumentException::class.java) { Move.Play(hand, listOf(1, 1), pile) }
        assertThrows(IllegalArgumentException::class.java) { Move.Roll(pile, listOf(2, 0)) }
        assertThrows(IllegalArgumentException::class.java) {
            Json.decodeFromString(Move.serializer(), """{"type":"play","from":{"name":"hand","seat":1},"positions":[2,0],"to":{"name":"pile"}}""")
        }
    }

    @Test
    fun eachWayAPileLiesIsWrittenLikeThis() {
        val written = PileLayout.entries.map { Json.encodeToString(PileView.serializer(), PileView(PileId("pile"), "Pile", it, emptyList())) }

        assertEquals(listOf("STACK", "HEAP", "LOOSE", "ROW", "SPREAD", "CHAIN", "COLUMN", "ASIDE").map { """{"id":{"name":"pile"},"label":"Pile","layout":"$it","pieces":[]}""" }, written)
    }

    @Test
    fun whereAPileLiesIsWrittenLikeThisAndOnlyWhereItIsNotAtItsSeat() {
        val places = mapOf(
            PilePlace.AtSeat to "",
            PilePlace.InMiddle to ""","place":{"type":"middle"}""",
            PilePlace.Owned(Seat(1)) to ""","place":{"type":"owned","seat":1}""",
            PilePlace.Over(PileId("down", Seat(1))) to ""","place":{"type":"over","pile":{"name":"down","seat":1}}""",
            PilePlace.Cell(3, 1) to ""","place":{"type":"cell","column":3,"row":1}""",
            PilePlace.Cell(0, 0, Shade.LIGHT) to ""","place":{"type":"cell","column":0,"row":0,"shade":"LIGHT"}""",
            PilePlace.Cell(0, 0, Shade.DARK) to ""","place":{"type":"cell","column":0,"row":0,"shade":"DARK"}""",
        ) + listOf("UP", "UP_RIGHT", "RIGHT", "DOWN_RIGHT", "DOWN", "DOWN_LEFT", "LEFT", "UP_LEFT").zip(Direction.entries) { written, direction ->
            PilePlace.Around(PileId("deck"), direction) to ""","place":{"type":"around","pile":{"name":"deck"},"direction":"$written"}"""
        }

        for ((place, written) in places) {
            val pile = PileView(PileId("up", Seat(1)), "Up", PileLayout.ROW, emptyList(), place)
            val whole = """{"id":{"name":"up","seat":1},"label":"Up","layout":"ROW","pieces":[]$written}"""

            assertEquals(whole, Json.encodeToString(PileView.serializer(), pile))
            assertEquals(pile, Json.decodeFromString(PileView.serializer(), whole))
        }
    }

    @Test
    fun theGapsInAPileAreWrittenLikeThis() {
        val pile = PileView(PileId("up"), "Up", PileLayout.ROW, listOf(null), gaps = setOf(0, 2))
        val written = """{"id":{"name":"up"},"label":"Up","layout":"ROW","pieces":[null],"gaps":[0,2]}"""

        assertEquals(written, Json.encodeToString(PileView.serializer(), pile))
        assertEquals(pile, Json.decodeFromString(PileView.serializer(), written))
    }

    @Test
    fun theChipsOnAPileAreWrittenLikeThis() {
        val pile = PileView(PileId("hand"), "Hand", PileLayout.ROW, emptyList(), chips = listOf(25, 5))
        val written = """{"id":{"name":"hand"},"label":"Hand","layout":"ROW","pieces":[],"chips":[25,5]}"""

        assertEquals(written, Json.encodeToString(PileView.serializer(), pile))
        assertEquals(pile, Json.decodeFromString(PileView.serializer(), written))
    }

    @Test
    fun whatAPileShowsOnlyToOneWhoPeeksIsWrittenLikeThis() {
        val pile = PileView(PileId("hand", Seat(1)), "", PileLayout.SPREAD, listOf(null), secret = listOf(PrintedCard(Print.DUKE)))
        val written = """{"id":{"name":"hand","seat":1},"label":"","layout":"SPREAD","pieces":[null],"secret":[{"type":"print","print":"DUKE"}]}"""

        assertEquals(written, Json.encodeToString(PileView.serializer(), pile))
        assertEquals(pile, Json.decodeFromString(PileView.serializer(), written))
    }

    @Test
    fun aPileOfCoinsIsWrittenLikeThis() {
        val pile = PileView(PileId("purse"), "", PileLayout.LOOSE, listOf(Coin), kind = PieceKind.COIN)

        assertEquals("""{"id":{"name":"purse"},"label":"","layout":"LOOSE","pieces":[{"type":"coin"}],"kind":"COIN"}""", Json.encodeToString(PileView.serializer(), pile))
    }

    @Test
    fun aPileOfDiceIsWrittenLikeThis() {
        val pile = PileView(PileId("dice"), "Dice", PileLayout.ROW, listOf(Die(6), null), kind = PieceKind.DIE, faded = setOf(0), rolls = listOf(3, 1))
        val written = """{"id":{"name":"dice"},"label":"Dice","layout":"ROW","pieces":[{"type":"die","face":6},null],"kind":"DIE","faded":[0],"rolls":[3,1]}"""

        assertEquals(written, Json.encodeToString(PileView.serializer(), pile))
        assertEquals(pile, Json.decodeFromString(PileView.serializer(), written))
        assertThrows(IllegalArgumentException::class.java) { Json.decodeFromString(PileView.serializer(), written.replace("6", "7")) }
    }

    @Test
    fun aPileOfDominoesIsWrittenLikeThis() {
        val pile = PileView(PileId("left"), "", PileLayout.CHAIN, listOf(Domino(6, 4), null), kind = PieceKind.DOMINO)
        val written = """{"id":{"name":"left"},"label":"","layout":"CHAIN","pieces":[{"type":"domino","first":6,"second":4},null],"kind":"DOMINO"}"""

        assertEquals(written, Json.encodeToString(PileView.serializer(), pile))
        assertEquals(pile, Json.decodeFromString(PileView.serializer(), written))
        assertThrows(IllegalArgumentException::class.java) { Json.decodeFromString(PileView.serializer(), written.replace("6", "13")) }
    }

    @Test
    fun aPileToLookAtIsWrittenLikeThis() {
        val written = Glow.entries.map { Json.encodeToString(PileView.serializer(), PileView(PileId("a1"), "", PileLayout.STACK, emptyList(), glow = mapOf(0 to it))) }

        assertEquals(listOf("MOVED", "THREATENED", "WON").map { """{"id":{"name":"a1"},"label":"","layout":"STACK","pieces":[],"glow":{"0":"$it"}}""" }, written)
    }

    @Test
    fun aPileOfCarvedPiecesInALargeCellIsWrittenLikeThis() {
        val pile = PileView(PileId("a1"), "", PileLayout.STACK, listOf(Mark(Sign.X), Chessman(ChessRole.KNIGHT, PieceColor.WHITE)), PilePlace.Cell(0, 3, Shade.FELT, columns = 3, rows = 2, part = 4), kind = PieceKind.MARK)
        val written = """{"id":{"name":"a1"},"label":"","layout":"STACK","pieces":[{"type":"mark","sign":"X"},{"type":"chessman","role":"KNIGHT","color":"WHITE"}],""" +
            """"place":{"type":"cell","column":0,"row":3,"shade":"FELT","columns":3,"rows":2,"part":4},"kind":"MARK"}"""

        assertEquals(written, Json.encodeToString(PileView.serializer(), pile))
        assertEquals(pile, Json.decodeFromString(PileView.serializer(), written))
    }

    @Test
    fun aPileOfCheckersIsWrittenLikeThis() {
        val pile = PileView(PileId("bar"), "Bar", PileLayout.COLUMN, PieceColor.entries.map { Checker(it) } + Checker(PieceColor.RED, crowned = true) + Checker(PieceColor.WHITE, under = PieceColor.BLACK), kind = PieceKind.CHECKER)
        val written = """{"id":{"name":"bar"},"label":"Bar","layout":"COLUMN","pieces":[{"type":"checker","color":"WHITE"},{"type":"checker","color":"BLACK"},{"type":"checker","color":"RED"},{"type":"checker","color":"YELLOW"},""" +
            """{"type":"checker","color":"RED","crowned":true},{"type":"checker","color":"WHITE","under":"BLACK"}],"kind":"CHECKER"}"""

        assertEquals(written, Json.encodeToString(PileView.serializer(), pile))
        assertEquals(pile, Json.decodeFromString(PileView.serializer(), written))
    }

    @Test
    fun aTowerOfBlocksIsWrittenLikeThis() {
        val pile = PileView(PileId("c4"), "c4", PileLayout.STACK, listOf(Block(PieceColor.WHITE), Block(PieceColor.BLACK)), PilePlace.Cell(2, 4, Shade.SHEET), kind = PieceKind.BLOCK)
        val written = """{"id":{"name":"c4"},"label":"c4","layout":"STACK","pieces":[{"type":"block","color":"WHITE"},{"type":"block","color":"BLACK"}],"place":{"type":"cell","column":2,"row":4,"shade":"SHEET"},"kind":"BLOCK"}"""

        assertEquals(written, Json.encodeToString(PileView.serializer(), pile))
        assertEquals(pile, Json.decodeFromString(PileView.serializer(), written))
    }

    @Test
    fun aHeapOfOrbsInAPitIsWrittenLikeThis() {
        val pile = PileView(PileId("Pit 1", Seat(0)), "Pit 1", PileLayout.HEAP, listOf(Orb(Dye.RED), null), PilePlace.Cell(0, 1, Shade.PIT), kind = PieceKind.GEM)
        val written = """{"id":{"name":"Pit 1","seat":0},"label":"Pit 1","layout":"HEAP","pieces":[{"type":"orb","color":"RED"},null],"place":{"type":"cell","column":0,"row":1,"shade":"PIT"},"kind":"GEM"}"""

        assertEquals(written, Json.encodeToString(PileView.serializer(), pile))
        assertEquals(pile, Json.decodeFromString(PileView.serializer(), written))
    }

    @Test
    fun aFlapIsWrittenLikeThis() {
        val pile = PileView(PileId("tile7"), "Tile 7", PileLayout.STACK, listOf(Flap(7, isUp = false)), PilePlace.Cell(6, 0), kind = PieceKind.FLAP)
        val written = """{"id":{"name":"tile7"},"label":"Tile 7","layout":"STACK","pieces":[{"type":"flap","number":7,"isUp":false}],"place":{"type":"cell","column":6,"row":0},"kind":"FLAP"}"""

        assertEquals(written, Json.encodeToString(PileView.serializer(), pile))
        assertEquals(pile, Json.decodeFromString(PileView.serializer(), written))
    }

    @Test
    fun whatIsOnPaperIsWrittenLikeThis() = assertEquals(
        listOf("""{"type":"gallows","strokes":4}""", """{"type":"written","text":"B_N"}""", """{"type":"written","text":"E","isCrossed":true}"""),
        listOf(Gallows(4), Written("B_N"), Written("E", isCrossed = true)).map(::written),
    )

    @Test
    fun aLetterDieIsWrittenLikeThis() = assertEquals("""{"type":"letterDie","letters":"QU","turns":3}""", written(LetterDie("QU", turns = 3)))

    @Test
    fun aPegIsWrittenLikeThis() = assertEquals("""{"type":"peg","track":1,"hole":-1}""", written(Peg(track = 1, hole = -1)))

    @Test
    fun aPortraitIsWrittenLikeThis() {
        val pile = PileView(PileId("ANNE", Seat(0)), "Anne", PileLayout.STACK, listOf(Portrait(Person.ANNE), Portrait(Person.TOM, Frame.BLUE, isUp = false)), PilePlace.Cell(3, 0, Shade.RED_TRAY), kind = PieceKind.PORTRAIT)
        val written = """{"id":{"name":"ANNE","seat":0},"label":"Anne","layout":"STACK","pieces":[{"type":"portrait","person":"ANNE"},{"type":"portrait","person":"TOM","frame":"BLUE","isUp":false}],""" +
            """"place":{"type":"cell","column":3,"row":0,"shade":"RED_TRAY"},"kind":"PORTRAIT"}"""

        assertEquals(written, Json.encodeToString(PileView.serializer(), pile))
        assertEquals(pile, Json.decodeFromString(PileView.serializer(), written))
    }

    @Test
    fun aPrintedCardIsWrittenLikeThis() {
        val written = listOf(
            Headshot(15, "Spy", "Always Lies", traits = "Female") to """{"type":"headshot","picture":15,"name":"Spy","aside":"Always Lies","traits":"Female"}""",
            Phrase("male", lead = "Are you") to """{"type":"phrase","words":"male","lead":"Are you"}""",
            PictureCard(11, "Wrench") to """{"type":"pictureCard","picture":11,"name":"Wrench"}""",
            Token(11, "Wrench") to """{"type":"token","picture":11,"name":"Wrench"}""",
        )

        for ((piece, text) in written) {
            assertEquals(text, Json.encodeToString(Piece.serializer(), piece))
            assertEquals(piece, Json.decodeFromString(Piece.serializer(), text))
        }
    }

    @Test
    fun aPigIsWrittenLikeThis() {
        val pile = PileView(PileId("dice"), "", PileLayout.ROW, listOf(Pig(PigPose.SNOUTER), Pig(PigPose.JOWLER, isTurned = true, isTouching = true)), kind = PieceKind.PIG)
        val written = """{"id":{"name":"dice"},"label":"","layout":"ROW","pieces":[{"type":"pig","pose":"SNOUTER"},{"type":"pig","pose":"JOWLER","isTurned":true,"isTouching":true}],"kind":"PIG"}"""

        assertEquals(written, Json.encodeToString(PileView.serializer(), pile))
        assertEquals(pile, Json.decodeFromString(PileView.serializer(), written))
    }

    @Test
    fun anOddDieIsWrittenLikeThis() {
        val dice = listOf(OddDie(DieShape.TWENTY, Dye.RED), OddDie(DieShape.CUBE, Dye.WHITE, "K", Dye.RED))
        val pile = PileView(PileId("hand"), "", PileLayout.SPREAD, dice, kind = PieceKind.DIE, counts = listOf(1, 2))
        val written = """{"id":{"name":"hand"},"label":"","layout":"SPREAD","pieces":[{"type":"oddDie","shape":"TWENTY","color":"RED"},{"type":"oddDie","shape":"CUBE","color":"WHITE","face":"K","ink":"RED"}],"kind":"DIE","counts":[1,2]}"""

        assertEquals(written, Json.encodeToString(PileView.serializer(), pile))
        assertEquals(pile, Json.decodeFromString(PileView.serializer(), written))

        for (face in listOf("x", "7")) {
            assertThrows(IllegalArgumentException::class.java) { OddDie(DieShape.SMALL, Dye.RED, face) }
        }
    }

    @Test
    fun whatAPileComesToIsWrittenLikeThis() {
        val pile = PileView(PileId("dice"), "", PileLayout.ROW, emptyList(), tally = "+17")
        val written = """{"id":{"name":"dice"},"label":"","layout":"ROW","pieces":[],"tally":"+17"}"""

        assertEquals(written, Json.encodeToString(PileView.serializer(), pile))
        assertEquals(pile, Json.decodeFromString(PileView.serializer(), written))
    }

    @Test
    fun whatIsHeardWithANoticeIsWrittenLikeThis() {
        for ((sound, written) in Sound.entries.zip(listOf("KNOCK", "BUST", "CHEER", "TIME_UP"), ::Pair)) {
            val notice = Notice("knocks", Seat(1), sound)

            assertEquals("""{"text":"knocks","seat":1,"sound":"$written"}""", Json.encodeToString(Notice.serializer(), notice))
            assertEquals(notice, Json.decodeFromString(Notice.serializer(), """{"text":"knocks","seat":1,"sound":"$written"}"""))
        }
    }

    /** A screen draws the face that is bid on, so one it could not draw must not reach it. */
    @Test
    fun aBidOnAFaceNoDieHasIsNotRead() {
        assertThrows(IllegalArgumentException::class.java) { Json.decodeFromString(Move.serializer(), """{"type":"say","word":"Bid","bid":{"count":4,"face":7}}""") }
    }

    @Test
    fun whatATableKeepsIsWrittenLikeThisAndOnlyWhereItKeepsAnything() {
        val facts = listOf(Fact("Trump", "♠"), Fact("Score", "45", setOf(Seat(0), Seat(2))), Fact("Dealer", seats = setOf(Seat(1))), Fact("Unmatched", "8", setOf(Seat(0)), isSecret = true))
        val written = """{"piles":[],"facts":[{"label":"Trump","value":"♠"},{"label":"Score","value":"45","seats":[0,2]},{"label":"Dealer","seats":[1]},{"label":"Unmatched","value":"8","seats":[0],"isSecret":true}]}"""

        assertEquals(written, Json.encodeToString(TableView.serializer(), TableView(emptyList(), facts = facts)))
        assertEquals(TableView(emptyList(), facts = facts), Json.decodeFromString(TableView.serializer(), written))
        assertEquals("""{"piles":[]}""", Json.encodeToString(TableView.serializer(), TableView(emptyList())))
    }

    @Test
    fun partnersTheScoresKeptOnCardsAndHowAHandIsSortedAreWrittenLikeThis() {
        val view = TableView(emptyList(), partners = setOf(Seat(2)), scores = listOf(SideScore(setOf(Seat(0), Seat(2)), 4)), acesLow = true, bySuit = true)
        val written = """{"piles":[],"partners":[2],"scores":[{"side":[0,2],"points":4}],"acesLow":true,"bySuit":true}"""

        assertEquals(written, Json.encodeToString(TableView.serializer(), view))
        assertEquals(view, Json.decodeFromString(TableView.serializer(), written))
    }

    @Test
    fun aSheetOfScoresIsWrittenLikeThis() {
        val view = TableView(emptyList(), sheet = Sheet(listOf(SheetLine("Sixes", listOf("18", "")), SheetLine("Total", listOf("18", "0"), sum = true))))
        val written = """{"piles":[],"sheet":{"lines":[{"label":"Sixes","marks":["18",""]},{"label":"Total","marks":["18","0"],"sum":true}]}}"""

        assertEquals(written, Json.encodeToString(TableView.serializer(), view))
        assertEquals(view, Json.decodeFromString(TableView.serializer(), written))
    }

    @Test
    fun aPrintedBoardAndANotebookAreWrittenLikeThis() {
        val view = TableView(emptyList(), board = PrintedBoard.MANSION, notebook = Sheet(listOf(SheetLine("Rope", listOf("", "✓")))))
        val written = """{"piles":[],"board":"MANSION","notebook":{"lines":[{"label":"Rope","marks":["","✓"]}]}}"""

        assertEquals(written, Json.encodeToString(TableView.serializer(), view))
        assertEquals(view, Json.decodeFromString(TableView.serializer(), written))
    }

    @Test
    fun aRollMayKeepAnyOfTheDiceItIsOfferedWith() {
        val offered = Move.Roll(PileId("dice"), listOf(0, 1, 2))

        assertEquals(listOf(true, true, false), listOf(listOf(), listOf(0, 2), listOf(0, 3)).map { offered.covers(Move.Roll(PileId("dice"), it)) })
    }

    @Test
    fun aGameWithNoChoicesIsWrittenLikeThis() {
        val view = TableView(emptyList(), hasChoices = false)
        val written = """{"piles":[],"hasChoices":false}"""

        assertEquals(written, Json.encodeToString(TableView.serializer(), view))
        assertEquals(view, Json.decodeFromString(TableView.serializer(), written))
    }

    @Test
    fun aDeckIsWrittenLikeThis() {
        val view = TableView(emptyList(), deck = Deck.OVAL)
        val written = """{"piles":[],"deck":"OVAL"}"""

        assertEquals(written, Json.encodeToString(TableView.serializer(), view))
        assertEquals(view, Json.decodeFromString(TableView.serializer(), written))
    }

    @Test
    fun eachRankIsWrittenLikeThisAndAJokerWithTheSuitThatSaysWhichItIs() {
        val ranks = listOf("TWO", "THREE", "FOUR", "FIVE", "SIX", "SEVEN", "EIGHT", "NINE", "TEN", "JACK", "QUEEN", "KING", "ACE", "JOKER")

        assertEquals(ranks, Rank.entries.map { it.name })
        assertEquals(listOf("HEARTS", "SPADES").map { """{"type":"card","rank":"JOKER","suit":"$it"}""" }, cards("*H *S").map(::written))
    }

    @Test
    fun aColorCardIsWrittenLikeThis() {
        val cards = mapOf(
            ColorCard(CardSign.NUMBER, 7, CardColor.RED) to """{"type":"colorcard","sign":"NUMBER","number":7,"color":"RED"}""",
            ColorCard(CardSign.SKIP, color = CardColor.BLUE) to """{"type":"colorcard","sign":"SKIP","color":"BLUE"}""",
            ColorCard(CardSign.WILD) to """{"type":"colorcard","sign":"WILD"}""",
        )

        for ((card, written) in cards) {
            assertEquals(written, written(card))
            assertEquals(card, Json.decodeFromString(Piece.serializer(), written))
        }
        assertThrows(IllegalArgumentException::class.java) { Json.decodeFromString(Piece.serializer(), """{"type":"colorcard","sign":"NUMBER","number":700}""") }
    }

    @Test
    fun aDeedIsWrittenLikeThis() {
        val written = """{"type":"deed","property":"ST_JAMES"}"""

        assertEquals(written, written(Deed(Property.ST_JAMES)))
        assertEquals(Deed(Property.ST_JAMES), Json.decodeFromString(Piece.serializer(), written))
    }

    @Test
    fun aViewCrossesWithItsHiddenCardsStillHidden() {
        val view = TableView(
            listOf(
                PileView(PileId("hand", Seat(0)), "Hand", PileLayout.ROW, cards("7H KS")),
                PileView(PileId("deck"), "Deck", PileLayout.STACK, listOf(null, null)),
            ),
            Notice("wins the round", Seat(1)),
        )

        val written = Json.encodeToString(TableView.serializer(), view)

        assertEquals(
            """{"piles":[{"id":{"name":"hand","seat":0},"label":"Hand","layout":"ROW","pieces":[{"type":"card","rank":"SEVEN","suit":"HEARTS"},""" +
                """{"type":"card","rank":"KING","suit":"SPADES"}]},{"id":{"name":"deck"},"label":"Deck","layout":"STACK","pieces":[null,null]}],""" +
                """"notice":{"text":"wins the round","seat":1}}""",
            written,
        )
        assertEquals(view, Json.decodeFromString(TableView.serializer(), written))
    }
}
