package com.sqftware.gamenight.table

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What every game must hold to, whatever its rules. A game's tests extend this, and it plays the game at random at every
 * table size and under every choice of each house rule.
 */
abstract class GameContract<S>(private val game: Game<S>) {
    /** One whole game: [matches] plays it afresh each time it is walked, from the deal to the end. */
    protected class Playthrough<S>(val description: String, val players: Int, val rules: Rules, val matches: Sequence<Match<S>>)

    /** Seeds tried at every table size and rule choice; each deals another game and picks other moves. */
    protected open val seeds: LongRange = 1L..5L

    /** The rules that the choices of [option] are tried with, for one that changes nothing on its own. */
    protected open fun alongside(option: RuleOption<*>): Rules = Rules.DEFAULT

    /** The choices of house rules that no game played at random comes to, each as the contract names it. The game's own tests show what they change. */
    protected open val beyondRandomPlay: Set<String> = emptySet()

    /** A game still going after this many moves counts as one that never ends. */
    protected open val moveLimit = 100_000

    /**
     * The move a seat makes, shown [snapshot]: any it is offered, each as likely as another. The player the contract plays
     * with has to be able to end the game, and one that plays at random cannot be relied on to in a game where shedding
     * cards takes some sense. Such a game's tests give the player that sense here, from what its seat sees and no more,
     * and still let it make every kind of legal move.
     */
    protected open fun choose(snapshot: Snapshot, random: Random): Move = snapshot.moves.random(random)

    @Test
    fun theSameSeedAndMovesGiveTheSameGame() {
        for (playthrough in playthroughs()) {
            val once = playthrough.matches.map { it.state }.toList()
            val again = playthrough.matches.map { it.state }.toList()

            assertEquals(playthrough.description, once, again)
        }
    }

    @Test
    fun randomPlayEndsWithEverySeatPlacedOnceAndNoMovesLeft() {
        for (playthrough in playthroughs()) {
            val end = playthrough.matches.last()
            val places = checkNotNull(end.outcome).places

            assertEquals(playthrough.description, end.seats, places.flatten().sortedBy { it.index })
            assertTrue("${playthrough.description}: a place with no seat in it", places.none { it.isEmpty() })
            assertEquals("${playthrough.description}: moves left after the end", emptySet<Seat>(), end.able)
        }
    }

    /** Checks that nobody who does not peek could tell the state of [match] from [other]. */
    protected fun assertAlikeWithoutAPeek(match: Match<S>, other: S, told: String) = match.seats.forEach { seat ->
        val (shown, instead) = listOf(match.state, other).map { state ->
            val view = game.view(state, seat)

            view.copy(piles = view.piles.map { it.copy(secret = emptyList()) }, facts = view.facts.filterNot { it.isSecret }) to game.legalMoves(state, seat).filterNot(view::isSecret)
        }

        assertEquals("$told, $seat", shown, instead)
    }

    @Test
    fun theGameWaitsOnSomebodyWhoCanMoveUntilItIsOver() = everyMatch { match, told ->
        if (match.onward == null) {
            assertEquals("$told: waits on seats that cannot move", emptySet<Seat>(), match.toAct - match.able)
            assertEquals("$told: waits on ${match.toAct}", match.outcome == null, match.toAct.isNotEmpty())
        }
    }

    @Test
    fun everyHouseRuleHasAKeyOfItsOwn() {
        val keys = game.options.map { it.key }

        assertEquals(keys.distinct(), keys)
    }

    @Test
    fun theGameSaysHowItIsPlayedUnderEachHouseRule() {
        val said = ruleChoices().map { (ruleName, rules) -> ruleName to game.howToPlay(rules) }

        for ((ruleName, text) in said) {
            assertTrue("${game.name}, $ruleName: $text", text.isNotEmpty() && text.none { it.isBlank() })
            assertEquals("${game.name}: played alike", listOf(ruleName), said.filter { it.second == text }.map { it.first })
        }
    }

