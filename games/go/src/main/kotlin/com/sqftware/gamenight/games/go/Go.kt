package com.sqftware.gamenight.games.go

import com.sqftware.gamenight.table.Choice
import com.sqftware.gamenight.table.Dye
import com.sqftware.gamenight.table.EarlyEnd
import com.sqftware.gamenight.table.Fact
import com.sqftware.gamenight.table.Game
import com.sqftware.gamenight.table.Glow
import com.sqftware.gamenight.table.Move
import com.sqftware.gamenight.table.Notice
import com.sqftware.gamenight.table.Orb
import com.sqftware.gamenight.table.Outcome
import com.sqftware.gamenight.table.PieceKind
import com.sqftware.gamenight.table.PileId
import com.sqftware.gamenight.table.PileLayout
import com.sqftware.gamenight.table.PileView
import com.sqftware.gamenight.table.RuleOption
import com.sqftware.gamenight.table.Rules
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.Shade
import com.sqftware.gamenight.table.Square
import com.sqftware.gamenight.table.SquareBoard
import com.sqftware.gamenight.table.TableView
import com.sqftware.gamenight.table.Talk
import com.sqftware.gamenight.table.other
import com.sqftware.gamenight.table.seats
import com.sqftware.gamenight.table.then
import com.sqftware.gamenight.table.wonBy
import kotlin.random.Random

private val boards = listOf(9, 13, 19).associateWith { SquareBoard(it) }

/** What White is given for going second, and a half so that nobody ties. */
private const val KOMI = 7

data class GoState(
    val size: Int,
    /** The seat that goes first. */
    val black: Seat,
    val stones: Stones = emptyMap(),
    val turn: Seat = black,
    val last: Square? = null,
    /** Where a stone is held over a board whose crossings are easily missed, until it is let go there. */
    val aimed: Square? = null,
    /** The groups that the stone just placed has captured, to be taken off. */
    val captured: Set<Set<Square>> = emptySet(),
    /** How many stones each seat has taken off. */
    val taken: List<Int> = listOf(0, 0),
    /** Every position there has been, by its [stamp]. */
    val past: Set<Long> = emptySet(),
    /** Whether the last turn was passed. */
    val isPassed: Boolean = false,
    /** Once both have passed: the stones that would be captured in the end, and who agrees on those. */
    val dead: Set<Square>? = null,
    val agreed: Set<Seat> = emptySet(),
    val talk: Talk = Talk(),
    val winners: Set<Seat> = emptySet(),
    val said: Notice? = Notice("goes first", black),
) {
    val board: SquareBoard get() = boards.getValue(size)

    /** Whose each crossing is, of those that are anyone's, once the [dead] are off. */
    val land: Stones by lazy {
        val alive = stones - dead.orEmpty()
        val empty = board.squares.filterTo(mutableSetOf()) { it !in alive }

        buildMap {
            putAll(alive)
            while (empty.isNotEmpty()) {
                val region = empty.first().region { it in empty }
                val owner = region.flatMap { it.beside }.mapNotNullTo(mutableSetOf()) { alive[it] }.singleOrNull()

                if (owner != null) region.associateWithTo(this) { owner }
                empty -= region
            }
        }
    }
}

/** Go: two seats place stones to surround more of the board than the other. */
object Go : Game<GoState> {
    val sizeOption = RuleOption.Pick("go.size", "Lines across the board", choices = boards.keys.toList(), default = 9)

    override val name = "Go"
    override val players = 2..2
    override val options = listOf(sizeOption)
    override val medium = PieceKind.CHECKER
    override val hasHands = false

    internal val pass = Move.Say("Pass")
    internal val playOn = Move.Say("Play on")

    /** On the score as it stands, or it could be on one that its seat has not seen. */
    internal fun agree(state: GoState) = Move.Say("Agree on ${state.score(state.black)} to ${state.score(state.black.other)}")

    internal fun bowl(seat: Seat) = PileId("stones", seat)

    private val counting = Notice("Mark any stones sure to be captured")

    internal fun lid(seat: Seat) = PileId("captured", seat)

    internal fun mark(square: Square) = Move.Flip(square.pile, square.pile, "Mark")

    override fun howToPlay(rules: Rules): List<String> = listOf(
        "Surround more of the board than the other player. It has ${rules[sizeOption]} lines each way, and stones go where they cross.${if (rules[sizeOption] == boards.keys.first()) "" else " Tap where yours goes, then tap there again to place it."}",
        "Black goes first. Place one stone a turn. Once placed it never moves, unless it is captured.",
        "Stones of a color that are next to each other along the lines are a group. When the last empty point next to a group is taken, the group is captured. Tap it to take it off the board.",
        "You can't place a stone that would be captured at once, or that puts the whole board back as it was before.",
        "Pass when nothing is left to gain. When you both pass, tap any stones that are sure to be captured, and agree. They count as captured. If you don't agree, play on.",
        "You score a point for each of your stones on the board, and for each empty point that only yours surround. White gets $KOMI½ more for going second.",
    )

    override fun start(players: Int, rules: Rules, seed: Long) = GoState(rules[sizeOption], seats(players).random(Random(seed)))

    override fun choices(state: GoState, seat: Seat): List<Choice<GoState>> {
        if (state.dead != null) return state.counting(seat, state.dead)

        val talk = state.talk.choices(seat, state.turn, said = { state.copy(talk = it) }, ended = { winners, how -> state.copy(talk = Talk(), winners = winners, said = how) }).filter { it.move != EarlyEnd.DRAW.ask }

        return when {
            seat != state.turn || state.talk.asked != null -> talk
            state.captured.isNotEmpty() -> state.captured.flatMap { group -> group.map { Move.Take(it.pile, lid(seat)).then { state.took(group) } } }
            else -> state.open.map { Move.Play(bowl(seat), listOf(0), it.pile).then { _ -> if (state.size == boards.keys.first() || it == state.aimed) state.placed(it) else state.copy(aimed = it) } } + pass.then { state.passed() } + talk
        }
    }

