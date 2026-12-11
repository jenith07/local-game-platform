package com.sqftware.gamenight.ui.table

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sqftware.gamenight.R
import com.sqftware.gamenight.platform.Guide
import com.sqftware.gamenight.platform.SeatLink
import com.sqftware.gamenight.table.Move
import com.sqftware.gamenight.table.Notice
import com.sqftware.gamenight.table.Outcome
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.Snapshot
import com.sqftware.gamenight.ui.Buttons
import com.sqftware.gamenight.ui.HowToPlay
import com.sqftware.gamenight.ui.KeepScreenOn
import com.sqftware.gamenight.ui.LeaveDialog
import com.sqftware.gamenight.ui.LocalWording
import com.sqftware.gamenight.ui.theme.insideRail
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class Player(val seat: Seat, val name: String, val away: Boolean = false)

/** Whose game this is to run: only the phone running it can deal again, and what leaving costs depends on who leaves. */
sealed interface Role {
    val onLeave: () -> Unit

    class OnePhone(val onPlayAgain: () -> Unit, override val onLeave: () -> Unit) : Role

    /** [onLobby] puts the game away and keeps the table, as does [onVote], for a vote on the next; leaving closes it for everyone. */
    class Host(val onPlayAgain: () -> Unit, val onLobby: () -> Unit, val onVote: () -> Unit, override val onLeave: () -> Unit) : Role

    /** While [returning], it has no line to its [host]. */
    class Guest(val host: String, val returning: Boolean = false, override val onLeave: () -> Unit) : Role
}

internal const val SETTLE_MILLIS = 400L

// Less than anyone takes to see a move and touch it
internal const val GLIMPSE_MILLIS = 150L

private const val LAST_PLAY_MILLIS = 1_000L

// Where how it ended is there to be seen
private const val BOARD_MILLIS = 2_500L

/**
 * A game in progress, for the seats with [links] here, whether the match runs on this phone or another. A hand can be
 * sorted if [orders] keep how, and a notebook written in with the [pencil] of its seat. Cards that [onlookers] may not see lie face down until their player peeks at them.
 */
@Composable
fun TableScreen(
    players: List<Player>,
    links: List<SeatLink>,
    role: Role,
    game: String = "",
    guide: Guide = Guide(),
    orders: HandOrders? = null,
    onlookers: List<SeatLink> = emptyList(),
    pencil: ((Seat) -> Pencil)? = null,
) {
    // A new game brings new links, and what follows one game's links must not outlive them
    key(links) {
        CompositionLocalProvider(LocalWording provides LocalWording.current.copy(names = players.map { it.name })) {
            LinkedTable(players, links, role, game, guide, orders, onlookers, pencil)
        }
    }
}

