package com.sqftware.gamenight.platform

import java.io.IOException
import java.net.InetAddress

private val IPV4 = Regex("""([0-9]{1,3})\.([0-9]{1,3})\.([0-9]{1,3})\.([0-9]{1,3})""")

/** An address that devices anywhere on the internet can reach. */
class PublicAddress private constructor(val text: String) {
    companion object {
        /** The address [typed] is, or null when it is not one, or is one that only means something on a network of its own. */
        fun read(typed: String): PublicAddress? {
            val numbers = IPV4.matchEntire(typed.trim())?.groupValues?.drop(1)?.map(String::toInt)?.takeIf { all -> all.all { it <= 255 } } ?: return null
            val address = InetAddress.getByAddress(ByteArray(4) { numbers[it].toByte() })
            // What an internet provider gives homes that share one public address between them
            val shared = numbers[0] == 100 && numbers[1] in 64..127
            val private = address.isSiteLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress

            return PublicAddress(numbers.joinToString(".")).takeUnless { shared || private || numbers[0] == 0 || numbers[0] >= 224 }
        }
    }
}

/** How far a host has got with letting in friends who are not nearby. */
sealed interface Invitation {
    data object Opening : Invitation

    /** Whoever has [code] can join from anywhere. */
    data class Open(val code: String) : Invitation

    /**
     * The router would not let friends in by itself. Its owner can have it, by sending [port] on to this device, at
     * [device], unless the home has no public address, as it may not when the router does not know of one: [noAddress].
     */
    data class RouterShut(val port: Int, val device: String, val noAddress: Boolean = false) : Invitation

    data object Failed : Invitation
}

/** Friends who are not nearby cannot be let in. */
class NoWayInException(val why: Invitation) : IOException("$why")

/** Where an invite leads there is now another table, which it lets nobody in at. */
class OldInviteException : IOException("The table is not the one invited to")

/** How a table is opened to devices anywhere, with no server in between: they come to the host's own home. */
interface Internet : Route {
    /**
     * Opens a table for as long as [whileOpen] runs, handing [serve] a line to each device that comes with the invite
     * [whileOpen] is given. The router is asked to let them in, unless its owner has seen to that and says its [address].
     */
    suspend fun <T> open(sign: Sign, address: PublicAddress?, serve: suspend (Connection) -> Unit, whileOpen: suspend (invite: String) -> T): T
}
