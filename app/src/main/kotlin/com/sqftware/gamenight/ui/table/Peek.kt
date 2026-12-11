package com.sqftware.gamenight.ui.table

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.sqftware.gamenight.R
import com.sqftware.gamenight.table.PiecePlace
import com.sqftware.gamenight.table.PilePlace
import com.sqftware.gamenight.table.PileView
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.TableView
import kotlinx.coroutines.delay

internal val PeekSize = 48.dp

/** With none of the faces in a pile of one of [theirs] that its own player, who is about to be handed this screen, may not see. */
fun TableView.keptFrom(theirs: Map<Seat, TableView>): TableView = copy(
    piles = piles.map { pile ->
        val own = theirs[pile.id.seat] ?: return@map pile

        pile.copy(pieces = pile.pieces.mapIndexed { position, card -> card.takeIf { own[PiecePlace(pile.id, position)] != null } })
    },
)

/** What everyone may see: the faces that [others] are shown too, no secrets, and a notebook that is blank. */
fun TableView.seenAlsoBy(others: List<TableView>): TableView =
    copy(
        piles = piles.map { it.seenAlsoBy(others) },
        facts = if (others.isEmpty()) facts else facts.filterNot { it.isSecret },
        notebook = if (others.isEmpty()) notebook else notebook?.run { copy(lines = lines.map { it.copy(marks = emptyList()) }) },
    )

private fun PileView.seenAlsoBy(others: List<TableView>): PileView {
    // Whether there is anything in a hole may be a secret too
    if (place is PilePlace.Cell && pieces.isEmpty()) return others.firstNotNullOfOrNull { other -> other.piles.find { it.id == id && it.pieces.isNotEmpty() } } ?: this

    val seen = pieces.mapIndexed { position, piece -> others.fold(piece) { seen, other -> seen?.seenAlsoAs(other[PiecePlace(id, position)]) } }

    // How many are alike would tell which they are
    return copy(pieces = seen, counts = if (seen == pieces) counts else emptyList())
}

/** A look at cards that lie face down, since others see this screen: it lasts while its button is held, or from one tap on it to the next. */
class Peek(val isOpen: Boolean, val presses: MutableInteractionSource, val toggle: () -> Unit, val end: () -> Unit)

/** The look it takes to see what this screen [hides] from the others, if anything. */
@Composable
fun rememberPeek(hides: Boolean): Peek? {
    val presses = remember { MutableInteractionSource() }
    val pressed by presses.collectIsPressedAsState()
    // One kept open ends once nothing is hidden: by then everyone looks on, and nobody has asked to see there what is dealt next
    var kept by remember(hides) { mutableStateOf(false) }

    // Nor is it to be seen among the recent apps, or by whoever next picks up the phone
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { kept = false }

    return Peek(isOpen = kept || pressed, presses, toggle = { kept = !kept }, end = { kept = false }).takeIf { hides }
}

@Composable
fun PeekButton(peek: Peek, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    // A tap meant to hide the last player's hand must not show the next one's
    val settled by produceState(initialValue = false) {
        delay(SETTLE_MILLIS)
        value = true
    }

    Box(
        modifier
            .size(PeekSize)
            .clip(CircleShape)
            .background(if (peek.isOpen) colors.secondaryContainer else colors.primary)
            .combinedClickable(peek.presses, ripple(), enabled = settled, role = Role.Button, onLongClick = peek.end, onClick = peek.toggle),
        Alignment.Center,
    ) {
        Icon(
            painterResource(if (peek.isOpen) R.drawable.ic_hide else R.drawable.ic_show),
            stringResource(if (peek.isOpen) R.string.table_hide else R.string.table_show),
            tint = if (peek.isOpen) colors.onSecondaryContainer else colors.onPrimary,
        )
    }
}