@Composable
private fun LinkedTable(players: List<Player>, links: List<SeatLink>, role: Role, game: String, guide: Guide, orders: HandOrders?, onlookers: List<SeatLink>, pencil: ((Seat) -> Pencil)?) {
    val snapshots = links.associate { it.seat to it.snapshots.collectAsState(initial = null).value }
    val returning = role is Role.Guest && role.returning
    // With no line there is nothing to offer, and what is offered once it is back is offered afresh
    val settled = snapshots.mapValues { (_, snapshot) -> settled(snapshot.takeUnless { returning }) }
    // The table is drawn as the first seat here sees it. Several seats are here only for a game that shows every seat the same
    val shown = snapshots[links.first().seat]
    val others = onlookers.map { it.snapshots.collectAsState(initial = null).value?.view ?: return }
    val open = shown?.view?.seenAlsoBy(others)
    val peeked = shown?.view?.peeked
    val peek = rememberPeek(hides = open != peeked)
    val hidden = peek?.isOpen == false

    // What can be played would tell of the cards it can be played with
    fun openly(moves: List<Move>) = if (!hidden) moves else if (onlookers.isEmpty()) moves.filterNot { shown?.view?.isSecret(it) == true } else emptyList()

    val over = shown?.outcome != null
    val resultDue by produceState(initialValue = false, over) {
        if (over) {
            delay(if (shown.view.hasBoard || shown.view.piles.any { it.isWhole }) BOARD_MILLIS else LAST_PLAY_MILLIS)
            value = true
        }
    }
    var leaving by rememberSaveable { mutableStateOf(false) }
    var reading by rememberSaveable { mutableStateOf(false) }
    var noting by rememberSaveable(hidden) { mutableStateOf(false) }
    var order by remember { mutableStateOf(orders?.get(game)) }

    BackHandler {
        when (role) {
            // A game that is over, or whose table has yet to arrive, has nothing to lose
            is Role.OnePhone -> if (shown != null && !over) leaving = true else role.onLeave()

            // The table outlives its games, and the lobby asks before it closes
            is Role.Host -> if (over) role.onLobby() else leaving = true

            // The others may be waiting on its seat
            is Role.Guest -> leaving = true
        }
    }

    if (shown != null) {
        KeepScreenOn()

        Box(Modifier.fillMaxSize()) {
            GameTable(
                TableUi(
                    view = if (hidden) checkNotNull(open) else checkNotNull(peeked).keptFrom(onlookers.map { it.seat }.zip(others).toMap().filterKeys { it in shown.toAct }),
                    seats = players.map { SeatUi(it.seat, it.name, toAct = it.seat in shown.toAct, here = it.seat in snapshots, it.away) },
                    moves = settled.mapValues { openly(it.value.moves) },
                    // A game that is over has its own say of what comes next
                    holdup = if (over) null else holdup(role, players, shown.toAct, here = snapshots.keys, onWayOut = { leaving = true }),
                    live = settled.mapValues { openly(it.value.live) },
                    peek = peek,
                    timer = shown.timer,
                ),
                onMove = { seat, move ->
                    settled.getValue(seat).onMove(move)
                    // A seat's look at its own secrets is over with the move it was for
                    if (onlookers.isEmpty()) peek?.end()
                    snapshots[seat]?.let { seen -> links.first { it.seat == seat }.play(move, seen.version) }
                },
                Modifier.insideRail(),
                onHowToPlay = { reading = true }.takeUnless { guide.isEmpty },
                order ?: if (shown.view.bySuit) HandOrder.SUIT else HandOrder.RANK,
                onOrder = orders?.let { kept ->
                    {
                        order = it
                        kept[game] = it
                    }
                },
                onNotebook = { noting = true }.takeIf { pencil != null && shown.view.notebook != null && !hidden },
            )

            shown.outcome?.takeIf { resultDue }?.let { outcome ->
                // No one seat is the player of a phone that is shared, even while it shows one seat's view
                GameOver(outcome, players, mine = if (role is Role.OnePhone) emptySet() else snapshots.keys, said = shown.view.notice) { WhatNext(role, onLeave = { leaving = true }) }
            }
        }
    }

    if (leaving) {
        Leaving(role, over, onStay = { leaving = false })
    }
    val notebook = shown?.view?.notebook
    if (noting && notebook != null && pencil != null) {
        Notebook(notebook, players.map { SeatUi(it.seat, it.name, toAct = false, here = it.seat in snapshots) }, pencil(links.first().seat), onClose = { noting = false })
    }
    if (reading) {
        HowToPlay(game, guide, onClose = { reading = false })
    }
}

/** The lost line that keeps the player here from playing on: their own, or on the host's phone a guest's. */
@Composable
private fun holdup(role: Role, players: List<Player>, toAct: Set<Seat>, here: Set<Seat>, onWayOut: () -> Unit): Holdup? = when {
    role is Role.Guest && role.returning -> Holdup(stringResource(R.string.reconnecting), stringResource(R.string.leave), onWayOut)

    // Not while the host has a move of its own to make, which is what it should be looking at
    role is Role.Host && here.none { it in toAct } && players.any { it.away && it.seat in toAct } -> Holdup(words = null, stringResource(R.string.over_lobby), onWayOut)

    else -> null
}

