package com.sqftware.gamenight.ui.table

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.sqftware.gamenight.R
import com.sqftware.gamenight.table.Move
import com.sqftware.gamenight.table.Offer

private val Rows = listOf("QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM")

private val KeyHeight = 42.dp
private val KeyGap = 4.dp

const val TYPED_TAG = "typed"

fun keyTag(key: Char) = "key:$key"

/**
 * Keys to call a letter or to type with. They are the table's own and not the device's, which would suggest words to whoever is to
 * find them, and learn those that are secret.
 */
@Composable
fun Keyboard(offer: Offer, onKey: (Char) -> Unit) {
    val typed = offer.typed

    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(KeyGap), Alignment.CenterHorizontally) {
        TypedLine(typed)
        for (row in Rows) {
            // For its keys to be as wide as those over them
            Row(Modifier.fillMaxWidth(if (row.length == 9) 0.9f else 1f), Arrangement.spacedBy(KeyGap)) {
                val isLast = row == Rows.last()

                if (isLast) Key(' ', "␣", stringResource(R.string.key_space), typed?.spaced == true, onKey, 1.5f)
                for (letter in row) {
                    Key(letter, "$letter", "$letter", typed != null || offer.keys[letter]?.let(offer::isLive) == true, onKey)
                }
                if (isLast) Key(Offer.BACK, "⌫", stringResource(R.string.key_back), typed != null, onKey, 1.5f)
            }
        }
    }
}

@Composable
private fun RowScope.Key(key: Char, label: String, words: String, isLive: Boolean, onKey: (Char) -> Unit, width: Float = 1f) {
    Box(
        Modifier
            .weight(width)
            .height(KeyHeight)
            .alpha(if (isLive) 1f else 0.3f)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(isLive, role = Role.Button) { onKey(key) }
            .testTag(keyTag(key))
            .semantics { contentDescription = words },
        Alignment.Center,
    ) {
        Text(label, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}

/** What is typed so far, in room that is kept for it. */
@Composable
fun TypedLine(typed: Move.Write?) = Box(Modifier.height(36.dp), Alignment.Center) {
    if (typed == null) return@Box

    Text(
        typed.line,
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).testTag(TYPED_TAG).semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.15.em,
        lineHeight = 1.2.em,
        textAlign = TextAlign.Center,
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 22.sp),
    )
}
