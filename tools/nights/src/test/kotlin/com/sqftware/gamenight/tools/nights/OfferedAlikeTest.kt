package com.sqftware.gamenight.tools.nights

import com.sqftware.gamenight.games.catalog.Catalog
import com.sqftware.gamenight.table.Die
import com.sqftware.gamenight.table.Game
import com.sqftware.gamenight.table.Match
import com.sqftware.gamenight.table.Move
import com.sqftware.gamenight.table.Offer
import com.sqftware.gamenight.table.Pick
import com.sqftware.gamenight.table.PileId
import com.sqftware.gamenight.table.PileLayout
import com.sqftware.gamenight.table.PilePlace
import com.sqftware.gamenight.table.PileView
import com.sqftware.gamenight.table.RuleOption
import com.sqftware.gamenight.table.Rules
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.TableView
import com.sqftware.gamenight.table.sensibleMove
import com.sqftware.gamenight.transport.lan.node
import java.io.File
import java.lang.reflect.Modifier
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val GAMES = 3L
private const val STEPS = 60
private const val TABLES = 5_000L
private const val TOUCHES = 4

/** By what the page calls them. */
private val KEYS = mapOf("A" to 'A', " " to ' ', "Backspace" to Offer.BACK)

/** How a question starts that shows a seat the table anew. */
private const val SHOWN = """{"told":"""

/** As long as a game is followed, since some take more sense than this to end. */
private const val WHOLE = 4_000

/** What an offer tells that follows from the rest of it, or that only makes a touch. */
private val FOLLOWS = setOf("bids", "bidKinds", "picks", "played", "isEmpty", "isLive", "onlyTurns", "picking", "lifting", "touch", "lift", "type")

/** What a seat can do is worked out by `Offer` for the app and by `offer.js` for the page, which must come to the same. */
class OfferedAlikeTest {
    @get:Rule
    val folder = TemporaryFolder()

    // Written out as they are asked, being too many to keep
    private val questions by lazy { folder.newFile() }
    private val expected by lazy { folder.newFile() }
    private val asking by lazy { questions.bufferedWriter() }
    private val expecting by lazy { expected.bufferedWriter() }

    private var picked: Pick? = null

    @Test
    fun ofAllThatAnOfferTells() {
        val members = Offer::class.java.declaredMethods.filter { Modifier.isPublic(it.modifiers) && !it.isSynthetic }.map { it.name.removePrefix("get").replaceFirstChar(Char::lowercase) }

        assertEquals("neither compared nor known to follow from what is", emptySet<String>(), members.toSet() - Offer(TableView(emptyList()), emptyList()).told(emptyMap()).keys - FOLLOWS)
    }

    @Test
    fun inEveryGame() {
        for (game in Catalog) {
            for (players in setOf(game.players.first, game.players.last)) {
                for (seed in 1..GAMES) play(game, players, seed, steps = if (seed == GAMES) WHOLE else STEPS)
            }
        }

        assertAlike()
    }

    @Test
    fun whateverAGameMayOfferYet() {
        val piles = listOf(PileId("hand", Seat(0)) to PileLayout.SPREAD, PileId("deck") to PileLayout.STACK, PileId("row") to PileLayout.ROW)

        for (seed in 1..TABLES) {
            val random = Random(seed)
            val places = List(piles.size) { if (random.nextBoolean()) PilePlace.Cell(it, 0) else PilePlace.AtSeat }
            val view = TableView(piles.zip(places) { (id, layout), place -> PileView(id, id.name, layout, List(3) { null }, place) })

            ask("Made up, seed $seed", view, List(random.nextInt(1, 5)) { random.move(piles.map { it.first }) }.distinct(), fresh = true, random)
        }

        assertAlike()
    }

    private fun Random.move(piles: List<PileId>): Move {
        val (from, to) = piles.shuffled(this)
        val (some, other) = (0..2).shuffled(this)

        return when (nextInt(7)) {
            0 -> Move.Flip(from, to)
            1 -> Move.Take(from, to)
            2 -> Move.Play(from, listOf(some, other).take(nextInt(1, 3)).sorted(), to)
            3 -> Move.Play(from, listOf(0, 1, 2), to, most = 2)
            4 -> Move.Point(Seat(0))
            5 -> Move.Swap(from, some, listOf(from, to).random(this), other)
            else -> Move.Say("Pass", listOf(from).filter { nextBoolean() })
        }
    }

    private fun <S> play(game: Game<S>, players: Int, seed: Long, steps: Int) {
        val random = Random(seed)
        val rules = game.options.fold(Rules.DEFAULT) { rules, option -> rules.withAny(option, random) }.fitted(game.options, players)
        var last: Seat? = null

        val matches = generateSequence(Match.start(game, players, rules, seed)) { match ->
            match.onward ?: match.able.randomOrNull(random)?.let { seat ->
                val (shown, fresh) = match.snapshot(seat) to (seat != last)
                last = seat

                ask("${game.name}, $players players, seed $seed, version ${match.version}", shown.view, shown.moves, fresh, random)
                match.play(seat, checkNotNull(shown.sensibleMove(random)), match.version)
            }
        }
        matches.take(steps).last()
    }

