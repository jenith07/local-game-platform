package com.sqftware.gamenight.transport.internet

import com.sqftware.gamenight.platform.Connection
import com.sqftware.gamenight.platform.Internet
import com.sqftware.gamenight.platform.OldInviteException
import com.sqftware.gamenight.platform.OpenTable
import com.sqftware.gamenight.platform.PublicAddress
import com.sqftware.gamenight.platform.Sign
import com.sqftware.gamenight.transport.socket.hostOverSocket
import com.sqftware.gamenight.transport.socket.visitOverSocket
import io.ktor.server.routing.Route
import java.io.IOException
import kotlin.time.Duration.Companion.seconds

// One that stays the same, for a router's owner to have it sent on once and for all. Beside the one for guests nearby
private const val PORT = 29453

// Longer than on a local network: a phone on mobile data is at times silent for seconds and has gone nowhere
private val ASK_EVERY = 5.seconds

/**
 * Guests anywhere come straight to the host's [router], and through it to the host, over a line only the invited can use. An
 * invite is a link to the [page] that a guest without the app plays on.
 */
class DirectInternet(private val router: Router, private val port: Int = PORT, private val page: Route.() -> Unit = {}) : Internet {
    override suspend fun <T> open(sign: Sign, address: PublicAddress?, serve: suspend (Connection) -> Unit, whileOpen: suspend (invite: String) -> T): T {
        val secret = Invite.newSecret()
        val way = address?.let { OpenedByHand(it.text) } ?: router

        // Anyone at all can reach a port open to the internet, and the table never hears of those who were not invited
        val serveInvited: suspend (Connection) -> Unit = { line ->
            try {
                line.sealed(secret, End.HOST, serve)
            } catch (stranger: StrangerException) {
                line.close()
            }
        }

        return hostOverSocket(serveInvited, port, ASK_EVERY, page) { opened ->
            if (address != null && opened != port) throw IOException("The port the router was told to send on is taken")

            way.opening(opened) { door -> whileOpen(Invite(door, secret, sign).link) }
        }
    }

    override fun tableAt(typed: String): OpenTable? = Invite.read(typed)?.let { OpenTable(it.code, it.sign, far = true) }

    override suspend fun <T> visit(table: OpenTable, visit: suspend (Connection) -> T): T {
        val invite = Invite.read(table.id) ?: throw IOException("No invite leads to ${table.id}")

        try {
            return visitOverSocket(invite.door.host, invite.door.port, ASK_EVERY) { line -> line.sealed(invite.secret, End.GUEST, visit) }
        } catch (reopened: OtherSecretException) {
            throw OldInviteException()
        }
    }
}
