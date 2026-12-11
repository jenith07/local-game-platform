package com.sqftware.gamenight.games.resistance

import com.sqftware.gamenight.table.Choice
import com.sqftware.gamenight.table.Deck
import com.sqftware.gamenight.table.Fact
import com.sqftware.gamenight.table.Game
import com.sqftware.gamenight.table.Move
import com.sqftware.gamenight.table.Notice
import com.sqftware.gamenight.table.Piece
import com.sqftware.gamenight.table.PieceKind
import com.sqftware.gamenight.table.PileId
import com.sqftware.gamenight.table.PileLayout
import com.sqftware.gamenight.table.PilePlace
import com.sqftware.gamenight.table.PileView
import com.sqftware.gamenight.table.Print
import com.sqftware.gamenight.table.PrintedCard
import com.sqftware.gamenight.table.RuleOption
import com.sqftware.gamenight.table.Rules
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.Sound
import com.sqftware.gamenight.table.TableView
import com.sqftware.gamenight.table.inTurnAfter
import com.sqftware.gamenight.table.placedByLowest
import com.sqftware.gamenight.table.seats
import com.sqftware.gamenight.table.then
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds

/** What the table waits for. */
sealed interface Stage {
    /** For the leader to choose a team. */
    data object Choosing : Stage

    data object Voting : Stage

    /** For each of the team to play a card: what they have [played]. */
    data class OnMission(val played: Map<Seat, Print> = emptyMap()) : Stage

    /** For everyone to have seen the [cards] that were played, shuffled, of which so many have been [turned] up. */
    data class Turning(val cards: List<Print>, val turned: Int = 0) : Stage
}

data class ResistanceState(
    /** Of each seat in turn. */
    val roles: List<Print>,
    val leader: Seat,
    /** Feeds each shuffle. */
    val seed: Long,
    val stage: Stage = Stage.Choosing,
    val team: Set<Seat> = emptySet(),
    /** Who approves of the team, of those who have voted. They stay in sight until the next vote. */
    val votes: Map<Seat, Boolean> = emptyMap(),
    /** How many teams have been turned down for this mission. */
    val rejections: Int = 0,
    /** Whether each mission so far was a success. */
    val results: List<Boolean> = emptyList(),
    val notice: Notice? = null,
)

/** The Resistance: most players are loyal and some are spies, who know each other and want three of five missions to fail. */
object Resistance : Game<ResistanceState> {
    override val name = "The Resistance"
    override val players = 5..10
    override val options = emptyList<RuleOption<*>>()
    override val medium = PieceKind.CARD
    override val hasHands = true
    override val takesTurns = false

    private const val TO_WIN = 3
    private const val VOTES = 5

    /** How many go on each mission. */
    private fun teams(players: Int) = when (players) {
        5 -> listOf(2, 3, 2, 3, 3)
        6 -> listOf(2, 3, 4, 3, 4)
        7 -> listOf(2, 3, 3, 4, 4)
        else -> listOf(3, 4, 4, 5, 5)
    }

    /** From this many players, the fourth mission only fails with two. */
    private const val MANY = 7
    private const val HARD_TO_FAIL = 3

    internal val SPIES = listOf(Print.SPY_A, Print.SPY_B, Print.SPY_C, Print.SPY_D)
    internal val LOYAL = Print.sheets.getValue(Deck.LOYALTY) - SPIES.toSet()

    internal fun spies(players: Int) = (players + 2) / 3

    override fun howToPlay(rules: Rules) = listOf(
        "Most of you are in the Resistance, and the rest are spies. Peek at your card to see which you are. The spies see who the other spies are, too.",
        "There are five missions. The Resistance wins if three succeed, and the spies win if three fail.",
        "The leader picks a team for the mission: the number on it says how many. Tap players to add them or take them off, yourself included. Talk about it first. You can say anything, and lie.",
        "Then everyone votes on the team. If more than half approve, it goes. If not, the next player leads, and picks another. If five teams in a row are turned down, the spies win.",
        "Everyone on the team peeks and plays a card in secret. The Resistance has to play Success. A spy can play Fail.",
        "The cards are shuffled and turned up. One Fail, and the mission fails. With seven players or more, it takes two on the fourth mission.",
    )

    val missions = PileId("missions")
    val played = PileId("played")

    fun tokens(seat: Seat) = PileId("tokens", seat)
    fun vote(seat: Seat) = PileId("vote", seat)
    fun role(seat: Seat) = PileId("role", seat)
    fun cards(seat: Seat) = PileId("cards", seat)

