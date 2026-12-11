package com.sqftware.gamenight.ui.table

import android.icu.text.ListFormatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.sqftware.gamenight.R
import com.sqftware.gamenight.table.CardColor
import com.sqftware.gamenight.table.Move
import com.sqftware.gamenight.table.Offer
import com.sqftware.gamenight.table.PieceKind
import com.sqftware.gamenight.table.PileId
import com.sqftware.gamenight.table.PileLayout
import com.sqftware.gamenight.table.PilePlace
import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.TableView
import com.sqftware.gamenight.table.isNamed
import com.sqftware.gamenight.ui.LocalWording
import com.sqftware.gamenight.ui.pieces.ink
import com.sqftware.gamenight.ui.pieces.look
import com.sqftware.gamenight.ui.theme.LocalTableColors

/** A seat's name, marked while the table waits on it. A [partner]'s stands out from the others'. */
@Composable
fun SeatName(seat: SeatUi, partner: Boolean = false) {
    Row(Modifier.alpha(if (seat.away) 0.7f else 1f), Arrangement.spacedBy(Gap), Alignment.CenterVertically) {
        if (seat.toAct) {
            val waiting = waitingWords(listOf(seat))

            Box(Modifier.size(8.dp).clip(CircleShape).background(LocalTableColors.current.playable).semantics { contentDescription = waiting })
        }

        Text(
            seat.name,
            if (partner) Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.secondary).padding(horizontal = 10.dp) else Modifier,
            color = if (partner) MaterialTheme.colorScheme.onSecondary else Color.Unspecified,
            style = MaterialTheme.typography.seatName,
            fontWeight = if (seat.toAct) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(SmallestName, MaterialTheme.typography.seatName.fontSize, 0.5.sp),
        )
    }
}

/** A name shrinks to this before it is cut short. */
private val SmallestName = 11.sp

/** A seat played elsewhere, by name, which is kept [clear] of the table's corner, over what the table keeps of it in so many [lines], across that [share] of its width. It is touched to point at it, if it can be. */
@Composable
fun FarSeat(seat: SeatUi, view: TableView, lines: Int, share: Float, clear: Modifier, onPoint: (() -> Unit)?, modifier: Modifier) {
    val away = stringResource(R.string.table_away).takeIf { seat.away }
    val partner = stringResource(R.string.table_partner).takeIf { seat.seat in view.partners }

    val ring = if (onPoint == null) Modifier else Modifier.ringed(Ring, LocalTableColors.current.playable, corner = 12.dp).padding(horizontal = 8.dp)

    Column(modifier.testTag(seatTag(seat.seat)).then(if (onPoint == null) Modifier else Modifier.clickable(onClick = onPoint)), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(clear.then(ring)) { SeatName(seat, partner != null) }
        SmallPrint(listOfNotNull(away, partner) + view.factsOf(seat.seat), Modifier.fillMaxWidth(share), lines = lines)
    }
}

/** The room of so many [lines], kept even with nothing to say, so that nothing shifts as that changes. Each of the [facts] has its own where they allow. It shrinks, to more lines than that, before it is cut short. */
@Composable
fun SmallPrint(facts: List<String>, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Center, lines: Int = 1) {
    val style = MaterialTheme.typography.smallPrint
    val wording = LocalWording.current

    Text(
        facts.map(wording::of).joinToString(if (facts.size <= lines) "\n" else "$UNBROKEN· "),
        modifier.height(style.height() * lines),
        style = style.copy(lineHeight = 1.15.em),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = align,
        overflow = TextOverflow.Ellipsis,
        autoSize = WholeFacts(style.fontSize),
    )
}

/** As large as [largest] while every line ends between facts. Compose's own sizing would sooner break one in two than shrink it. */
private data class WholeFacts(private val largest: TextUnit) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit =
        generateSequence(largest.value) { it - 0.5f }.first { it <= SMALLEST / fontScale || performLayout(constraints, text, it.sp).isWhole }.sp

    private val TextLayoutResult.isWhole: Boolean get() {
        val last = lineCount - 1

        return !hasVisualOverflow && !isLineEllipsized(last) && (0 until last).all { layoutInput.text[getLineEnd(it) - 1] in " \n" }
    }

    private companion object {
        const val SMALLEST = 5f
    }
}

/** Seats narrower than this have what they can say over their names, so many words to a line. */
private val Narrow = 240.dp
private const val NARROW_WORDS = 2

