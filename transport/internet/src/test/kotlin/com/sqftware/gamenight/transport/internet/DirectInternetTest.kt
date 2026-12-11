package com.sqftware.gamenight.transport.internet

import com.sqftware.gamenight.platform.OldInviteException
import com.sqftware.gamenight.platform.PROTOCOL
import com.sqftware.gamenight.platform.Parting
import com.sqftware.gamenight.platform.PublicAddress
import com.sqftware.gamenight.platform.Room
import com.sqftware.gamenight.platform.Sign
import com.sqftware.gamenight.platform.TABLE_WIRE
import com.sqftware.gamenight.platform.hardDeadline
import com.sqftware.gamenight.platform.parted
import com.sqftware.gamenight.platform.place
import com.sqftware.gamenight.platform.visit
import com.sqftware.gamenight.table.Countdown
import com.sqftware.gamenight.transport.socket.UnreachableException
import com.sqftware.gamenight.transport.socket.freePort
import com.sqftware.gamenight.transport.socket.visitOverSocket
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import java.net.URI
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** A host and its guests over real sockets, with a router that leads from this machine to itself. */
class DirectInternetTest {
    @get:Rule
    val deadline = hardDeadline()

    private val router = OpenedByHand("127.0.0.1")
    private val port = freePort()
    private val internet = DirectInternet(router, port)
    private val room = Room(Countdown, host = "Ann")
    private val sign = Sign("Ann", Countdown.name)

    private fun invited(test: suspend CoroutineScope.(invite: String) -> Unit) = runBlocking(Dispatchers.Default) {
        withTimeout(60_000) {
            internet.open(sign, address = null, room::serve) { invite -> test(invite) }
            coroutineContext.cancelChildren()
        }
    }

    @Test
    fun aGuestWithAnInviteIsSeatedAndToldWhenTheTableEnds() = invited { invite ->
        val table = internet.tableAt("Come play! $invite")!!
        assertEquals(sign, table.sign)
        assertTrue(table.far)

        val (bea, visiting) = visit(internet, table, "Bea")
        assertEquals(listOf("Ann", "Bea"), bea.place().players)

        room.close()
        visiting.join()
        assertEquals(Parting.ENDED, bea.parted())
    }

    @Test
    fun oneWhoGotInNoInviteIsShownNothing() = invited { invite ->
        val real = Invite.read(invite)!!
        val forged = internet.tableAt(Invite(real.door, Invite.newSecret(), sign).code)!!

        assertTrue(runCatching { internet.visit(forged) { } }.exceptionOrNull() is OldInviteException)

        val heard = visitOverSocket("127.0.0.1", port) { line ->
            line.send("""{"type":"join","protocol":$PROTOCOL,"wire":$TABLE_WIRE,"name":"Bea"}""")
            line.incoming.toList()
        }
        assertEquals("a hello, and the line is cut", 1, heard.size)
        assertEquals(listOf("Ann"), room.place.first().players)
    }

    @Test
    fun anInviteOpensThePage() = runBlocking(Dispatchers.Default) {
        val withPage = DirectInternet(router, port, page = { get("/") { call.respondText("The page") } })

        withPage.open(sign, address = null, room::serve) { invite -> assertEquals("The page", URI(invite).toURL().readText()) }
    }

    @Test
    fun anInviteToATableOpenedByHandLeadsToTheAddressItsOwnerGave() = runBlocking {
        internet.open(sign, PublicAddress.read("203.0.113.7"), room::serve) { invite -> assertEquals(Door("203.0.113.7", port), Invite.read(invite)!!.door) }
    }

    @Test
    fun onlyAnInviteNamesATable() {
        assertNull(internet.tableAt("192.168.1.23"))
        assertNull(internet.tableAt("Ann's table"))
    }

    @Test
    fun anInviteIsNoGoodOnceItsTableHasClosed() {
        var invite = ""
        invited { invite = it }

        suspend fun failure() = runCatching { internet.visit(internet.tableAt(invite)!!) { } }.exceptionOrNull()

        runBlocking { assertTrue(failure() is UnreachableException) }
        invited { assertTrue("not even at the next one", failure() is OldInviteException) }
    }
}
