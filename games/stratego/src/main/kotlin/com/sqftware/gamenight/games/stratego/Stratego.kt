package com.sqftware.gamenight.games.stratego

import com.sqftware.gamenight.table.Choice
import com.sqftware.gamenight.table.Dye
import com.sqftware.gamenight.table.Fact
import com.sqftware.gamenight.table.Game
import com.sqftware.gamenight.table.Glow
import com.sqftware.gamenight.table.Move
import com.sqftware.gamenight.table.Notice
import com.sqftware.gamenight.table.Outcome
import com.sqftware.gamenight.table.PieceKind
import com.sqftware.gamenight.table.PileId
import com.sqftware.gamenight.table.PileLayout
import com.sqftware.gamenight.table.PileView
import com.sqftware.gamenight.table.RuleOption
import com.sqftware.gamenight.table.Rules
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.Shade
import com.sqftware.gamenight.table.Soldier
import com.sqftware.gamenight.table.SoldierRole
import com.sqftware.gamenight.table.Sound
import com.sqftware.gamenight.table.Square
import com.sqftware.gamenight.table.SquareBoard
import com.sqftware.gamenight.table.TableView
import com.sqftware.gamenight.table.Talk
import com.sqftware.gamenight.table.other
import com.sqftware.gamenight.table.seats
import com.sqftware.gamenight.table.then
import com.sqftware.gamenight.table.wonBy
import kotlin.math.sign
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

internal val board = SquareBoard(10)

private val ways = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)

/** Where nothing goes. */
internal val lakes = listOf(2, 3, 6, 7).flatMap { column -> listOf(4, 5).map { Square(column, it) } }

/** A soldier of [seat]'s army. */
data class Man(val seat: Seat, val role: SoldierRole)

/** A soldier's move, or its attack on the one at [to]. */
data class Step(val from: Square, val to: Square) {
    val back get() = Step(to, from)
}

data class StrategoState(
    /** The seat that goes first. */
    val red: Seat,
    val men: Map<Square, Man>,
    /** What the armies are shuffled by. */
    val seed: Long,
    /** Who is done setting up. */
    val ready: Set<Seat> = emptySet(),
    val turn: Seat = red,
    /** The last few steps of each seat, up to its last attack. */
    val steps: List<List<Step>> = listOf(emptyList(), emptyList()),
    val last: Step? = null,
    /** What each seat has lost. */
    val lost: List<List<SoldierRole>> = listOf(emptyList(), emptyList()),
    /** How many turns there have been since an attack. */
    val quiet: Int = 0,
    val talk: Talk = Talk(),
    /** Both seats, if it is a draw. */
    val winners: Set<Seat> = emptySet(),
    val said: Notice? = Notice("goes first", red),
) {
    val isReady: Boolean get() = ready.size == 2

    /** The attack that is yet to be settled, whose soldiers are there for all to see. */
    val fight: Step? get() = last?.takeIf { it.from in men }
}

/** Stratego: two seats move armies whose soldiers only their own side can tell apart, to find and take the other's flag. */
object Stratego : Game<StrategoState> {
    override val name = "Stratego"
    override val players = 2..2
    override val options = emptyList<RuleOption<*>>()
    override val medium = PieceKind.CHECKER
    override val hasHands = true

    internal val shuffle = Move.Say("Shuffle")
    internal val start = Move.Say("Ready")

    /** How many turns without an attack are a draw. */
    internal const val QUIET = 200

    internal fun lost(seat: Seat) = PileId("lost", seat)

    override fun howToPlay(rules: Rules): List<String> = listOf(
        "Capture the other player's flag. You each have 40 pieces, and can't see which is which of theirs.",
        "First arrange your army. Tap any two pieces to swap them, or shuffle them all.",
        "Red goes first. On your turn, move one piece one square forward, backward or sideways, but not into the lakes. Flags and bombs never move. Scouts (2) can go any distance in a straight line.",
        "Move onto one of their pieces to attack it. Both are shown, the higher number wins, and the other is out. If they match, both are out. A winner is hidden again.",
        "A bomb blows up any attacker except a miner (3), who takes it away. The spy (S) beats the marshal (10), but only if the spy attacks.",
        "You also win if the other player can't move. After 100 turns each without an attack, it's a draw.",
        "You can't move a piece back and forth between the same two squares more than three times in a row.",
    )