    @Test
    fun everyChoiceOfAHouseRuleChangesWhatSeatsSeeOrMayDo() {
        val idle = game.options.flatMap { option -> option.otherChoices().filter { (ruleName, rules) -> ruleName !in beyondRandomPlay && playAlike(rules, alongside(option)) } }

        assertEquals("${game.name}: plays as it does without", emptyList<String>(), idle.map { it.first })
    }

    private fun playAlike(some: Rules, others: Rules) = game.players.all { players ->
        seeds.all { seed ->
            // Null for the end, since one game may be as the other for as long as it lasts
            fun shown(rules: Rules) = playAtRandom(game.name, players, rules, seed).map { match -> match.seats.map(match::snapshot) } + null

            shown(some).zip(shown(others)).all { (one, other) -> one == other }
        }
    }

    @Test
    fun seatsSeeDifferentCardsOnlyInAGameThatHasHands() {
        val differ = playthroughs().any { it.matches.any { match -> match.seats.distinctBy { seat -> match.snapshot(seat).view.peeked.piles.associate { it.id to it.pieces } }.size > 1 } }

        assertEquals("${game.name} has hands", game.hasHands, differ)
    }

    @Test
    fun aGameWithNoChoicesNeverOffersASeatTwoMoves() {
        if (game.hasChoices) return

        everyMatch { match, told -> match.seats.forEach { assertTrue("$told, $it", match.snapshot(it).moves.size <= 1) } }
    }

    @Test
    fun seatsReachForOnePileAtOnceOnlyInAGameOfHandsOrWithoutTurns() {
        if (game.hasHands || !game.takesTurns) return

        everyMatch { match, told ->
            val reached = match.seats.flatMap { seat -> match.snapshot(seat).moves.filterIsInstance<Move.Take>().map { it.from }.distinct() }
            assertEquals(told, reached.distinct(), reached)
        }
    }

    /** A table screen draws such a pile with the one it lies on, so over any other it would not be drawn at all. */
    @Test
    fun aPileOverAnotherLiesAloneOnOneThatLiesAtTheSameSeat() = everyMatch { match, told ->
        val piles = match.snapshot(match.seats.first()).view.piles
        val over = piles.mapNotNull { pile -> (pile.place as? PilePlace.Over)?.let { pile to it.pile } }

        for ((pile, under) in over) {
            val lies = piles.any { it.id == under && it.id.seat == pile.id.seat && it.place == PilePlace.AtSeat && it.layout in setOf(PileLayout.STACK, PileLayout.ROW) }
            assertTrue("$told: ${pile.id} over $under", lies)
        }
        assertEquals(told, over.size, over.distinctBy { (_, under) -> under }.size)
    }

    /** As for a pile over another. */
    @Test
    fun aPileAroundAnotherIsARowOrAChainAloneInItsDirectionFromASquaredUpPileOfTheSameOwner() = everyMatch { match, told ->
        val piles = match.snapshot(match.seats.first()).view.piles
        val around = piles.mapNotNull { pile -> (pile.place as? PilePlace.Around)?.let { pile to it } }

        for ((pile, place) in around) {
            val lies = piles.any { it.id == place.pile && it.id.seat == pile.id.seat && it.place == PilePlace.AtSeat && it.layout == PileLayout.STACK }
            val chained = pile.layout == PileLayout.CHAIN && place.direction in setOf(Direction.LEFT, Direction.RIGHT)
            assertTrue("$told: ${pile.id} around ${place.pile}", lies && (pile.layout == PileLayout.ROW || chained))
        }
        assertEquals(told, around.size, around.distinctBy { (_, place) -> place }.size)
    }

    /** As a table lays out a row for each seat. */
    @Test
    fun aChainAroundNothingIsItsOwnersOnlyOneBesideOneOtherPile() = everyMatch { match, told ->
        val view = match.snapshot(match.seats.first()).view
        val (straight, others) = view.piles.partition { it.layout == PileLayout.CHAIN && it.place !is PilePlace.Around }
        val owners = straight.map { it.id.seat }
        val beside = others.filter { it.id.seat != null && it.id.seat in owners }

        for (piles in listOf(straight, beside)) {
            assertTrue("$told: $piles", piles.all { it.place == PilePlace.AtSeat } && piles.distinctBy { it.id.seat } == piles)
        }
        assertTrue(told, straight.isEmpty() || view.sheet == null)
    }

