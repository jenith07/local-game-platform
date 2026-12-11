package com.sqftware.gamenight.tools.nights

import com.sqftware.gamenight.platform.Connection
import com.sqftware.gamenight.table.Move
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.TableView
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** A move that reached the host on one line: the match and the snapshot it says it answers. */
internal class Asked(val match: Int, val seen: Int, val move: Move)

/** The host's end of a line, listened in on the way a stranger on the network could: as text. */
internal class HostEnd(private val line: Connection, private val world: World) : Connection {
    private val said = ConcurrentLinkedQueue<String>()
    private val heard = ConcurrentLinkedQueue<String>()
    private var seat: Seat? = null

    /** The seat this line was told it has in each match. */
    val seats = mutableMapOf<Int, Seat>()

    /** Whether the host is still looking after the line. */
    @Volatile
    var served = true

    /** The line has been cut, whether or not the host knows it. */
    var going = false

    /** While set, nothing sent on the line gets through, as when the device at its other end has stopped reading. */
    val stalled = MutableStateFlow(false)

    override val incoming = line.incoming.onEach { heard += it }

    override suspend fun send(message: String) {
        stalled.first { !it }
        world.hiccup()
        said += message
        line.send(message)
        world.hiccup()
    }

    override suspend fun close() = line.close()

    /** Says something no host would. */
    suspend fun babble(nonsense: String) = line.send(nonsense)

    fun asked(): List<Asked> = heard.mapNotNull { text ->
        runCatching {
            val play = Json.parseToJsonElement(text).jsonObject
            Asked(play.int("match"), play.int("seen"), Json.decodeFromJsonElement(Move.serializer(), play.getValue("move")))
        }.getOrNull()
    }

    /** Anything said on this line, since this was last asked, that is untrue or that its seat should not know. */
    fun wrong(deals: List<Deal<*>>, keys: Set<String>): String? {
        while (true) {
            val text = said.poll() ?: return null
            val message = Json.parseToJsonElement(text).jsonObject

            when (message.getValue("type").jsonPrimitive.contentOrNull) {
                "seated" -> {
                    val now = Seat(message.int("seat")).also { seat = it }
                    message["match"]?.jsonPrimitive?.intOrNull?.let { seats[it] = now }
                    val key = message.getValue("key").jsonPrimitive.content
                    keys.firstOrNull { it != key && it in text }?.let { return "the key $it was sent to another: $text" }
                }

                "showing" -> untrue(message, seat ?: return "shown a game before a seat: $text", deals)?.let { return "$it: $text" }
                "parted", "call" -> Unit
                else -> return "said something unheard of: $text"
            }
        }
    }

    private fun untrue(showing: JsonObject, seat: Seat, deals: List<Deal<*>>): String? {
        val version = showing.int("version")
        val told = "$seat in match ${showing.int("match")} at $version"
        val deal = deals.getOrNull(showing.int("match") - 1)
        val real = deal?.snapshot(version, seat) ?: return "$told: never was"

        hidden(showing.getValue("view"), seat, isOpen = !deal.hasHands || real.outcome != null)?.let { return "$told is shown $it" }

        val expected = listOf(
            "view" to Json.encodeToJsonElement(TableView.serializer(), real.view),
            "moves" to Json.parseToJsonElement(real.moves.joinToString(",", "[", "]") { Json.encodeToString(Move.serializer(), it) }),
            "offeredSince" to Json.parseToJsonElement("${real.offeredSince}"),
            "promptedSince" to (real.promptedSince.ifEmpty { null }?.let { Json.parseToJsonElement("$it") } ?: JsonNull),
            "toAct" to Json.parseToJsonElement(real.toAct.map { it.index }.toString()),
            "places" to (real.outcome?.let { Json.parseToJsonElement(it.places.map { tied -> tied.map(Seat::index) }.toString()) } ?: JsonNull),
        )

        return expected.firstOrNull { (key, value) -> (showing[key] ?: JsonNull) != value }?.let { "$told has the wrong ${it.first}, not ${it.second}" }
    }

    /** A card in a pile [seat] may not see, by what the games' players would say and not by what their rules do. */
    private fun hidden(view: JsonElement, seat: Seat, isOpen: Boolean): String? = view.jsonObject.getValue("piles").jsonArray.firstNotNullOfOrNull { pile ->
        val id = pile.jsonObject.getValue("id").jsonObject
        val name = id.getValue("name").jsonPrimitive.content.trimEnd(Char::isDigit)
        val turnedUp = pile.jsonObject.getValue("layout").jsonPrimitive.content == "ROW"
        val isOnBoard = (pile.jsonObject["place"] as? JsonObject)?.get("type")?.jsonPrimitive?.content == "cell"
        val isOwn = id["seat"]?.jsonPrimitive?.intOrNull == seat.index
        val open = isOnBoard && name != "deck" || name in OPEN || (name in OWN && (isOpen || turnedUp || isOwn))
        val seen = pile.jsonObject.getValue("pieces").jsonArray.filterNot { open } + pile.jsonObject["secret"]?.jsonArray.orEmpty().filterNot { isOwn }

        seen.firstOrNull { it !is JsonNull }?.let { "$it in $id" }
    }

    private companion object {
        /** What the games call the piles only their owners see, or everyone in a game with no hands, once they are laid out in a row or once it is over. */
        val OWN = setOf("hand", "passed", "character", "crib", "role")

        /** What the games call the piles everyone sees, less any number they give one, and those that are turned over in play. */
        val OPEN = setOf("faceUp", "pile", "winnings", "books", "pairs", "side", "corner", "upcards", "discard", "drawn", "start", "train", "engine", "left", "right", "played", "ahead", "turnedUp", "middle", "laid", "meld", "bid", "taken", "discs", "marks", "die", "color", "board", "purse", "treasury", "lost", "missions", "tokens", "vote") + setOf("hole", "lower", "upper", "faceDown", "dice", "forehead")
    }
}

private fun JsonObject.int(key: String) = getValue(key).jsonPrimitive.int
