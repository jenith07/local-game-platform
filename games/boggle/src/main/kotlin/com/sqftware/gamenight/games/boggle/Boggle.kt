package com.sqftware.gamenight.games.boggle

import com.sqftware.gamenight.table.Choice
import com.sqftware.gamenight.table.Fact
import com.sqftware.gamenight.table.Game
import com.sqftware.gamenight.table.LetterDie
import com.sqftware.gamenight.table.Move
import com.sqftware.gamenight.table.Notice
import com.sqftware.gamenight.table.Outcome
import com.sqftware.gamenight.table.PieceKind
import com.sqftware.gamenight.table.PileId
import com.sqftware.gamenight.table.PileLayout
import com.sqftware.gamenight.table.PileView
import com.sqftware.gamenight.table.RuleOption
import com.sqftware.gamenight.table.Rules
import com.sqftware.gamenight.table.Scores
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.Sound
import com.sqftware.gamenight.table.TableView
import com.sqftware.gamenight.table.Written
import com.sqftware.gamenight.table.adding
import com.sqftware.gamenight.table.facts
import com.sqftware.gamenight.table.inTurnAfter
import com.sqftware.gamenight.table.lastWord
import com.sqftware.gamenight.table.named
import com.sqftware.gamenight.table.nextRound
import com.sqftware.gamenight.table.outcome
import com.sqftware.gamenight.table.seats
import com.sqftware.gamenight.table.then
import com.sqftware.gamenight.words.LetterGrid
import com.sqftware.gamenight.words.WordList
import kotlin.random.Random
import kotlin.time.Duration.Companion.minutes

data class BoggleState(
    val rules: Rules,
    val scores: Scores,
    val seed: Long,
    /** Who shakes the tray this round. */
    val shaker: Seat,
    /** How often it has been shaken, in every round so far. */
    val shakes: Int = 0,
    /** Whether that was in this round too. */
    val isShaken: Boolean = false,
    /** What the dice show, once the lid is off. */
    val tray: List<LetterDie> = emptyList(),
    val found: Map<Seat, List<String>> = emptyMap(),
    /** Who need not have until time is up. */
    val done: Set<Seat> = emptySet(),
    /** Once time is up, whose list is read out, and who is to read theirs after that. */
    val readers: List<Seat> = emptyList(),
    /** What they found that is not a word. */
    val wrong: Set<String> = emptySet(),
    val isOver: Boolean = false,
)

/** Boggle: everyone looks for words among the same letter dice until the sand runs out, and those that only one of them found count. */
object Boggle : Game<BoggleState> {
    private val TIME = 3.minutes
    private const val ONE_ROUND = 0

    /** As sold since 1987. */
    private val DICE = "AAEEGN ABBJOO ACHOPS AFFKPS AOOTTW CIMOTU DEILRX DELRVY DISTTY EEGHNW EEINSU EHRTVW EIOSST ELRTTY HIMNUQ HLNNRZ".split(' ')

    val pointsOption = RuleOption.Pick("boggle.points", "Points to win", choices = listOf(ONE_ROUND, 50, 100), default = 50, words = mapOf(ONE_ROUND to "One round"))

    override val name = "Boggle"
    override val players = 2..8
    override val options = listOf(pointsOption)
    override val medium = PieceKind.PAPER
    override val hasHands = true
    override val takesTurns = false

    override fun howToPlay(rules: Rules) = listOf(
        "Find as many words as you can in the tray of letters before the sand runs out, in three minutes. ${if (rules[pointsOption] == ONE_ROUND) "Whoever has the most points wins." else "The first to ${rules[pointsOption]} points wins."}",
        "Each letter of a word must touch the one before it, side by side or corner to corner. A word can't use the same die twice, and has at least three letters.",
        "Drag across the letters to write a word down, or tap them one by one. Nobody else sees your list. If everyone's done, time is up early.",
        "When time is up, everyone's list is read out. A word that someone else found too is crossed off, and so is one that isn't a word. " +
            "The rest score: 1 point for three or four letters, 2 for five, 3 for six, 5 for seven, and 11 for eight or more.",
    )

    val tray = PileId("tray")
    val paper = PileId("paper")

    val shake = Move.Say("Shake")
    val lift = Move.Say("Lift the lid")
    val write = Move.Write("Write it", least = 3, most = DICE.size + 1)
    val stop = Move.Say("I'm done")
    val nextList = Move.Say("Next list")
    val finish = Move.Say("Finish")