    override fun start(players: Int, rules: Rules, seed: Long): StrategoState {
        val random = Random(seed)

        return StrategoState(seats(players).random(random), seats(players).fold(emptyMap()) { men, seat -> men + arranged(seat, random) }, random.nextLong())
    }

    override fun choices(state: StrategoState, seat: Seat): List<Choice<StrategoState>> = when {
        !state.isReady -> if (seat in state.ready) emptyList() else state.arranging(seat)
        else -> {
            val talk = state.talk.choices(seat, state.turn, said = { state.saying(it) }, ended = { winners, how -> state.copy(talk = Talk(), winners = winners, said = how) })

            if (seat != state.turn || state.talk.asked != null) talk else state.open(seat).map { step -> Move.Play(step.from.pile, listOf(0), step.to.pile).then { state.stepped(step) } } + talk
        }
    }

    override fun onward(state: StrategoState): StrategoState? = state.fight?.let { if (it.to in state.men) state.fought(it) else state.advanced(it) }

    /** For long enough to see who fought whom. */
    override fun pause(state: StrategoState): Duration = if (state.last?.to in state.men) 2.5.seconds else 0.5.seconds

    override fun outcome(state: StrategoState): Outcome? = wonBy(state.winners)

    override fun view(state: StrategoState, seat: Seat): TableView {
        val squares = board.squares.filterNot { it in lakes }.map { state.seen(it, seat) }
        val lost = seats(2).map { owner ->
            val counts = state.lost[owner.index].groupingBy { it }.eachCount().toSortedMap(reverseOrder())

            PileView(lost(owner), "", PileLayout.ROW, counts.keys.map { Soldier(state.color(owner), it) }, counts = counts.values.toList(), kind = PieceKind.SOLDIER)
        }

        return TableView(squares + lost, state.talk.question(seat, state.turn) ?: state.heard(seat), seats(2).map { Fact(state.word(it), seats = setOf(it)) }, ask = if (state.isReady) "" else "Swap any two pieces")
    }

    private fun StrategoState.seen(square: Square, seat: Seat): PileView {
        val man = men[square]
        val isLast = square == last?.from || square == last?.to
        val isFighting = isLast && fight != null
        val isShown = man != null && (man.seat == seat || isFighting || winners.isNotEmpty())
        val glow = if (isFighting) Glow.THREATENED else Glow.MOVED.takeIf { isLast }

        return square.holding(man?.let { Soldier(color(it.seat), it.role.takeIf { isShown }) }, PieceKind.SOLDIER, board.cell(square, isTurned = seat.index == 1, Shade.FIELD), glow)
    }

    private fun StrategoState.heard(seat: Seat): Notice? = when {
        isReady -> said
        seat !in ready -> Notice("Arrange your army")
        else -> Notice("is still arranging", seat.other)
    }

    private fun StrategoState.color(seat: Seat) = if (seat == red) Dye.RED else Dye.BLUE

    private fun StrategoState.word(seat: Seat) = if (seat == red) "Red" else "Blue"

    private fun StrategoState.arranging(seat: Seat): List<Choice<StrategoState>> {
        val own = men.filterValues { it.seat == seat }.toList()
        val swaps = own.flatMapIndexed { at, (one, man) ->
            own.drop(at + 1).filter { (_, other) -> other != man }.map { (two, other) -> Move.Swap(one.pile, 0, two.pile, 0).then { copy(men = men + (one to other) + (two to man)) } }
        }

        return swaps + shuffle.then { Random(seed).let { copy(men = men + arranged(seat, it), seed = it.nextLong()) } } + start.then { copy(ready = ready + seat) }
    }