    @Test
    fun everyMoveOfferedCanBeMadeAtTheTableAndIsOneChoice() {
        // What the slow checks turn on, so that each is made once
        val tried = mutableSetOf<Any>()

        everyMatch { match, told ->
            for (seen in match.seats.map(match::snapshot)) {
                val shown = seen.view.piles.associate { it.id to it.pieces }

                fun PileId.holds(positions: List<Int>) = shown[this]?.let { cards -> positions.all { it in cards.indices } } == true

                val amiss = seen.moves.filterNot { move ->
                    when (move) {
                        is Move.Flip -> move.from in shown && move.to in shown
                        is Move.Play -> move.from.holds(move.positions) && move.to in shown
                        is Move.Take -> move.from in shown && move.to in shown
                        is Move.Swap -> move.from.holds(listOf(move.position)) && move.with.holds(listOf(move.other))
                        is Move.Say -> true
                        is Move.Roll -> move.pile.holds(move.kept)
                        is Move.Score -> seen.view.sheet?.lines.orEmpty().any { it.label == move.line }
                        is Move.Point -> move.seat in match.seats
                    }
                }
                assertEquals(told, emptyList<Move>(), amiss)

                if (tried.add(seen.moves to seen.view.piles.filter { it.isNamed }.map { it.id })) {
                    assertEquals("$told: more than one choice covers", emptyList<Move>(), seen.moves.filter { move -> seen.moves.count { it == move || it.covers(move) } > 1 })
                    assertEquals("$told: no touch makes", emptyList<Move>(), ByTouch(seen.view, seen.moves).beyondReach())
                }
            }
        }
    }

    /** Runs [check] on every match of every playthrough, with what to call it should it fail. */
    protected fun everyMatch(check: (match: Match<S>, told: String) -> Unit) =
        playthroughs().forEach { game -> game.matches.forEach { check(it, "${game.description}, version ${it.version}") } }

    protected fun playthroughs(): List<Playthrough<S>> = buildList {
        for (players in game.players) {
            for ((ruleName, rules) in ruleChoices()) {
                for (seed in seeds) {
                    val description = "${game.name}, $players players, $ruleName, seed $seed"
                    add(Playthrough(description, players, rules, playAtRandom(description, players, rules, seed)))
                }
            }
        }
    }

    /** The defaults, then each other choice of each option on its own; trying every combination would grow too fast. */
    private fun ruleChoices(): List<Pair<String, Rules>> =
        listOf("default rules" to Rules.DEFAULT) + game.options.flatMap { it.otherChoices() }

    private fun <T : Any> RuleOption<T>.otherChoices(): List<Pair<String, Rules>> =
        choices.filter { it != default }.map { "$key=$it" to alongside(this).with(this, it) }

    /**
     * Ends at the first match with an outcome, and fails rather than end any other way. It also fails a game whose move
     * changes the state it was given, which every walk would otherwise read as the same game played twice.
     */
    private fun playAtRandom(description: String, players: Int, rules: Rules, seed: Long) = sequence {
        val random = Random(seed)
        var match = Match.start(game, players, rules, seed)
        yield(match)

        while (match.outcome == null) {
            if (match.version >= moveLimit) {
                throw AssertionError("$description: still going after $moveLimit moves")
            }

            val onward = match.onward
            if (onward != null) {
                match = onward
                yield(match)
                continue
            }

            if (match.toAct.isEmpty()) {
                throw AssertionError("$description: not over, yet it waits on nobody at version ${match.version}")
            }

            val seat = match.able.random(random)
            val move = choose(match.snapshot(seat), random)
            val before = match
            val unchanged = before.state.hashCode()

            match = before.play(seat, move, before.version) ?: throw AssertionError("$description: a legal move was refused")
            if (before.state.hashCode() != unchanged) {
                throw AssertionError("$description: the move to version ${match.version} changed the state it was played on")
            }
            yield(match)
        }
    }
}
