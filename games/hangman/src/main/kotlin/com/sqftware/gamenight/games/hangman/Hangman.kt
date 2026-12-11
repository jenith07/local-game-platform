package com.sqftware.gamenight.games.hangman

import com.sqftware.gamenight.table.Choice
import com.sqftware.gamenight.table.Fact
import com.sqftware.gamenight.table.Gallows
import com.sqftware.gamenight.table.Game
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
import com.sqftware.gamenight.table.outcome
import com.sqftware.gamenight.table.seats
import com.sqftware.gamenight.table.then
import com.sqftware.gamenight.words.WordList
import kotlin.time.Duration.Companion.seconds

data class HangmanState(
    val rules: Rules,
    val scores: Scores,
    /** Who thinks up the next word, or has thought up the one that is guessed at. */
    val setter: Seat,
    /** Whose turn it is to guess, or null while a word is thought up, and once it is out. */
    val guesser: Seat? = null,
    /** Whether they are to guess the rest of it, and not a letter. */
    val isSolving: Boolean = false,
    /** How many words are done with. */
    val done: Int = 0,
    /** The one that is guessed at, or that everyone now reads. */
    val word: String = "",
    /** What its setter would have for a word, though it is not in the word list. */
    val unlisted: String? = null,
    /** The letters called so far, and what it was guessed to be. */
    val guesses: List<String> = emptyList(),
    val said: Notice? = null,
    /** Whether everyone has had time to read the last word of all. */
    val isOver: Boolean = false,
)

/** Hangman: one player thinks up a word, and the others guess it a letter at a time, before the man hangs. */
object Hangman : Game<HangmanState> {
    private const val MAN = 6
    private val LENGTHS = 2..24

    /** Words, but not of the list, which is for games of longer ones. */
    private val SHORTEST = setOf("A", "I")

    val missesOption = RuleOption.Pick("hangman.misses", "Misses that hang the man", choices = listOf(MAN, Gallows.STROKES), default = MAN, words = mapOf(Gallows.STROKES to "${Gallows.STROKES}, with the gallows"))
    val wordsOption = RuleOption.Pick("hangman.words", "Words each player thinks up", choices = listOf(1, 2, 3), default = 2)

    override val name = "Hangman"
    override val players = 2..8
    override val options = listOf(missesOption, wordsOption)
    override val medium = PieceKind.PAPER
    override val hasHands = false

    /** Whoever thinks up a word types it where nobody else looks. */
    override val isPassedAround = true

    override fun howToPlay(rules: Rules) = listOf(
        "One player secretly thinks up a word or a phrase. The others guess it, a letter at a time, before the man hangs. " +
            "Everyone thinks up ${if (rules[wordsOption] == 1) "one" else "${rules[wordsOption]}"}, and whoever has the most points at the end wins.",
        "Guessers take turns calling a letter. If it's in the word, it's written in everywhere it goes. If it isn't, another part of the ${if (rules[missesOption] == MAN) "man" else "gallows, then of the man,"} is drawn. ${rules[missesOption]} misses and he hangs.",
        "Think you know it? On your turn, you can guess the whole word instead. A wrong guess is one miss.",
        "Whoever gets the word scores a point. If the man hangs, whoever thought it up does.",
    )

    val paper = PileId("paper")

    val setWord = Move.Write("Use it", LENGTHS.first, LENGTHS.last, spaced = true)

    /** It may be used after all, or mended first. */
    fun useAnyway(unlisted: String) = setWord.copy(word = "Use it anyway", text = unlisted)

    fun call(letter: Char) = Move.Say("$letter")

    val solve = Move.Say("Guess the word")
    val thinkAgain = Move.Say("Guess a letter")

    /** The rest of it, as it is [shown] so far. */
    fun guessWord(shown: String) = shown.count { it == '_' }.let { Move.Write("Guess it", it, it, blanks = shown) }

    override fun start(players: Int, rules: Rules, seed: Long) = HangmanState(rules, seats(players).associate { setOf(it) to 0 }, setter = Seat(seed.mod(players)))