    internal val callVote = Move.Say("Call the vote")
    internal val approve = Move.Say("Approve")
    internal val reject = Move.Say("Reject")

    override fun start(players: Int, rules: Rules, seed: Long): ResistanceState {
        val random = Random(seed)
        val roles = SPIES.shuffled(random).take(spies(players)) + LOYAL.shuffled(random).take(players - spies(players))
        val leader = seats(players).random(random)

        return ResistanceState(roles.shuffled(random), leader, random.nextLong(), notice = Notice("leads first. Peek at your cards!", leader))
    }

    override fun choices(state: ResistanceState, seat: Seat): List<Choice<ResistanceState>> = with(state) {
        when (stage) {
            Stage.Choosing if seat == leader -> everyone.filter { it in team || !isFull }.map { Move.Point(it).then { pointed -> toggled(pointed.seat) } } +
                listOfNotNull(callVote.takeIf { isFull }?.then { copy(stage = Stage.Voting, votes = emptyMap(), notice = Notice("calls a vote", leader)) })

            Stage.Voting if seat !in votes -> listOf(approve.then { voted(seat, true) }, reject.then { voted(seat, false) })

            is Stage.OnMission if isPlaying(seat) -> hand(seat).withIndex().filter { (_, card) -> card == Print.SUCCESS || isSpy(seat) }.map { (position, card) ->
                Move.Play(cards(seat), listOf(position), played, word = "Play").then { withCards(stage.played + (seat to card)) }
            }

            else -> emptyList()
        }
    }

    override fun onward(state: ResistanceState): ResistanceState? = with(state) {
        when (stage) {
            is Stage.Turning if stage.turned < stage.cards.size -> copy(stage = stage.copy(turned = stage.turned + 1))
            is Stage.Turning -> finished(stage.cards.count { it == Print.FAIL })
            else -> null
        }
    }

    override fun pause(state: ResistanceState) = 1.5.seconds

    override fun outcome(state: ResistanceState) = with(state) { spiesWon?.let { won -> placedByLowest(roles.size) { if (isSpy(it) == won) 0 else 1 } } }

    override fun view(state: ResistanceState, seat: Seat): TableView = with(state) {
        val isOver = spiesWon != null
        val held = held(seat)
        val atSeats = everyone.flatMap { if (isOver && it != seat) listOf(pile(role(it), listOf(roles[it.index]), Deck.LOYALTY)) else lyingBefore(it) }

        TableView(
            listOf(pile(missions, panels), pile(played, laid, Deck.MISSION).copy(place = PilePlace.InMiddle)) + atSeats + if (isOver) held.copy(pieces = held.secret, secret = emptyList()) else held,
            notice,
            listOf(Fact("Spies", "${spies(roles.size)}"), Fact("Vote", "${minOf(rejections + 1, VOTES)} of $VOTES")) + known(seat),
            deck = Deck.TABLEAU,
            ask = if (isOver) "" else ask,
        )
    }

    private fun pile(id: PileId, prints: List<Print?>, deck: Deck? = null) = PileView(id, "", PileLayout.ROW, prints.faces, deck = deck)

    private val List<Print?>.faces: List<Piece?> get() = map { it?.let(::PrintedCard) }

    private val ResistanceState.everyone get() = seats(roles.size)

    private fun ResistanceState.isSpy(seat: Seat) = roles[seat.index] in SPIES

    private val ResistanceState.mission get() = results.size

    private val ResistanceState.teamSize get() = teams(roles.size)[mission]

    private val ResistanceState.isFull get() = team.size == teamSize

    private fun ResistanceState.isPlaying(seat: Seat) = stage is Stage.OnMission && seat in team && seat !in stage.played

    /** Whether it was the spies who won, once anyone has. */
    private val ResistanceState.spiesWon: Boolean?
        get() = when {
            results.count { it } == TO_WIN -> false
            results.count { !it } == TO_WIN || rejections == VOTES -> true
            else -> null
        }

    private fun ResistanceState.failsNeeded(mission: Int) = if (mission == HARD_TO_FAIL && roles.size >= MANY) 2 else 1

    /** The two cards that [seat] chooses between, either way around, so that which of them it touches tells nothing. */
    private fun ResistanceState.hand(seat: Seat) = listOf(Print.SUCCESS, Print.FAIL).shuffled(Random(seed + seat.index))