    /** The steps there are for [seat] to choose from, of which going back and forth is only one if there is no other. */
    private fun StrategoState.open(seat: Seat): List<Step> {
        val all = men.filterValues { it.seat == seat && it.role.isMovable }.keys.flatMap { from -> ways.flatMap { (across, up) -> reached(from, across, up) } }
        val made = steps[seat.index]
        val isBackAndForth = made.size == 3 && made.zipWithNext().all { (one, next) -> next == one.back }

        return if (isBackAndForth) all.filter { it != made.last().back || it.to in men }.ifEmpty { all } else all
    }

    private fun StrategoState.reached(from: Square, across: Int, up: Int): List<Step> {
        val line = from.line(across, up).take(if (men.getValue(from).role == SoldierRole.SCOUT) board.squares.size else 1)
        val free = line.takeWhile { it in board && it !in lakes && it !in men }.toList()
        val met = line.drop(free.size).firstOrNull()?.takeIf { men[it]?.seat == men.getValue(from).seat.other }

        return (free + listOfNotNull(met)).map { Step(from, it) }
    }

    private fun StrategoState.stepped(step: Step): StrategoState {
        val man = men.getValue(step.from)
        val other = men[step.to] ?: return copy(
            men = men - step.from + (step.to to man),
            last = step,
            steps = steps.mapIndexed { index, made -> if (index == turn.index) (made + step).takeLast(3) else made },
            quiet = quiet + 1,
            said = null,
        ).passed()

        // Up to it, from however far
        val near = step.to.toward((step.from.column - step.to.column).sign, (step.from.row - step.to.row).sign)

        return copy(men = men - step.from + (near to man), last = Step(near, step.to), quiet = 0, steps = steps.map { emptyList() }, said = Notice("attacks: ${man.role.word} against ${other.role.word}", turn, Sound.BLAST.takeIf { other.role == SoldierRole.BOMB && man.role != SoldierRole.MINER }))
    }

    /** Once everyone has seen who fought whom. */
    private fun StrategoState.fought(step: Step): StrategoState {
        val attacker = men.getValue(step.from)
        val defender = men.getValue(step.to)
        val wins = attacker.role.beaten(defender.role)
        val out = listOfNotNull(step.from.takeIf { wins != true }, step.to.takeIf { wins != false }).associateWith { men.getValue(it) }
        val after = copy(
            men = men - out.keys,
            lost = lost.mapIndexed { index, roles -> roles + out.values.filter { it.seat.index == index }.map { it.role } },
            said = when {
                wins == null -> Notice("A ${attacker.role.word} for a ${defender.role.word}")
                wins -> Notice("loses a ${defender.role.word} to a ${attacker.role.word}", defender.seat)
                else -> Notice("loses a ${attacker.role.word} to a ${defender.role.word}", attacker.seat)
            },
        )

        return if (wins == true) after else after.passed()
    }

    private fun StrategoState.advanced(step: Step): StrategoState {
        val after = copy(men = men - step.from + (step.to to men.getValue(step.from)))

        return if (SoldierRole.FLAG in lost[turn.other.index]) after.copy(winners = setOf(turn), said = Notice("captures the flag!", turn, Sound.CHEER)) else after.passed()
    }

    private fun StrategoState.passed(): StrategoState {
        val next = copy(turn = turn.other, talk = Talk())
        val (canMove, otherCan) = listOf(turn.other, turn).map { next.open(it).isNotEmpty() }

        return when {
            !canMove && !otherCan -> next.copy(winners = seats(2).toSet(), said = Notice("It's a draw, since nobody can move"))
            !canMove -> next.copy(winners = setOf(turn), said = Notice("wins, since ${word(turn.other)} can't move", turn))
            quiet >= QUIET -> next.copy(winners = seats(2).toSet(), said = Notice("It's a draw, after 100 turns each without an attack"))
            else -> next
        }
    }

    private fun StrategoState.saying(next: Talk) = copy(talk = next, said = talk.heard(next, turn) ?: said)
}
