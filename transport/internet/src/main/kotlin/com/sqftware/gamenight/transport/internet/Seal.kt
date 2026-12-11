package com.sqftware.gamenight.transport.internet

import com.sqftware.gamenight.platform.Connection
import java.io.IOException
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

private const val HELLO_BYTES = 32
private const val TAG_BITS = 128
private val HELLO_WITHIN = 5.seconds

internal enum class End { HOST, GUEST }

/** Whoever is at the other end of a line has not shown that it knows the secret that this end does. */
internal open class StrangerException : IOException("The other end does not know the secret")

/** The other end seals what it says, but by another secret. */
internal class OtherSecretException : StrangerException()

internal fun randomBytes(count: Int) = ByteArray(count).also(SecureRandom()::nextBytes)

/**
 * Runs [whileSealed] with this line sealed: once each end has shown that it knows [secret], nobody between them can read
 * what crosses it, change it or play it again. Fails with a [StrangerException] if the other end does not show that.
 *
 * Each end says hello with random bytes, so that every line has keys of its own, one for each direction.
 */
internal suspend fun <T> Connection.sealed(secret: ByteArray, end: End, whileSealed: suspend (Connection) -> T): T = coroutineScope {
    val inbox = incoming.buffer(Channel.RENDEZVOUS).produceIn(this)

    try {
        val line = withTimeoutOrNull(HELLO_WITHIN) { greet(inbox, secret, end) } ?: throw StrangerException()

        whileSealed(line)
    } finally {
        inbox.cancel()
    }
}

private suspend fun Connection.greet(inbox: ReceiveChannel<String>, secret: ByteArray, end: End): SealedLine? {
    val mine = randomBytes(HELLO_BYTES)
    send(mine.written())
    val theirs = inbox.receiveCatching().getOrNull()?.readBytes()?.takeIf { it.size == HELLO_BYTES } ?: return null

    val hellos = if (end == End.HOST) mine + theirs else theirs + mine
    val other = End.entries.single { it != end }
    val opening = Seal(secret, other, hellos)
    val line = SealedLine(this, inbox, Seal(secret, end, hellos), opening)

    // Only the secret makes the keys, so a first message that can be opened shows its sender knows it
    line.send("")

    val first = inbox.receiveCatching().getOrNull() ?: return null

    return if (opening.open(first) == "") line else throw OtherSecretException()
}

/** Seals what [sender] says, or opens it at the other end. */
private class Seal(secret: ByteArray, sender: End, hellos: ByteArray) {
    private val key = SecretKeySpec(Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(secret, algorithm))
        update(sender.name.toByteArray())
        doFinal(hellos)
    }, "AES")

    // Of the last message sealed or opened. A send given up part way skips one, so the numbers rise but need not be in a row
    private var number = 0L

    private fun cipher(mode: Int, number: Long) = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, key, GCMParameterSpec(TAG_BITS, ByteBuffer.allocate(12).putLong(4, number).array()))
    }

    fun seal(message: String): String {
        number++

        return (ByteBuffer.allocate(8).putLong(number).array() + cipher(Cipher.ENCRYPT_MODE, number).doFinal(message.toByteArray())).written()
    }

    /** What was sealed, or null if that was not by the other end, or was heard before. */
    fun open(sealed: String): String? {
        val bytes = sealed.readBytes()?.takeIf { it.size > 8 } ?: return null
        val sent = ByteBuffer.wrap(bytes).getLong()

        return try {
            if (sent > number) String(cipher(Cipher.DECRYPT_MODE, sent).doFinal(bytes, 8, bytes.size - 8)).also { number = sent } else null
        } catch (forged: GeneralSecurityException) {
            null
        }
    }
}

private class SealedLine(private val line: Connection, private val inbox: ReceiveChannel<String>, private val mine: Seal, private val theirs: Seal) : Connection {
    // Messages must go out in the order they were numbered
    private val sending = Mutex()

    override val incoming: Flow<String> = flow {
        while (true) emit(inbox.receiveCatching().getOrNull()?.let(theirs::open) ?: break)
    }

    override suspend fun send(message: String) = sending.withLock { line.send(mine.seal(message)) }

    override suspend fun close() = line.close()
}

private fun ByteArray.written(): String = Base64.getEncoder().encodeToString(this)

private fun String.readBytes(): ByteArray? = try {
    Base64.getDecoder().decode(this)
} catch (notBase64: IllegalArgumentException) {
    null
}
