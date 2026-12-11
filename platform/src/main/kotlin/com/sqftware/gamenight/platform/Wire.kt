package com.sqftware.gamenight.platform

import com.sqftware.gamenight.table.Move
import com.sqftware.gamenight.table.Outcome
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.Snapshot
import com.sqftware.gamenight.table.TableView
import com.sqftware.gamenight.table.Timer
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** Why a guest is not, or is no longer, at a table. */
@Serializable
enum class Parting {
    FULL,

    /** Only those dealt into the game being played may come back to it. */
    UNDER_WAY,

    /** The host's app and the guest's do not speak the same messages. */
    OTHER_VERSION,

    ENDED,

    /** The line went down, and the host may be keeping the guest's seat. Never sent: a guest works it out for itself. */
    LOST,

    /** As [LOST], for a guest that has had no seat there. */
    UNREACHABLE,
}

/** Raised with any change to the messages below that an app from before it could not read, such as a new kind of message. */
const val PROTOCOL = 2

/** As [PROTOCOL], for the moves and views in them: any change that `TableWireTest` shows up. */
const val TABLE_WIRE = 39

@Serializable
internal sealed interface FromGuest {
    /** Asks for a seat, or with its [key] for the one held before. */
    @Serializable
    @SerialName("join")
    data class Join(val protocol: Int, val wire: Int, val name: String, val key: String? = null) : FromGuest

    /** In a race, the move was made [after] so many milliseconds. */
    @Serializable
    @SerialName("play")
    data class Play(val match: Int, val seen: Int, val move: Move, val after: Long? = null) : FromGuest

    /** Votes for a game to play next, or no longer does. */
    @Serializable
    @SerialName("vote")
    data class Vote(val game: String, val isFor: Boolean) : FromGuest

    /** Answers a [FromHost.Call], once every move made up to its moment has been sent. */
    @Serializable
    @SerialName("heard")
    data class Heard(val call: Int) : FromGuest
}

/** As much as is [left] of the time that seats have, in milliseconds of so many in all. */
@Serializable
internal data class TimeLeft(val lasts: Long, val left: Long) {
    /** Within reason, whatever a host says. */
    fun timer() = Timer(lasts.milliseconds.coerceIn(1.milliseconds, 1.hours), TimeSource.Monotonic.markNow() + left.milliseconds.coerceIn(Duration.ZERO, 1.hours))
}

@Serializable
internal sealed interface FromHost {
    /** Where a guest stands, sent when it is seated and again whenever the table changes. */
    @Serializable
    @SerialName("seated")
    data class Seated(
        val game: String,
        val players: List<String>,
        val seat: Seat,
        val key: String,
        val match: Int?,
        val away: Set<Seat> = emptySet(),
        val guide: Guide = Guide(),
        val standings: List<Standing> = emptyList(),
        val look: Map<String, String> = emptyMap(),
        val ballot: List<Candidate>? = null,
    ) : FromHost

    @Serializable
    @SerialName("showing")
    data class Showing(
        val match: Int,
        val version: Int,
        val offeredSince: Int,
        val toAct: Set<Seat>,
        val places: List<Set<Seat>>?,
        val view: TableView,
        val moves: List<Move>,
        val promptedSince: List<Int?> = emptyList(),
        val timer: TimeLeft? = null,
    ) : FromHost {
        /** Read as soon as it gets here, which is when the time that is left is counted from. */
        fun snapshot() = Snapshot(version, view, moves, offeredSince, toAct, places?.let(::Outcome), promptedSince, timer?.timer())
    }

    /** Asks a guest to say [FromGuest.Heard] once it is past a moment of a race. */
    @Serializable
    @SerialName("call")
    data class Call(val match: Int, val call: Int, val upTo: Moment) : FromHost

    @Serializable
    @SerialName("parted")
    data class Parted(val why: Parting) : FromHost
}

// Unknown keys are let through so that a later version can add to a message without leaving this one behind
private val format = Json { ignoreUnknownKeys = true }

internal fun FromGuest.written(): String = format.encodeToString(FromGuest.serializer(), this)

internal fun FromHost.written(): String = format.encodeToString(FromHost.serializer(), this)

/** Null for anything that is not one of the messages, which the other end may be sending by mistake or in bad faith. */
internal fun readFromGuest(text: String): FromGuest? = runCatching { format.decodeFromString(FromGuest.serializer(), text) }.getOrNull()

internal fun readFromHost(text: String): FromHost? = runCatching { format.decodeFromString(FromHost.serializer(), text) }.getOrNull()

/** Whether [text] shows a game, even to an app that cannot read it. */
internal fun isShowing(text: String): Boolean = runCatching { format.parseToJsonElement(text).jsonObject["type"] == JsonPrimitive("showing") }.getOrDefault(false)

internal fun Snapshot.showing(match: Int) = FromHost.Showing(match, version, offeredSince, toAct, outcome?.places, view, moves, promptedSince, timer?.let { TimeLeft(it.lasts.inWholeMilliseconds, -it.end.elapsedNow().inWholeMilliseconds) })
