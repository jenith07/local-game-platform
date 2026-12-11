package com.sqftware.gamenight

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sqftware.gamenight.platform.CueSettings
import com.sqftware.gamenight.platform.HostedTable
import com.sqftware.gamenight.platform.HouseRules
import com.sqftware.gamenight.platform.Internet
import com.sqftware.gamenight.platform.Neighborhood
import com.sqftware.gamenight.platform.Night
import com.sqftware.gamenight.platform.OpenTable
import com.sqftware.gamenight.platform.Pace
import com.sqftware.gamenight.platform.Parting
import com.sqftware.gamenight.platform.PlayerName
import com.sqftware.gamenight.platform.PlayerStats
import com.sqftware.gamenight.platform.Presence
import com.sqftware.gamenight.platform.PublicAddress
import com.sqftware.gamenight.platform.SavedCueSettings
import com.sqftware.gamenight.platform.SavedFavorites
import com.sqftware.gamenight.platform.SavedPlayerName
import com.sqftware.gamenight.platform.SeatLink
import com.sqftware.gamenight.platform.Tally
import com.sqftware.gamenight.platform.Updates
import com.sqftware.gamenight.platform.VisitedTable
import com.sqftware.gamenight.platform.Visits
import com.sqftware.gamenight.platform.hosted
import com.sqftware.gamenight.platform.search
import com.sqftware.gamenight.table.Game
import com.sqftware.gamenight.table.Match
import com.sqftware.gamenight.table.PieceKind
import com.sqftware.gamenight.table.Rules
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.ui.SavedWording
import com.sqftware.gamenight.ui.Wording
import com.sqftware.gamenight.ui.table.HandOrders
import com.sqftware.gamenight.ui.theme.Look
import com.sqftware.gamenight.ui.theme.SavedLook
import java.io.IOException
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Home : Screen

    data class Stats(val tallies: Map<String, Tally>) : Screen

    data object Look : Screen

    data object Sound : Screen

    /**
     * [sharing] says everyone is to play on this phone, and [names] are of those who gave one. [unopened] says the table
     * this set up could not be opened to phones nearby.
     */
    data class Setup(
        val game: Game<*>,
        val players: Int,
        val rules: Rules,
        val names: Map<Seat, String> = emptyMap(),
        val sharing: Boolean = false,
        val unopened: Boolean = false,
    ) : Screen {
        /** What is played by, where the [rules] chosen are not enough for the [players] sharing this phone. */
        val played: Rules get() = if (sharing) rules.fitted(game.options, players) else rules
    }

    /** A game under way on this phone, with a link for each seat played here. */
    class Playing(val setup: Setup, val links: List<SeatLink>) : Screen {
        /** Whom the table was last turned to, where the phone is passed around. */
        var looker: Seat? by mutableStateOf(null)
    }

    /** A table hosted on this phone, where what [setup] says is played. */
    class Hosting(setup: Setup, val table: HostedTable) : Screen {
        var setup: Setup by mutableStateOf(setup)

        /** Whether the host is picking another game, which is [next] once it is picked and has yet to be set up. */
        var changing: Boolean by mutableStateOf(false)
        var next: Setup? by mutableStateOf(null)
    }

    /** [linked] is where a link says a table is, for the player to say whether to join it. */
    class Finding(val tables: Flow<List<OpenTable>>, linked: String) : Screen {
        /** Until the player has been to a table, which they may come back here from. */
        var isLinked = linked.isNotEmpty()

        /** What was last typed to say where a table is, so that a slip in it can be put right rather than typed again. */
        var typed: String by mutableStateOf(linked)
    }

    /** [from] is the screen the visit came of. */
    class Visiting(val visited: VisitedTable, val from: Screen) : Screen
}

/** The links to the seats played on this phone, game after game. There are none between games, or while its line is down. */
val Screen.games: Flow<List<SeatLink>> get() = when (this) {
    is Screen.Playing -> flowOf(links)
    is Screen.Hosting -> table.place.map { listOfNotNull(it.link) }
    is Screen.Visiting -> visited.visit.map { visit -> listOfNotNull(visit.place?.link.takeIf { visit.parted == null && !visit.returning }) }
    Screen.Home, is Screen.Stats, Screen.Look, Screen.Sound, is Screen.Setup, is Screen.Finding -> emptyFlow()
}