    override fun choices(state: HangmanState, seat: Seat): List<Choice<HangmanState>> = when {
        seat != state.turn -> emptyList()
        state.guesser == null -> listOf((state.unlisted?.let(::useAnyway) ?: setWord).then { state.thinkingUp(it.text) })
        state.isSolving -> listOf(thinkAgain.then { state.copy(isSolving = false) }, guessWord(state.shown).then { state.guessing(it.line) })
        else -> Move.Write.LETTERS.map(::call).filter { it.word !in state.guesses }.map { call -> call.then { state.guessing(it.word) } } + solve.then { state.copy(isSolving = true) }
    }

    override fun view(state: HangmanState, seat: Seat): TableView {
        val drawing = Gallows(Gallows.STROKES - state.allowed + state.missed.size)
        val lines = listOf(Written(state.shown)).filter { it.text.isNotEmpty() } + state.missed.map { Written(it, isCrossed = true) }

        return TableView(
            listOf(PileView(paper, "Paper", PileLayout.ROW, listOf(drawing) + lines, kind = PieceKind.PAPER)),
            when {
                state.isOver -> state.scores.outcome().lastWord()
                state.unlisted != null && seat == state.setter -> Notice("${state.unlisted} isn't in the word list")
                state.said == null && seat == state.setter -> Notice("${seat.named}, think of a word or phrase")
                else -> state.said ?: Notice("is thinking of a word", state.setter)
            },
            listOf(Fact("Word ${state.done + 1} of ${state.all},", "by ${state.setter.named}")) + state.scores.facts("Points"),
            ask = if (seat != state.turn) "" else if (state.guesser == null) "Your word" else "Your guess",
            hasKeyboard = true,
        )
    }

    override fun onward(state: HangmanState): HangmanState? = when {
        state.turn != null || state.isOver -> null
        state.isLast -> state.copy(isOver = true)
        else -> HangmanState(state.rules, state.scores, setter = state.seats.inTurnAfter(state.setter).first(), done = state.done + 1)
    }

    override fun pause(state: HangmanState) = if (state.isLast) 1.seconds else 4.seconds

    override fun outcome(state: HangmanState): Outcome? = if (state.isOver) state.scores.outcome() else null

    private val HangmanState.seats get() = seats(scores.size)

    private val HangmanState.all get() = scores.size * rules[wordsOption]

    private val HangmanState.isLast get() = done + 1 == all

    private val HangmanState.turn get() = guesser ?: setter.takeIf { word.isEmpty() }

    private val HangmanState.allowed get() = rules[missesOption]

    private val String.isListed get() = split(' ').all { it in WordList || it in SHORTEST }

    /** The word as it is on the paper, which once it has been guessed at is all of it. */
    private val HangmanState.shown get() = if (guesser == null) word else word.map { if (it == ' ' || "$it" in guesses) it else '_' }.joinToString("")

    /** Whatever guess is as long as the word is in it only if it is the word. */
    private val HangmanState.missed get() = guesses.filter { it !in word }

    private fun HangmanState.thinkingUp(word: String) = if (word == unlisted || word.isListed) setting(word) else copy(unlisted = word)

    private fun HangmanState.setting(word: String) = copy(
        guesser = (seats - setter).inTurnAfter(setter).first(),
        word = word,
        unlisted = null,
        guesses = emptyList(),
        said = Notice("has a word", setter),
    )

    private fun HangmanState.guessing(guess: String): HangmanState = copy(guesses = guesses + guess, isSolving = false).run {
        val turn = checkNotNull(guesser)
        val count = word.count { "$it" == guess }
        val said = when {
            guess.length > 1 -> "guesses $guess. That's not it"
            count == 0 -> "calls $guess. There isn't one"
            count == 1 -> "calls $guess. There's one"
            else -> "calls $guess. There are $count"
        }

        when {
            guess == word || '_' !in shown -> over(turn, Notice("gets it!", turn, Sound.CHEER))
            missed.size == allowed -> over(setter, Notice("The man hangs. A point for ${setter.named}", sound = Sound.BUST))
            else -> copy(guesser = (seats - setter).inTurnAfter(turn).first(), said = Notice(said, turn))
        }
    }

    private fun HangmanState.over(winner: Seat, said: Notice) = copy(scores = scores.adding { if (winner in it) 1 else 0 }, guesser = null, said = said)
}
