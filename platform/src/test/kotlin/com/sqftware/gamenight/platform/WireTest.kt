package com.sqftware.gamenight.platform

import com.sqftware.gamenight.table.Move
import com.sqftware.gamenight.table.Outcome
import com.sqftware.gamenight.table.PieceKind
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.Snapshot
import com.sqftware.gamenight.table.TableView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The messages as they cross a line. A change here is a change every app already out there has to follow. */
class WireTest {
    private val playing = Snapshot(version = 4, TableView(emptyList()), moves = listOf(Move.Say("1"), Move.Say("2")), offeredSince = 3, toAct = setOf(Seat(0)), outcome = null)

    @Test
    fun aGuestIsToldWhereItStandsLikeThis() {
        val seated = FromHost.Seated("War", listOf("Ann", "Bea"), Seat(1), key = "k", match = 3)

        assertEquals("""{"type":"seated","game":"War","players":["Ann","Bea"],"seat":1,"key":"k","match":3}""", seated.written())
        assertEquals(seated, readFromHost(seated.written()))
    }

    @Test
    fun aGuestIsToldWhoIsAwayAndHowToPlayLikeThis() {
        val guide = Guide(listOf("Win."), listOf(HouseRule.Switch("Jokers", on = false), HouseRule.Pick("Rounds", "All")))
        val seated = FromHost.Seated("War", listOf("Ann", "Bea"), Seat(0), key = "k", match = 3, away = setOf(Seat(1)), guide)

        assertEquals(
            """{"type":"seated","game":"War","players":["Ann","Bea"],"seat":0,"key":"k","match":3,"away":[1],"guide":{"howToPlay":["Win."],""" +
                """"rules":[{"type":"switch","label":"Jokers","on":false},{"type":"pick","label":"Rounds","choice":"All"}]}}""",
            seated.written(),
        )
        assertEquals(seated, readFromHost(seated.written()))
    }

    @Test
    fun aGuestIsToldHowTheNightStandsLikeThis() {
        val seated = FromHost.Seated("War", listOf("Ann", "Bea"), Seat(1), key = "k", match = null, standings = listOf(Standing("Ann", Tally(played = 2, won = 1, lost = 1))))

        assertEquals(
            """{"type":"seated","game":"War","players":["Ann","Bea"],"seat":1,"key":"k","match":null,"standings":[{"player":"Ann","tally":{"played":2,"won":1,"lost":1}}]}""",
            seated.written(),
        )
        assertEquals(seated, readFromHost(seated.written()))
    }

    @Test
    fun aGuestIsToldHowTheTableLooksLikeThis() {
        val seated = FromHost.Seated("War", listOf("Ann", "Bea"), Seat(1), key = "k", match = null, look = mapOf("felt" to "BLUE"))

        assertEquals("""{"type":"seated","game":"War","players":["Ann","Bea"],"seat":1,"key":"k","match":null,"look":{"felt":"BLUE"}}""", seated.written())
        assertEquals(seated, readFromHost(seated.written()))
    }

    @Test
    fun aVoteIsTakenLikeThis() {
        val seated = FromHost.Seated("War", listOf("Ann", "Bea"), Seat(1), key = "k", match = null, ballot = listOf(Candidate("War"), Candidate("Yahtzee", setOf(Seat(0), Seat(1)), PieceKind.DIE)))

        assertEquals("""{"type":"seated","game":"War","players":["Ann","Bea"],"seat":1,"key":"k","match":null,"ballot":[{"game":"War"},{"game":"Yahtzee","votes":[0,1],"medium":"DIE"}]}""", seated.written())
        assertEquals(seated, readFromHost(seated.written()))
        assertEquals("""{"type":"vote","game":"Golf","isFor":true}""", FromGuest.Vote("Golf", isFor = true).written())
    }

    @Test
    fun aSnapshotCrossesWithEverythingItHolds() {
        val over = playing.copy(moves = emptyList(), toAct = emptySet(), outcome = Outcome(listOf(setOf(Seat(1)), setOf(Seat(0), Seat(2)))))

        assertEquals(
            """{"type":"showing","match":2,"version":4,"offeredSince":3,"toAct":[0],"places":null,"view":{"piles":[]},"moves":[{"type":"say","word":"1"},{"type":"say","word":"2"}]}""",
            playing.showing(match = 2).written(),
        )
        for (snapshot in listOf(playing, over)) {
            assertEquals(snapshot, (readFromHost(snapshot.showing(match = 2).written()) as FromHost.Showing).snapshot())
        }
    }

    @Test
    fun aGuestAsksAndPlaysLikeThis() {
        assertEquals("""{"type":"join","protocol":2,"wire":39,"name":"Bea"}""", FromGuest.Join(PROTOCOL, TABLE_WIRE, "Bea").written())
        assertEquals("""{"type":"play","match":2,"seen":4,"move":{"type":"say","word":"1"}}""", FromGuest.Play(match = 2, seen = 4, Move.Say("1")).written())
    }

    @Test
    fun aRaceIsTimedLikeThis() {
        val snapshot = playing.copy(promptedSince = listOf(2, null))
        val showing = snapshot.showing(match = 2)
        val call = FromHost.Call(match = 2, call = 7, Moment(since = 2, after = 250))

        assertEquals(
            """{"type":"showing","match":2,"version":4,"offeredSince":3,"toAct":[0],"places":null,"view":{"piles":[]},"moves":[{"type":"say","word":"1"},{"type":"say","word":"2"}],"promptedSince":[2,null]}""",
            showing.written(),
        )
        assertEquals(showing, readFromHost(showing.written()))
        assertEquals(
            """{"type":"play","match":2,"seen":4,"move":{"type":"say","word":"1"},"after":240}""",
            FromGuest.Play(match = 2, seen = 4, Move.Say("1"), after = 240).written(),
        )
        assertEquals("""{"type":"call","match":2,"call":7,"upTo":{"since":2,"after":250}}""", call.written())
        assertEquals(FromGuest.Heard(call = 7), readFromGuest("""{"type":"heard","call":7}"""))
    }

    @Test
    fun aMessageFromALaterVersionIsReadForWhatThisOneKnows() {
        assertEquals(FromHost.Parted(Parting.ENDED), readFromHost("""{"type":"parted","why":"ENDED","until":"tomorrow"}"""))
    }

    @Test
    fun whatIsNotAMessageIsNothing() {
        assertNull(readFromGuest("hello"))
        assertNull(readFromGuest("""{"type":"shuffle"}"""))
        assertNull(readFromHost("""{"type":"parted","why":"BORED"}"""))
    }
}