    /** Each mission as it went, or how many it takes. */
    private val ResistanceState.panels
        get() = teams(roles.size).mapIndexed { mission, size ->
            when (results.getOrNull(mission)) {
                true -> Print.SUCCEEDED
                false -> Print.FAILED
                null -> Print.valueOf("MISSION_$size${if (failsNeeded(mission) > 1) "_TWICE" else ""}")
            }
        }

    private val ResistanceState.laid: List<Print?>
        get() = when (stage) {
            is Stage.OnMission -> stage.played.map { null }
            is Stage.Turning -> stage.cards.mapIndexed { at, card -> card.takeIf { at < stage.turned } }
            else -> emptyList()
        }

    /** What lies before [seat], each in a place of its own: that it leads and that it is on the team, over how it voted. */
    private fun ResistanceState.lyingBefore(seat: Seat): List<PileView> {
        val tokens = listOf(Print.LEADER.takeIf { seat == leader }, Print.TEAM.takeIf { seat in team })
        val votes = listOfNotNull(votes[seat]).map { isFor -> (if (isFor) Print.APPROVE else Print.REJECT).takeUnless { stage == Stage.Voting } }

        return listOf(pile(tokens(seat), tokens.filterNotNull()).copy(gaps = tokens.indices.filter { tokens[it] == null }.toSet()), pile(vote(seat), votes))
    }

    /** What [seat] holds: its role, or on a mission the cards to choose between. The one it does not play is never seen again. */
    private fun ResistanceState.held(seat: Seat) = if (isPlaying(seat)) secret(cards(seat), hand(seat), Deck.MISSION) else secret(role(seat), listOf(roles[seat.index]), Deck.LOYALTY)

    private fun secret(id: PileId, prints: List<Print>, deck: Deck) = pile(id, prints.map { null }, deck).copy(layout = PileLayout.SPREAD, secret = prints.faces)

    /** Which side [seat] is on, and for a spy who the others are. */
    private fun ResistanceState.known(seat: Seat) = listOfNotNull(
        Fact(if (isSpy(seat)) "You're a spy" else "You're in the Resistance", isSecret = true),
        Fact("Spy", seats = everyone.filter { it != seat && isSpy(it) }.toSet(), isSecret = true).takeIf { isSpy(seat) },
    )

    private val ResistanceState.ask
        get() = when (stage) {
            Stage.Choosing -> if (isFull) "Call the vote, or change the team" else "Pick ${teamSize - team.size} for mission ${mission + 1}"
            Stage.Voting -> "Send this team?"
            is Stage.OnMission -> "Peek, and play a card"
            is Stage.Turning -> ""
        }

    private fun ResistanceState.toggled(seat: Seat) = copy(team = if (seat in team) team - seat else team + seat)

    private fun ResistanceState.voted(seat: Seat, isFor: Boolean): ResistanceState {
        val counted = copy(votes = votes + (seat to isFor))
        val ayes = counted.votes.values.count { it }
        val noes = counted.votes.size - ayes

        return when {
            ayes + noes < roles.size -> counted
            ayes > noes -> counted.copy(stage = Stage.OnMission(), notice = Notice("The team is approved, $ayes to $noes"))
            else -> counted.copy(rejections = rejections + 1).led(Notice("The team is turned down, $ayes to $noes"))
        }
    }

    private fun ResistanceState.withCards(cards: Map<Seat, Print>): ResistanceState {
        if (cards.size < team.size) return copy(stage = Stage.OnMission(cards))

        val random = Random(seed)

        return copy(stage = Stage.Turning(cards.values.shuffled(random)), seed = random.nextLong(), notice = Notice("The cards are shuffled. How did it go?"))
    }

    private fun ResistanceState.finished(fails: Int): ResistanceState {
        val isSuccess = fails < failsNeeded(mission)
        val (went, sound) = if (isSuccess) "succeeds" to Sound.CHEER else "fails" to Sound.BUST

        return copy(results = results + isSuccess, rejections = 0).led(Notice("Mission ${mission + 1} $went!", sound = sound))
    }

    /** With the next seat to lead, unless that was the end. */
    private fun ResistanceState.led(notice: Notice): ResistanceState {
        val won = when (spiesWon) {
            true -> " The spies win"
            false -> " The Resistance wins"
            null -> ""
        }

        return copy(leader = everyone.inTurnAfter(leader).first(), stage = Stage.Choosing, team = emptySet(), notice = notice.copy(text = notice.text + won))
    }
}