    override fun start(players: Int, rules: Rules, seed: Long) = BoggleState(rules, seats(players).associate { setOf(it) to 0 }, seed, shaker = Seat(seed.mod(players)))

    override fun choices(state: BoggleState, seat: Seat): List<Choice<BoggleState>> = when {
        state.isLooking -> listOf(write.then { state.writing(seat, it.text) }) + if (seat in state.done) emptyList() else listOf(stop.then { state.stopping(seat) })
        seat == state.reader -> listOf((if (state.readers.size > 1) nextList else if (state.isWon) finish else nextRound).then { state.readOut(state.readers.drop(1)) })
        state.reader != null || seat != state.shaker -> emptyList()
        else -> listOfNotNull(
            shake.then { state.copy(shakes = state.shakes + 1, isShaken = true) },
            if (state.isShaken) lift.then { state.copy(tray = shaken(Random(state.seed + state.shakes))) } else null,
        )
    }

    /** Whoever is done may still find another, but nobody waits for that. */
    override fun waitingOn(state: BoggleState, able: Set<Seat>) = able - state.done

    override fun timer(state: BoggleState) = if (state.isLooking) TIME else null

    override fun timeUp(state: BoggleState) = state.copy(done = emptySet(), wrong = state.wrong()).run { readOut(seats.inTurnAfter(shaker).filter { it in found }) }

    override fun view(state: BoggleState, seat: Seat): TableView {
        val reader = state.reader
        val read = state.found[reader]
        val list = read?.map { Written(it, isCrossed = !state.counts(it)) } ?: state.found[seat].orEmpty().map(::Written)
        val wrong = read.orEmpty().filter { it in state.wrong }

        return TableView(
            listOf(
                PileView(tray, "Tray", PileLayout.ROW, state.tray.ifEmpty { DICE.map { null } }, kind = PieceKind.LETTER_DIE, rolls = DICE.map { state.shakes }),
                PileView(paper, "Words", PileLayout.ROW, list, kind = PieceKind.PAPER),
            ),
            when {
                state.isOver -> state.scores.outcome().lastWord()
                reader == null -> if (state.isLooking) null else Notice("shakes the letters", state.shaker)
                state.readers.size == state.found.size -> Notice("Time's up! ${reader.named} scores ${state.points(reader)}", sound = Sound.TIME_UP)
                else -> Notice("scores ${state.points(reader)}", reader)
            },
            listOf(Fact("Not a word:", wrong.joinToString())).filter { wrong.isNotEmpty() } + state.scores.facts("Points") + state.done.map { Fact("Done", seats = setOf(it)) },
            ask = if (state.isLooking) "Find words" else "",
        )
    }

    override fun outcome(state: BoggleState): Outcome? = if (state.isOver) state.scores.outcome() else null

    private val BoggleState.seats get() = seats(scores.size)

    private val BoggleState.reader get() = readers.firstOrNull()

    private val BoggleState.isLooking get() = tray.isNotEmpty() && readers.isEmpty() && !isOver

    private val BoggleState.isWon get() = scores.values.max() >= rules[pointsOption]

    private fun shaken(random: Random) = DICE.shuffled(random).map { die -> LetterDie(die.random(random).let { if (it == 'Q') "QU" else "$it" }, turns = random.nextInt(4)) }

    private fun BoggleState.writing(seat: Seat, word: String) = copy(found = found + (seat to (found[seat].orEmpty() + word).distinct()))

    private fun BoggleState.stopping(seat: Seat) = copy(done = done + seat).run { if (done.size == scores.size) timeUp(this) else this }

    private fun BoggleState.readOut(next: List<Seat>): BoggleState = when {
        next.isNotEmpty() -> copy(readers = next, scores = scores.adding { if (next.first() in it) points(next.first()) else 0 })
        isWon -> copy(readers = next, isOver = true)
        else -> copy(readers = next, shaker = seats.inTurnAfter(shaker).first(), isShaken = false, tray = emptyList(), found = emptyMap())
    }

    private fun BoggleState.wrong() = LetterGrid(tray).run { found.values.flatten().filterTo(mutableSetOf()) { it !in WordList || path(it) == null } }

    private fun BoggleState.counts(word: String) = word !in wrong && found.values.count { word in it } == 1

    private fun BoggleState.points(seat: Seat) = found.getValue(seat).filter { counts(it) }.sumOf { worth(it) }

    private fun worth(word: String): Int = when (word.length) {
        3, 4 -> 1
        5 -> 2
        6 -> 3
        7 -> 5
        else -> 11
    }
}