    private fun <T : Any> Rules.withAny(option: RuleOption<T>, random: Random) = with(option, option.choices.random(random))

    /** What a seat is offered that is shown [view] and [moves], and again after each of a few touches. Unless it is [fresh], it may still have picked something. */
    private fun ask(told: String, view: TableView, moves: List<Move>, fresh: Boolean, random: Random) {
        val pieces = view.piles.associate { it.id to it.pieces.indices }
        var chosen: Move? = null
        if (fresh) picked = null

        fun offer() = Offer(view, moves, picked, chosen = chosen).also { picked = it.pick }

        fun ask(question: Map<String, Any>) {
            asking.appendLine("${json(question)}")
            expecting.appendLine("${json(offer().told(pieces))}")
        }

        ask(mapOf("told" to told, "moves" to moves, "fresh" to fresh, "view" to Json.encodeToJsonElement(TableView.serializer(), view)))

        repeat(TOUCHES) {
            val now = offer()
            val playable = now.picking.flatMap { pile -> pieces.getValue(pile).filter { now.canTouch(pile, it) && now.swap(pile, it) == null }.map { pile to it } }
            val touches = playable.map { (pile, at) -> mapOf("touch" to listOf(pile, at)) to { picked = now.touch(pile, at) } } +
                now.lifting.map { pile -> mapOf("lift" to pile) to { picked = now.lift(pile) } } +
                (now.bids.values + now.scores.values).map { move -> mapOf("choose" to move) to { chosen = move } } +
                (if (now.typed == null) emptyMap() else KEYS).map { (named, key) -> mapOf("type" to named) to { chosen = now.type(key) } }
            val (question, touch) = touches.randomOrNull(random) ?: return

            touch()
            ask(question)
        }
    }

    private fun Offer.told(pieces: Map<PileId, IntRange>): Map<String, Any?> {
        fun <T> ofEach(of: (PileId, Int) -> T) = pieces.filterKeys { it in sources }.mapValues { (pile, positions) -> positions.map { of(pile, it) } }

        return mapOf(
            "sources" to sources.map { it.key }.sorted(),
            "lifts" to lifts.map { it.key }.sorted(),
            "says" to says,
            "keys" to keys.values,
            "write" to write,
            "typed" to typed,
            "written" to written,
            "pressed" to pressed,
            "bid" to bids[bid],
            "nearest" to bid?.let { (count) -> bidKinds.flatMap { kind -> (-1..1).map { bids[nearest(count + it, kind)] } } },
            "scores" to scores.values,
            "score" to score,
            "keeps" to keeps,
            "points" to points.values,
            "touchesPiles" to touchesPiles,
            "rolling" to rolling,
            "onlyTurn" to onlyTurn,
            "turns" to turns,
            "canPlay" to ofEach(this::canPlay),
            "canTouch" to ofEach(this::canTouch),
            "isPicked" to ofEach(this::isPicked),
            "swap" to ofEach(this::swap),
            // The page picks a pile that goes whole without its positions
            "pick" to pick?.run { mapOf("from" to from, "positions" to if (from in lifts) emptyList() else positions.sorted()) },
            "ready" to ready,
            "touches" to touches,
        )
    }

    private val PileId.key get() = seat?.let { "$name:${it.index}" } ?: name

    private fun json(value: Any?): JsonElement = when (value) {
        is JsonElement -> value
        is Move -> Json.encodeToJsonElement(Move.serializer(), value)
        is PileId -> JsonPrimitive(value.key)
        is Map<*, *> -> JsonObject(value.entries.associate { (key, each) -> ((key as? PileId)?.key ?: "$key") to json(each) })
        is Iterable<*> -> JsonArray(value.map(::json))
        is Boolean -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        else -> JsonPrimitive(value as String?)
    }

    private fun assertAlike() {
        asking.close()
        expecting.close()
        val (asked, app, page) = listOf(questions, expected, answers()).map { it.bufferedReader().lineSequence() }
        val since = mutableListOf<String>()

        for ((question, answers) in asked zip (app zip page)) {
            val (ours, theirs) = answers.toList().map { Json.parseToJsonElement(it).jsonObject }
            if (question.startsWith(SHOWN)) since.clear()
            since += question

            ours.keys.firstOrNull { ours[it] != theirs[it] }?.let { assertEquals("$since: $it", ours[it], theirs[it]) }
        }
    }

    private fun answers(): File {
        val answers = folder.newFile()

        val node = folder.node(mapOf("offer.mjs" to "/browser/offer.js", "offers.mjs" to "/offers.mjs"), "offers.mjs") {
            redirectInput(questions)
            redirectOutput(answers)
        }
        // Long enough for a machine that is busy with much else
        val ended = node.waitFor(4, TimeUnit.MINUTES)
        if (!ended) node.destroyForcibly().waitFor()

        val unanswered = questions.useLines { lines -> lines.drop(answers.useLines { it.count() }).firstOrNull() }
        assertTrue("Node ${if (ended) "failed" else "was too slow"} at $unanswered", node.exitValue() == 0 && unanswered == null)

        return answers
    }
}