/** Only the phone that hosts a table plays music, or several would at once. The sound screen does too, to let its switch be heard. */
val Screen.hasMusic: Boolean get() = this is Screen.Playing || this is Screen.Hosting || this == Screen.Sound

private val Screen.isTable get() = this is Screen.Playing || this is Screen.Hosting || (this is Screen.Visiting && visited.visit.value.parted == null)

/** What a player sets out to do from home. */
sealed interface Errand {
    data class SetUp(val game: Game<*>) : Errand

    /** Looks for a table, perhaps where a link has [linked] to. */
    data class Join(val linked: String = "") : Errand

    /** Takes up an invite or a link to [table]. */
    data class Accept(val table: OpenTable) : Errand

    /** Asks the player whether to. */
    data class Consider(val table: OpenTable) : Errand
}

/** Which screen shows, kept across a rotation. [patience] is how long it goes on asking for a seat whose line dropped. */
class GameNightModel(
    private val neighborhood: Neighborhood,
    private val internet: Internet,
    private val names: SavedPlayerName,
    private val savedFavorites: SavedFavorites,
    private val houseRules: HouseRules,
    private val stats: PlayerStats,
    private val looks: SavedLook,
    private val wordings: SavedWording,
    private val savedCues: SavedCueSettings,
    private val presence: Presence,
    private val updates: Updates,
    val handOrders: HandOrders,
    private val seeds: () -> Long = Random::nextLong,
    private val patience: Duration = 30.seconds,
    private val pace: Pace = Pace.UNHURRIED,
) : ViewModel() {
    var screen: Screen by mutableStateOf(Screen.Home)
        private set

    var player: PlayerName by mutableStateOf(names.current)
        private set

    /** The names of the games the player likes best. */
    var favorites: Set<String> by mutableStateOf(savedFavorites.current)
        private set

    /** Which games the player last looked through, to go on from there after a look at one of them. */
    var medium: PieceKind by mutableStateOf(PieceKind.CARD)

    var look: Look by mutableStateOf(looks.current)
        private set

    var wording: Wording by mutableStateOf(wordings.current)
        private set

    var cues: CueSettings by mutableStateOf(savedCues.current)
        private set

    val tableCues = TableCues { cues }

    /** What the player was about to do when they were asked for a name, until they answer. */
    var interrupted: Errand? by mutableStateOf(null)
        private set

    /** What a link has the player set out to do, until home takes it up. */
    var linked: Errand? by mutableStateOf(null)
        private set

    /** The table a link leads to that the player is being asked about. */
    var considered: OpenTable? by mutableStateOf(null)

    /** Whether to tell the player of a newer version of the app. */
    var offersUpdate: Boolean by mutableStateOf(false)
        private set

    val reachable: Flow<Boolean> = neighborhood.reachable

    // Once each time the app runs, until they choose one
    private var asksName = !player.isChosen

    // The player is told of an update once each time the app runs
    private var looksForUpdate = true

    // The same friends play one game after another
    private var seatNames = emptyMap<Seat, String>()

    private val visits = Visits()

    // How the last table this phone hosted left the night, which goes on at the next, whatever its game
    private var night = Night()

    // Ends the table this phone hosts or is visiting, if it has one
    private var leaveTable: () -> Unit = {}

    private fun show(next: Screen) {
        leaveTable()
        leaveTable = {}
        screen = next
    }

    /** Answers with [errand] to go ahead with, or with nothing when the player is to be asked for a name first. */
    fun begin(errand: Errand): Errand? {
        interrupted = errand.takeIf { asksName }

        return errand.takeUnless { asksName }
    }

    suspend fun lookForUpdate() {
        if (looksForUpdate && updates.isAvailable()) {
            looksForUpdate = false
            offersUpdate = true
        }
    }

    fun update() = updates.open()

    fun putOffUpdate() {
        offersUpdate = false
    }

    /** Sets out where [link] leads, unless the player is at a table, which no link takes them from. */
    fun follow(link: String) {
        if (screen.isTable) return

        home()
        considered = null
        linked = errandOf(link, ::tableAt)
    }

    /** As [begin], for what is [linked]. */
    fun beginLinked(): Errand? = linked?.let {
        linked = null
        begin(it)
    }

    /** Answers with what was [interrupted] to ask for this name, to go ahead with now. */
    fun rename(chosen: String): Errand? {
        names.choose(chosen)
        player = names.current
        asksName = false

        return interrupted.also { interrupted = null }
    }

    fun favorite(game: Game<*>, isFavorite: Boolean) {
        favorites = if (isFavorite) favorites + game.name else favorites - game.name
        savedFavorites.current = favorites
    }

    fun changeSound() = show(Screen.Sound)

    fun change(chosen: CueSettings) {
        savedCues.current = chosen
        cues = chosen
    }

    /** Back to the list of games, closing a table hosted here or leaving one being visited. */
    fun home() = show(Screen.Home)

    fun stats() = show(Screen.Stats(stats.tallies))

    fun changeLook() = show(Screen.Look)

    fun wear(chosen: Look) {
        looks.current = chosen
        look = chosen
    }

    fun reword(chosen: Wording) {
        wordings.current = chosen
        wording = chosen
    }

    fun setUp(game: Game<*>, players: Int = game.players.first, rules: Rules = houseRules[game], names: Map<Seat, String> = seatNames, sharing: Boolean = false) {
        seatNames = names
        show(Screen.Setup(game, players, rules, names, sharing))
    }

    /** Deals a game with every seat played on this phone. */
    fun deal(setup: Screen.Setup) {
        check(setup.game.takesTurns) { "${setup.game.name} takes a screen for each seat" }

        houseRules[setup.game] = setup.rules
        show(Screen.Playing(setup, Match.start(setup.game, setup.players, setup.rules, seeds()).hosted(pace)))
    }

    /** Opens a table for [setup]'s game to phones nearby, until this phone leaves it. */
    fun host(setup: Screen.Setup) {
        val table = HostedTable(setup.game, player.name, setup.rules, seeds, night, look.written, pace)
        val hosting = Screen.Hosting(setup, table)

        houseRules[setup.game] = setup.rules
        show(hosting)
        leaveTable = {
            night = table.night
            table.leave()
        }

        viewModelScope.launch {
            try {
                stats.during(table.place) { table.stay(neighborhood, presence) }
            } catch (unopened: IOException) {
                if (screen === hosting) show(setup.copy(unopened = true))
            }
        }
    }

    /** A game to play next at a table that is open. */
    fun next(game: Game<*>) = Screen.Setup(game, game.players.first, houseRules[game])

    /** Plays what [next] says at [hosting]'s table from then on, unless more have sat down there than it takes. */
    fun change(hosting: Screen.Hosting, next: Screen.Setup) {
        if (hosting.table.change(next.game, next.rules)) {
            houseRules[next.game] = next.rules
            hosting.setup = next
            hosting.changing = false
        }
        hosting.next = null
    }

    /** Lets in friends who are not nearby. [address] is the router's, when the player has opened it by hand. */
    fun invite(hosting: Screen.Hosting, address: PublicAddress?) {
        viewModelScope.launch { hosting.table.invite(internet, address) }
    }

    fun find(linked: String) = show(Screen.Finding(neighborhood.search(), linked))

    /** The table a player means by [text], typed, pasted or linked to: its address, or an invite that is somewhere in it. */
    fun tableAt(text: String): OpenTable? = internet.tableAt(text) ?: neighborhood.tableAt(text)

    fun pageAt(typed: String): String? = neighborhood.pageAt(typed)

    fun codeAt(typed: String): String? = neighborhood.codeAt(typed)

    fun visit(table: OpenTable) {
        val from = screen.let { if (it is Screen.Visiting) it.from else it }
        val visited = visits.to(table)
        val route = if (table.far) internet else neighborhood

        show(Screen.Visiting(visited, from))
        leaveTable = viewModelScope.launch {
            stats.during(visited.visit.map { it.place }) { visited.stay(player.name, patience, route, presence) }
        }::cancel
    }

    /** Leaves a table being visited: for another, when it would not have this phone, and otherwise for home. */
    fun leave(visiting: Screen.Visiting) = when (visiting.visited.visit.value.parted) {
        Parting.FULL, Parting.UNDER_WAY, Parting.OTHER_VERSION, Parting.UNREACHABLE, Parting.OLD_INVITE -> show(visiting.from)
        Parting.ENDED, Parting.LOST, null -> home()
    }
}