/** How far in from a button's sides its words are, from where there is little room to where there is enough, and how small words may be drawn for the sake of it. */
private val ButtonMargin = 4.dp..14.dp
private const val SMALLER = 0.75f
private val ButtonWidth = 56.dp

/** A seat played here, by name after its [mark], with what it is told and what it can do through [onMove], once it has chosen any bid through [onChoose] or typed through [onKey]. Its facts are left out where its lane has them. */
@Composable
fun ControlRow(seat: SeatUi, ui: TableUi, offer: Offer, onMove: (Move) -> Unit, onChoose: (Move) -> Unit, onKey: (Char) -> Unit, hasFacts: Boolean, modifier: Modifier = Modifier, mark: @Composable () -> Unit = {}) = AmongTheCards {
    val shared = ui.seats.count { it.here } > 1
    // On a phone everyone plays around, a seat that only turns cards has its deck as near as any button, but one that has come to turn a piece on a board may not know to
    val controlled = !shared || !offer.onlyTurns || ui.view.hasBoard && !offer.isEmpty

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = maxWidth
        val narrow = width < Narrow
        val line = (width - if (ui.peek == null) 0.dp else PeekSize) * 4 / 5
        val wording = LocalWording.current
        val bidding = offer.bids[offer.bid]
        val says = offer.says.map { Press(wording.of(it.word), offer, it, onMove, lesser = offer.picks || bidding != null || ui.view.hasKeyboard || offer.write != null) }
        val others = presses(seat, ui, offer, onMove) + listOfNotNull(bidding?.let { Press(wording.of(it.word), offer, it, onMove) })
        val inline = !narrow && fits(says + others, line)

        // Seats side by side on one phone say their words over their names, and do so in every hand, as a seat that bids does in every round, and one with secrets in every turn
        Column(Modifier.keepingHeight(shared || bidding != null || ui.view.piles.any { it.secret.isNotEmpty() }, during = ui.view.sheet != null), if (hasFacts) Arrangement.SpaceBetween else Arrangement.Bottom) {
            if (hasFacts) {
                SmallPrint(ui.view.factsOf(seat.seat), Modifier.fillMaxWidth(), TextAlign.Start, lines = if (narrow) 2 else 1)
            }

            Column {
                // Over the row, whose foot stays where it is: a finger may be holding the button there that brings these up
                when {
                    narrow -> says.chunkedFromLast(NARROW_WORDS).forEach { Buttons(it, width, Modifier.fillMaxWidth()) }
                    !inline -> Words(offer, onMove)
                }
                BidPicker(offer, width, onChoose)
                if (ui.view.hasKeyboard) Keyboard(offer, onKey) else if (ui.view.piles.any { it.kind == PieceKind.LETTER_DIE }) TypedLine(offer.typed)

                Row(Modifier.height(56.dp), Arrangement.spacedBy(Gap), Alignment.CenterVertically) {
                    ui.peek?.let { PeekButton(it, Modifier.align(Alignment.Bottom)) }
                    Column(Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Gap), verticalAlignment = Alignment.CenterVertically) {
                            mark()
                            SeatName(seat)
                        }
                        if (controlled) {
                            Hint(hint(seat, ui, offer))
                        }
                    }
                    if (controlled) {
                        Buttons(if (inline) says + others else others, line)
                    }
                }
            }
        }
    }
}

/** In lines of [size], of which only the first may be short. */
private fun <T> List<T>.chunkedFromLast(size: Int): List<List<T>> = asReversed().chunked(size) { it.reversed() }.asReversed()

/** More words to say than fit beside a name. */
@Composable
private fun Words(offer: Offer, onMove: (Move) -> Unit) {
    // Drawn smaller than they can be touched, to take as few lines as they can from the cards
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(Gap, Alignment.CenterHorizontally), Arrangement.spacedBy(Gap)) {
            for (say in offer.says) {
                FilledTonalButton(onClick = { onMove(say) }, Modifier.widthIn(min = 42.dp).testTag(buttonTag(say)), offer.isLive(say), colors = ButtonDefaults.filledTonalButtonColors().of(say.color), contentPadding = PaddingValues(horizontal = 10.dp)) { Text(LocalWording.current.of(say.word)) }
            }
        }
    }
}

/** It shrinks before it takes more than its row has left for it. */
@Composable
private fun Hint(words: String) {
    val style = MaterialTheme.typography.hint

    Text(
        words,
        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        style = style.copy(lineHeight = 1.2.em),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = style.fontSize),
    )
}