@Composable
internal fun Leaving(role: Role, over: Boolean, onStay: () -> Unit) {
    val stay = stringResource(if (over) R.string.stay else R.string.table_stay)

    when (role) {
        is Role.OnePhone -> LeaveDialog(
            title = stringResource(R.string.table_leave_title),
            text = stringResource(R.string.table_leave_text),
            stay = stay,
            leave = stringResource(R.string.leave),
            onStay = onStay,
            onLeave = role.onLeave,
        )

        is Role.Host -> LeaveDialog(
            title = stringResource(R.string.table_end_title),
            text = stringResource(R.string.table_end_text),
            stay = stay,
            leave = stringResource(R.string.close_table),
            onStay = onStay,
            onLeave = role.onLeave,
            instead = stringResource(R.string.over_lobby),
            onInstead = {
                onStay()
                role.onLobby()
            },
        )

        is Role.Guest -> LeaveDialog(
            title = stringResource(R.string.leave_title, role.host),
            // A host keeps a seat only through the game it was dealt into
            text = stringResource(R.string.table_guest_leave_text).takeUnless { over },
            stay = stay,
            leave = stringResource(R.string.leave),
            onStay = onStay,
            onLeave = role.onLeave,
        )
    }
}

/** A seat's [moves], those of them that are [live], and what is to be told of one it makes. */
private class Settled(val moves: List<Move>, val live: List<Move>, val onMove: (Move) -> Unit)

/** A new move can be touched once it has been on screen a moment, so that a tap already on its way lands on nothing, or at once in a game with no choices. */
@Composable
private fun settled(snapshot: Snapshot?): Settled {
    val scope = rememberCoroutineScope()
    var offered by remember(snapshot == null) { mutableStateOf(Offered()) }
    var seen by remember(snapshot == null) { mutableIntStateOf(Offered.NONE) }
    var glimpsed by remember(snapshot == null) { mutableIntStateOf(Offered.NONE) }
    val now = if (snapshot == null) offered else offered.then(snapshot.offeredSince, snapshot.moves, snapshot.raced)

    SideEffect { offered = now }

    LaunchedEffect(snapshot == null, now.offer) {
        // Not cut short by the next offer, or moves in a game of quick ones would never settle
        scope.launch {
            delay(GLIMPSE_MILLIS)
            glimpsed = now.offer
            delay(SETTLE_MILLIS - GLIMPSE_MILLIS)
            seen = now.offer
        }
    }

    val live = if (snapshot?.view?.hasChoices == false) now.moves else now.live(seen) { glimpsed }

    return Settled(now.moves, live, onMove = { offered = offered.making(it) })
}

/** How the game ended. What it [said] comes first, since only the game knows what its result means. */
@Composable
private fun GameOver(outcome: Outcome, players: List<Player>, mine: Set<Seat>, said: Notice?, next: @Composable () -> Unit) {
    val ordinals = stringArrayResource(R.array.places)

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f)).safeDrawingPadding().padding(24.dp), contentAlignment = Alignment.Center) {
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(24.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                // What to do next stays in view under it, however long it is
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.over_title), style = MaterialTheme.typography.headlineSmall)

                    if (said != null) {
                        Text(said.about(players.firstOrNull { it.seat == said.seat }?.name, LocalWording.current), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    }

                    outcome.places.forEachIndexed { place, seats ->
                        val names = players.filter { it.seat in seats }.joinToString { it.name }
                        // A place past the last one there is a word for is given as its number
                        val ordinal = ordinals.getOrElse(place) { (place + 1).toString() }

                        Text(
                            stringResource(R.string.over_place, ordinal, names),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (seats.any { it in mine }) FontWeight.Bold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) { next() }
            }
        }
    }
}

@Composable
private fun WhatNext(role: Role, onLeave: () -> Unit) {
    when (role) {
        is Role.OnePhone -> Choices(R.string.over_again, role.onPlayAgain, R.string.over_done to role.onLeave)
        is Role.Host -> Choices(R.string.over_again, role.onPlayAgain, R.string.over_lobby to role.onLobby, R.string.vote to role.onVote)

        is Role.Guest -> {
            Text(if (role.returning) stringResource(R.string.reconnecting) else stringResource(R.string.lobby_waiting, role.host), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            OutlinedButton(onClick = onLeave) { Text(stringResource(R.string.leave)) }
        }
    }
}

@Composable
private fun Choices(main: Int, onMain: () -> Unit, vararg others: Pair<Int, () -> Unit>) {
    Buttons(alignment = Alignment.CenterHorizontally) {
        for ((other, onOther) in others) {
            OutlinedButton(onClick = onOther) { Text(stringResource(other)) }
        }
        Button(onClick = onMain) { Text(stringResource(main)) }
    }
}
