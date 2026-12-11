package com.sqftware.gamenight.ui.table

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.width
import com.sqftware.gamenight.table.PileId
import com.sqftware.gamenight.table.PileView
import kotlinx.coroutines.delay

/** How long a piece stays where it was dropped for the host to say that it may lie there. */
private const val DROPPED_MILLIS = 1_000L

/** The piece being dragged, if one is: the one of [pile] that moves, so far [by] now. */
class Drag {
    var pile: PileId? by mutableStateOf(null)
    var by: Offset by mutableStateOf(Offset.Zero)
    var isDropped: Boolean by mutableStateOf(false)

    fun putBack() {
        pile = null
        by = Offset.Zero
        isDropped = false
    }
}

/** Lets a piece of any of [piles], which lie on a board of this [size], the farthest first, be dragged as well as touched: it is picked as it is dragged off, and goes where it is dropped, if it can. Where they may be too [small][isSmall] to hit, one is also hit from as near as it can be touched. */
@Composable
fun Modifier.dragging(drag: Drag, piles: List<Pair<PileView, DpRect>>, size: DpSize, touches: Map<PileId, Touch>, isSmall: Boolean = false): Modifier {
    val now by rememberUpdatedState(touches)

    LaunchedEffect(drag.isDropped) {
        if (drag.isDropped) {
            delay(DROPPED_MILLIS)
            drag.putBack()
        }
    }

    return pointerInput(drag, size) {
        fun touchable(box: DpRect): Rect = with(box.toRect()) {
            val least = viewConfiguration.minimumTouchTargetSize.toSize()
            val (across, down) = maxOf(0f, least.width - width) / 2 to maxOf(0f, least.height - height) / 2

            Rect(left - across, top - down, right + across, bottom + down)
        }

        // What stands in front of something is out of the way of it
        fun under(at: Offset, isSought: (Touch?) -> Boolean): Pair<PileView, DpRect>? {
            val hit = piles.filter { (_, box) -> at in box.toRect() }
            fun nearby() = piles.filter { (pile, box) -> isSmall && isSought(now[pile.id]) && at in touchable(box) }.minByOrNull { (_, box) -> (box.toRect().center - at).getDistance() }

            return hit.lastOrNull { (pile, _) -> isSought(now[pile.id]) } ?: nearby() ?: hit.lastOrNull()
        }

        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val (pile, box) = under(down.position) { it is Touch.Pieces } ?: return@awaitEachGesture
            val moves = now[pile.id].mover(pile)
            fun touch() = (now[pile.id] as? Touch.Pieces)?.takeIf { it.offer.canTouch(pile.id, moves) }

            // Until it can be, it may still be too soon
            var last = awaitTouchSlopOrCancellation(down.id) { change, _ -> if (touch() != null) change.consume() } ?: return@awaitEachGesture
            val picked = touch()?.takeUnless { it.offer.isPicked(pile.id, moves) }
            picked?.onTouch?.invoke(moves)
            drag.putBack()
            drag.pile = pile.id
            drag.by = last.position - down.position

            val isDropped = drag(last.id) { change ->
                drag.by += change.positionChange()
                last = change
                change.consume()
            }
            // A slip over a tower is no drag to what is behind it
            val isSlip = last.position in box.toRect() && drag.by.getDistance() < box.width.toPx() / 2
            val on = if (!isDropped) null else if (isSlip) pile else under(last.position) { it is Touch.Whole }?.first
            val to: (() -> Unit)? = when (val found = now[on?.id]) {
                is Touch.Whole -> found.onTouch
                is Touch.Pieces if on != null && found.offer.swap(on.id, on.pieces.lastIndex) != null -> { { found.onTouch(on.pieces.lastIndex) } }
                else -> null
            }

            if (to == null) {
                drag.putBack()
                // Dropped where it was, it was only touched
                if (picked != null && on != pile) touch()?.onTouch?.invoke(moves)
            } else {
                drag.isDropped = true
                to()
            }
        }
    }
}
