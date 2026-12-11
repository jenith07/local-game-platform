package com.sqftware.gamenight.tools.nights

import com.sqftware.gamenight.table.Game
import com.sqftware.gamenight.table.Move
import com.sqftware.gamenight.table.PieceKind
import com.sqftware.gamenight.table.RuleOption
import com.sqftware.gamenight.table.Rules
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.Snapshot
import com.sqftware.gamenight.table.TableView
import com.sqftware.gamenight.table.legalMoves
import com.sqftware.gamenight.table.offered
import com.sqftware.gamenight.table.seats
import com.sqftware.gamenight.table.then
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration

/** One state of a game being watched, and the move that led to it from the one [before]. */
internal class Step<S>(val deal: Deal<S>, val version: Int, val state: S, val seat: Seat?, val move: Move?, val before: Step<S>?)

/** One game dealt, and every state the table has been in since, for a test to hold what the phones are told against. */
internal class Deal<S>(private val game: Game<S>, players: Int) {
    private val steps = ConcurrentHashMap<Int, Step<S>>()
    val seats = seats(players)
    val hasHands get() = game.hasHands

    /** Only a state the table has really been in is ever looked at: a move that lost a race leads to one that never is. */
    @Synchronized
    fun reached(step: Step<S>) {
        var new: Step<S>? = step
        while (new != null && steps.putIfAbsent(new.version, new) == null) new = new.before
    }

    @get:Synchronized
    val latest: Int get() = steps.size - 1

    /** Who made the move to [version], and the move. */
    fun moveTo(version: Int): Pair<Seat, Move>? = steps[version]?.let { step -> step.seat?.let { it to step.move!! } }

    fun offered(version: Int, seat: Seat): List<Move> = game.legalMoves(steps.getValue(version).state, seat)

    fun snapshot(version: Int, seat: Seat): Snapshot? = steps[version]?.let { step ->
        val toAct = game.waitingOn(step.state, able = seats.filterTo(mutableSetOf()) { offered(version, it).isNotEmpty() })

        Snapshot(version, game.view(step.state, seat), offered(version, seat), offeredSince(version, seat), toAct, game.outcome(step.state), promptedSince(version, seat))
    }

    private fun promptedSince(version: Int, seat: Seat): List<Int?> {
        fun prompts(version: Int, seat: Seat) = game.offered(steps.getValue(version).state, seat).associate { it.move to it.prompt }

        if (seats.all { other -> prompts(version, other).values.all { it == null } }) {
            return emptyList()
        }

        return prompts(version, seat).map { (move, by) -> by?.let { (version downTo 1).firstOrNull { prompts(it - 1, seat)[move] != by } ?: 0 } }
    }

    private fun offeredSince(version: Int, seat: Seat): Int {
        val now = offered(version, seat)
        var since = version
        while (since > 0 && steps.getValue(since).run { this.seat != seat || move is Move.Write } && offered(since - 1, seat) == now) since--

        return since
    }
}

/** A game played as it is, with every state it passes through kept. */
internal class Watched<S>(val game: Game<S>) : Game<Step<S>> {
    /** The game dealt last. */
    @Volatile
    var deal: Deal<S>? = null

    override val name: String get() = game.name
    override val players: IntRange get() = game.players
    override val options: List<RuleOption<*>> get() = game.options
    override val medium: PieceKind get() = game.medium
    override val hasHands: Boolean get() = game.hasHands

    override fun howToPlay(rules: Rules) = game.howToPlay(rules)

    override fun start(players: Int, rules: Rules, seed: Long): Step<S> {
        val deal = Deal(game, players).also { this.deal = it }

        return Step(deal, version = 0, game.start(players, rules, seed), seat = null, move = null, before = null).also(deal::reached)
    }

    override fun choices(state: Step<S>, seat: Seat) = game.choices(state.state, seat).map { choice ->
        choice.move.then(choice.prompt) { made -> Step(state.deal, state.version + 1, choice.effect(made), seat, made, before = state) }
    }

    override fun isContested(state: Step<S>) = game.isContested(state.state)

    override fun waitingOn(state: Step<S>, able: Set<Seat>) = game.waitingOn(state.state, able)

    override fun clocked(state: Step<S>, seat: Seat, took: Duration) =
        Step(state.deal, state.version, game.clocked(state.state, seat, took), state.seat, state.move, state.before)

    override fun onward(state: Step<S>) =
        game.onward(state.state)?.let { Step(state.deal, state.version + 1, it, seat = null, move = null, before = state) }

    override fun view(state: Step<S>, seat: Seat): TableView {
        state.deal.reached(state)

        return game.view(state.state, seat)
    }

    override fun outcome(state: Step<S>) = game.outcome(state.state)
}