@Composable
private fun hint(seat: SeatUi, ui: TableUi, offer: Offer): String {
    val waitingOn = ui.seats.filter { it.toAct }
    val touchesPiles = offer.touchesPiles && offer.pick == null
    // Of all it is offered, as what it is to do is the same in the moment before it can be touched
    val moves = ui.moves[seat.seat].orEmpty()
    val flipped = moves.filterIsInstance<Move.Flip>().map { it.from }
    val turn = ui.view.piles.firstOrNull { it.id in flipped }?.kind?.look?.turn
    val taken = moves.filterIsInstance<Move.Take>().map { it.from }
    val choice = ui.view.piles.firstOrNull { it.place is PilePlace.Cell && it.id in taken }?.kind?.look?.pick

    return when {
        ui.holdup?.words != null -> ui.holdup.words
        seat.toAct && ui.peek?.isOpen == false && moves.isEmpty() -> stringResource(R.string.table_peek)
        seat.toAct && ui.view.ask.isNotEmpty() -> LocalWording.current.of(ui.view.ask)
        offer.points.isNotEmpty() -> stringResource(R.string.table_point)
        offer.ready.isNotEmpty() && offer.played == null -> stringResource(R.string.table_tap)
        offer.score != null -> ""
        seat.toAct && offer.scores.isNotEmpty() -> stringResource(if (offer.keeps) R.string.table_keep_or_score else R.string.table_score_hint)
        // Until a pick is a whole play there is nothing to press, which a player new to the table should not have to guess
        offer.picks -> if (offer.ready.isEmpty()) stringResource(if (touchesPiles) R.string.table_pick_or_tap_pile else ui.view.piles.first { it.id in offer.sources }.kind.look.pick) else ""
        seat.toAct && offer.turns.isNotEmpty() && turn != null -> stringResource(turn)
        seat.toAct && offer.turns.isNotEmpty() && null !in offer.turns -> stringResource(R.string.table_tap_named, oneOf(offer.turns.filterNotNull()))
        seat.toAct && choice != null -> stringResource(choice)
        seat.toAct && !offer.isEmpty -> stringResource(if (touchesPiles || offer.turns.isNotEmpty()) R.string.table_tap_pile else R.string.table_your_turn)
        // A seat to act is waited on itself, even in the moment before what it is offered can be touched
        seat.toAct || waitingOn.isEmpty() -> ""
        else -> waitingWords(waitingOn)
    }
}

@Composable
private fun oneOf(names: List<String>): String =
    ListFormatter.getInstance(LocalConfiguration.current.locales[0], ListFormatter.Type.OR, ListFormatter.Width.WIDE).format(names)

/** As tall as it has been at its tallest while that was [kept], so that the cards beside it stay where they are as what it holds comes and goes, for as long as [during] is the same. */
@Composable
private fun Modifier.keepingHeight(kept: Boolean, during: Any): Modifier {
    val tallest = remember(during) { intArrayOf(0) }

    return layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(minHeight = constraints.constrainHeight(tallest[0])))
        if (kept) tallest[0] = placeable.height

        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
}

/** A button that does something, which may be the [lesser] choice. One that names a [color] is in it. */
private class Press(val words: String, val lesser: Boolean, val tag: String = "", val live: Boolean = true, val color: CardColor? = null, val onClick: () -> Unit) {
    constructor(words: String, offer: Offer, move: Move, onMove: (Move) -> Unit, lesser: Boolean = false) : this(words, lesser, buttonTag(move), offer.isLive(move), (move as? Move.Say)?.color, { onMove(move) })
}

private fun ButtonColors.of(color: CardColor?): ButtonColors =
    if (color == null) this else copy(containerColor = color.ink, contentColor = if (color == CardColor.YELLOW) Color.Black else Color.White)

