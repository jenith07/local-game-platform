package com.sqftware.gamenight.transport.internet

import com.sqftware.gamenight.platform.Connection
import com.sqftware.gamenight.platform.connectedLines
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SealTest {
    private val secret = Invite.newSecret()

    /** A line that keeps what is sent down it, and has what it hears go through [tampered]. */
    private class Tapped(private val line: Connection, private val tampered: (Flow<String>) -> Flow<String> = { it }) : Connection by line {
        val sent = mutableListOf<String>()

        override val incoming get() = tampered(line.incoming)

        override suspend fun send(message: String) {
            sent += message
            line.send(message)
        }
    }

    private suspend fun Connection.hears(count: Int) = incoming.take(count).toList()

    private fun CoroutineScope.hosting(line: Connection, secret: ByteArray = this@SealTest.secret, whileSealed: suspend (Connection) -> Unit) =
        async { runCatching { line.sealed(secret, End.HOST, whileSealed) } }

    @Test
    fun whatIsSaidIsHeardInOrderAtBothEndsAndCannotBeReadBetween() = runTest {
        val (hostEnd, guestEnd) = connectedLines()
        val tapped = Tapped(hostEnd)

        hosting(tapped) { line ->
            line.send("the ace of spades")
            line.send("♠ 🂡")
            assertEquals(listOf("flip"), line.hears(1))
        }
        val heard = guestEnd.sealed(secret, End.GUEST) { line -> line.hears(2).also { line.send("flip") } }

        assertEquals(listOf("the ace of spades", "♠ 🂡"), heard)
        assertFalse(tapped.sent.any { "ace" in it })
        assertEquals("the same thing is never sealed the same", tapped.sent.size, tapped.sent.toSet().size)
    }

    @Test
    fun neitherEndIsFooledByAnotherWithTheWrongSecret() = runTest {
        val (hostEnd, guestEnd) = connectedLines()
        var served = false

        val host = hosting(hostEnd) { served = true }
        val guest = runCatching { guestEnd.sealed(Invite.newSecret(), End.GUEST) { } }

        assertTrue(guest.exceptionOrNull() is OtherSecretException)
        assertTrue(host.await().exceptionOrNull() is StrangerException)
        assertFalse(served)
    }

    @Test
    fun oneWhoSaysNothingOrOnlyRepeatsWhatItHearsIsAStranger() = runTest {
        val (silent) = connectedLines()
        assertEquals("silence shows no other secret", StrangerException::class, hosting(silent) { }.await().exceptionOrNull()!!::class)

        val (hostEnd, mirror) = connectedLines()
        val mirroring = launch { mirror.incoming.collect { mirror.send(it) } }
        assertTrue(hosting(hostEnd) { }.await().exceptionOrNull() is StrangerException)
        mirroring.cancel()
    }

    @Test
    fun aMessagePlayedAgainEndsTheLine() = hears(listOf("flip"), listOf("flip")) { said -> flow { said.collect { emit(it); emit(it) } } }

    @Test
    fun aMessageThatWasChangedEndsTheLine() = hears(emptyList(), listOf("flip", "flop")) { said -> said.map { it.dropLast(8) + "AAAAAAA=" } }

    /** What a host hears of what its guest [says], with everything past the greeting [tampered] with on the way. */
    private fun hears(heard: List<String>, says: List<String>, tampered: (Flow<String>) -> Flow<String>) = runTest {
        val (hostEnd, guestEnd) = connectedLines()
        val got = CompletableDeferred<List<String>>()
        val tapped = Tapped(hostEnd) { said ->
            flow {
                var count = 0
                // The greeting is a hello and a first sealed message
                said.collect { message -> if (count++ < 2) emit(message) else tampered(flow { emit(message) }).collect { emit(it) } }
            }
        }

        hosting(tapped) { line -> got.complete(line.incoming.toList()) }
        launch {
            guestEnd.sealed(secret, End.GUEST) { line ->
                says.forEach { line.send(it) }
                got.await()
            }
        }

        assertEquals(heard, got.await())
    }

    @Test
    fun aLineClosedAtOneEndEndsAtTheOther() = runTest {
        val (hostEnd, guestEnd) = connectedLines()

        hosting(hostEnd) { line ->
            line.send("goodbye")
            line.close()
        }

        assertEquals(listOf("goodbye"), guestEnd.sealed(secret, End.GUEST) { it.incoming.toList() })
    }
}