    override fun waitingOn(state: GoState, able: Set<Seat>): Set<Seat> = able - state.agreed

    override fun outcome(state: GoState): Outcome? = wonBy(state.winners)

    override fun view(state: GoState, seat: Seat): TableView {
        val land = if (state.dead == null) emptyMap() else state.land
        val crossings = state.board.squares.map { state.seen(it, land[it], isTurned = seat.index == 1) }
        val supplies = seats(2).flatMap { listOf(pile(bowl(it), 1, state.stone(it)), pile(lid(it), state.taken[it.index], state.stone(it.other))) }

        return TableView(crossings + supplies, state.talk.question(seat, state.turn) ?: state.said, seats(2).map { Fact(state.word(it), if (state.dead == null) "" else state.score(it), setOf(it)) }, ask = state.ask)
    }

    private val GoState.ask: String get() = when {
        talk.asked != null -> ""
        dead != null -> "Mark stones, then agree"
        captured.isNotEmpty() -> "Take off what you captured"
        aimed != null -> "The same again to place it"
        else -> "Place a stone where lines cross"
    }

    private fun pile(id: PileId, count: Int, stone: Orb) = PileView(id, "", PileLayout.STACK, List(count) { stone }, kind = PieceKind.STONE)

    /** With a mark of whose [land] it is. */
    private fun GoState.seen(square: Square, land: Seat?, isTurned: Boolean): PileView {
        val glow = if (captured.any { square in it }) Glow.WON else Glow.MOVED.takeIf { square == last && dead == null }
        val isDead = square in dead.orEmpty()
        val stone = if (square == aimed) turn else stones[square]
        val mark = land?.takeIf { isDead || stone == null }
        val pieces = listOfNotNull(stone?.let { stone(it) }, mark?.let { stone(it).copy(isMark = true) })

        return square.holding(pieces, PieceKind.STONE, board.cell(square, isTurned, Shade.CROSSING), glow).copy(faded = if (isDead || square == aimed) setOf(0) else emptySet())
    }

    private fun GoState.stone(seat: Seat) = Orb(if (seat == black) Dye.BLACK else Dye.WHITE)

    private fun GoState.word(seat: Seat) = if (seat == black) "Black" else "White"

    /** Where the seat whose turn it is may place a stone. */
    private val GoState.open: List<Square> get() {
        val stamp = stones.stamp

        return board.squares.filter { it !in stones }.filter { square ->
            val caught = caught(square)
            val change = mapOf(square to turn) + caught.flatten().associateWith { turn.other }

            (caught.isNotEmpty() || canBreathe(square)) && stamp xor change.stamp !in past
        }
    }

    /** The groups that a stone at [square] captures. */
    private fun GoState.caught(square: Square): Set<Set<Square>> =
        square.beside.filter { stones[it] == turn.other }.map(stones::group).filterTo(mutableSetOf()) { stones.liberties(it, board) == setOf(square) }

    /** Whether a stone at [square] that captures nothing has an empty crossing beside it, or beside its group. */
    private fun GoState.canBreathe(square: Square): Boolean = square.beside.any { it in board && it !in stones || stones[it] == turn && stones.liberties(stones.group(it), board).size > 1 }

    private fun GoState.placed(square: Square) = copy(stones = stones + (square to turn), last = square, captured = caught(square), aimed = null, isPassed = false).captured()

    private fun GoState.took(group: Set<Square>) =
        copy(stones = stones - group, captured = captured - setOf(group), taken = taken.mapIndexed { index, count -> if (index == turn.index) count + group.size else count }).captured()

    private fun GoState.captured(): GoState {
        val count = captured.sumOf { it.size }

        return if (count == 0) copy(past = past + stones.stamp).next() else copy(said = Notice(if (count == 1) "captures a stone" else "captures $count stones", turn))
    }

    private fun GoState.next(said: Notice? = null) = copy(turn = turn.other, aimed = null, said = said)

    private fun GoState.passed(): GoState {
        val next = copy(isPassed = true, last = null).next(Notice("passes", turn))

        return if (isPassed) next.copy(dead = emptySet(), said = counting) else next
    }

    private fun GoState.counting(seat: Seat, dead: Set<Square>): List<Choice<GoState>> {
        val marks = stones.keys.map { mark(it).then { _ -> marked(stones.group(it), dead) } }
        val agreeing = agree(this).then { agreed(agreed + seat) }

        return marks + listOfNotNull(agreeing.takeIf { seat !in agreed }, playOn.then { copy(dead = null, agreed = emptySet(), isPassed = false, said = Notice("wants to play on", seat)) })
    }

    private fun GoState.marked(group: Set<Square>, dead: Set<Square>) = copy(dead = if (group.first() in dead) dead - group else dead + group, agreed = emptySet(), said = counting)

    private fun GoState.agreed(seats: Set<Seat>): GoState {
        if (seats.size < 2) return copy(agreed = seats, said = Notice("agrees", seats.single()))

        val winner = if (points(black) > points(black.other) + KOMI) black else black.other

        return copy(agreed = seats, winners = setOf(winner), said = Notice("wins, ${score(winner)} to ${score(winner.other)}", winner))
    }

    private fun GoState.points(seat: Seat) = land.values.count { it == seat }

    private fun GoState.score(seat: Seat) = if (seat == black) "${points(seat)}" else "${points(seat) + KOMI}½"
}