/** What a seat can do besides saying a word. Beside cards to pick, taking a pile is the lesser choice. With none, it is all there is to do, and says so. */
@Composable
private fun presses(seat: SeatUi, ui: TableUi, offer: Offer, onMove: (Move) -> Unit): List<Press> = buildList {
    offer.write?.let { write ->
        val written = offer.written?.takeIf(offer::isLive)

        add(Press(LocalWording.current.of(write.word), lesser = false, buttonTag(write.copy(text = "")), live = written != null) { written?.let(onMove) })
    }
    offer.pressed.forEach { add(Press(ui.view.taking(it), offer, it, onMove, lesser = offer.picks)) }
    offer.played?.let { add(Press(ui.playing(it, seat.seat), offer, it, onMove)) }
    offer.rolling?.let { add(Press(stringResource(R.string.table_roll), offer, it, onMove, lesser = offer.score != null)) }
    offer.score?.let { add(Press(stringResource(R.string.table_score, it.points), offer, it, onMove)) }
    offer.onlyTurn?.let { add(Press(ui.view.turning(it), offer, it, onMove)) }
    ui.holdup?.let { add(Press(it.wayOut, lesser = true, onClick = it.onWayOut)) }
}

@Composable
private fun widths(presses: List<Press>): List<Dp> {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge

    return with(LocalDensity.current) { presses.map { measurer.measure(it.words, style).size.width.toDp() } }
}

private fun between(presses: List<Press>): Dp = Gap * (presses.size - 1)

/** Whether the words of [presses] can be read on one line in so much [room]. */
@Composable
private fun fits(presses: List<Press>, room: Dp): Boolean =
    widths(presses).fold(between(presses)) { sum, words -> sum + words * SMALLER + ButtonMargin.start * 2 } <= room

/** [presses] on one line, so that the cards stay where they are as these change. Short of [room], their margins shrink, and then their words. */
@Composable
private fun Buttons(presses: List<Press>, room: Dp, modifier: Modifier = Modifier) {
    if (presses.isEmpty()) return

    val widths = widths(presses)
    val margin = ((room - widths.fold(between(presses), Dp::plus)) / (presses.size * 2)).coerceIn(ButtonMargin)
    val largest = MaterialTheme.typography.labelLarge.fontSize

    // From the right, so that the last stay put as others come and go
    Row(modifier.widthIn(max = room), Arrangement.spacedBy(Gap, Alignment.End), Alignment.CenterVertically) {
        presses.zip(widths) { press, words ->
            // As much of the line as its words need of it, so that all of them shrink alike
            val fit = Modifier.testTag(press.tag).weight((words + margin * 2).value, fill = false).widthIn(min = ButtonWidth)
            val margins = PaddingValues(horizontal = margin)
            val label: @Composable RowScope.() -> Unit = { Text(press.words, softWrap = false, maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = largest)) }

            if (press.lesser) OutlinedButton(press.onClick, fit, press.live, contentPadding = margins, content = label) else Button(press.onClick, fit, press.live, colors = ButtonDefaults.buttonColors().of(press.color), contentPadding = margins, content = label)
        }
    }
}

fun seatTag(seat: Seat) = "seat:${seat.index}"

fun buttonTag(move: Move) = "button:$move"

@Composable
private fun TableView.taking(take: Move.Take) = take.word?.let(LocalWording.current::of) ?: stringResource(if (take.to.seat == null) R.string.table_move else R.string.table_take, named(take.from)).trim()

@Composable
private fun TableUi.playing(play: Move.Play, by: Seat): String = play.word?.let(LocalWording.current::of) ?: when {
    // From one pile of a seat's own to another, cards are laid out rather than played
    play.to.seat == by && play.from.seat == by && view.pile(play.to)?.place != PilePlace.InMiddle -> stringResource(R.string.table_lay, view.named(play.to)).trim()
    else -> destination(play, by)?.let { stringResource(R.string.table_play_to, it) } ?: stringResource(R.string.table_play)
}

/** What a button calls the pile that cards are played to [by] a seat, if it has anything on screen to call it by. */
fun TableUi.destination(play: Move.Play, by: Seat): String? {
    val pile = view.pile(play.to)?.takeIf { it.place != PilePlace.InMiddle }

    // Every seat's pile goes by the same name, so another seat's is told by whose it is
    return pile?.let { seats.firstOrNull { it.seat == play.to.seat && it.seat != by }?.name ?: view.named(play.to).takeIf { pile.isNamed } }
}

/** A card turned into a hand is drawn. */
@Composable
private fun TableView.turning(turn: Move.Flip) = turn.word?.let(LocalWording.current::of) ?: stringResource(if (pile(turn.to)?.layout == PileLayout.SPREAD) R.string.table_draw else R.string.table_turn)

private fun TableView.pile(id: PileId) = piles.firstOrNull { it.id == id }

/** What the game calls a pile, as the name reads inside a sentence. */
private fun TableView.named(id: PileId) = pile(id)?.label.orEmpty().lowercase()
