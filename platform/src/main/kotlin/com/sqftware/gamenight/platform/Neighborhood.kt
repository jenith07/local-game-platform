package com.sqftware.gamenight.platform

import java.io.IOException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.retryWhen

private val LOOK_AGAIN = 3.seconds

/** What a host puts up for devices looking for a table: who is hosting, and the game played there. */
data class Sign(val host: String, val game: String)

/**
 * A table open to this device: nearby, or [far] away. One whose address was typed has no [sign] until its host answers, and
 * its [id] is where it was typed to be. Found or typed, one table is [at] the same place.
 */
data class OpenTable(val id: String, val sign: Sign?, val far: Boolean = false, val at: String = id)

/** A way to tables hosted on other devices. Whatever it cannot do, it fails at with an [IOException]. */
interface Route {
    /** The table a guest means by [typed], or null when that could not name one. Only a [visit] learns whether it is there. */
    fun tableAt(typed: String): OpenTable?

    /** Runs [visit] with a line to [table], which is closed when it returns. Fails with an [OldInviteException] if another has taken its place. */
    suspend fun <T> visit(table: OpenTable, visit: suspend (Connection) -> T): T
}

/** How devices near each other open tables and find them. */
interface Neighborhood : Route {
    /**
     * Opens a table for as long as [whileOpen] runs, handing [serve] a line to each device that reaches it. A guest who
     * does not find the table can type any one of [typed], the best first. It is found under the latest [sign].
     */
    suspend fun <T> open(sign: StateFlow<Sign>, serve: suspend (Connection) -> Unit, whileOpen: suspend (typed: List<String>) -> T): T

    /** Whether this device is on a network others can share. */
    val reachable: Flow<Boolean>

    /** Looked for only while this is collected. */
    val tables: Flow<List<OpenTable>>

    /** The address of the page that seats a browser at the table reached by [typed], where there is one. */
    fun pageAt(typed: String): String? = null

    /** The address that brings a phone whose camera is shown it to that table: in the app, or on the page without it. */
    fun codeAt(typed: String): String? = null
}

/** The [Neighborhood.tables], with none found while looking fails, and looked for again a moment later. */
fun Neighborhood.search(): Flow<List<OpenTable>> = tables.retryWhen { failure, _ ->
    if (failure !is IOException) return@retryWhen false

    emit(emptyList())
    delay(LOOK_AGAIN)
    true
}
