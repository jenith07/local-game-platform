package com.sqftware.gamenight.ui.visit

import androidx.activity.compose.BackHandler
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.sqftware.gamenight.R
import com.sqftware.gamenight.platform.OpenTable
import com.sqftware.gamenight.platform.Parting
import com.sqftware.gamenight.ui.Buttons
import com.sqftware.gamenight.ui.KeepScreenOn
import com.sqftware.gamenight.ui.Message
import com.sqftware.gamenight.wordsFor

/** The moment between asking for a seat at [table] and being given one. */
@Composable
fun JoiningScreen(table: OpenTable, onLeave: () -> Unit) {
    val words = LocalResources.current.wordsFor(table)

    BackHandler(onBack = onLeave)
    KeepScreenOn()

    Message {
        CircularProgressIndicator()
        Text(stringResource(R.string.joining, words.table), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        OutlinedButton(onClick = onLeave) { Text(stringResource(R.string.cancel)) }
    }
}

/** Why this phone is not, or is no longer, at [table], with a way back to a seat it may still have there. */
@Composable
fun PartedScreen(table: OpenTable, why: Parting, onRejoin: () -> Unit, onLeave: () -> Unit) {
    val words = LocalResources.current.wordsFor(table)

    BackHandler(onBack = onLeave)

    Message {
        val (said, advice) = when (why) {
            Parting.FULL -> stringResource(R.string.parted_full, words.startingTable) to null
            Parting.UNDER_WAY -> stringResource(R.string.parted_under_way, words.table) to stringResource(R.string.parted_under_way_advice, words.host)
            Parting.OTHER_VERSION -> stringResource(R.string.parted_other_version, words.host) to stringResource(R.string.parted_other_version_advice)
            Parting.ENDED -> stringResource(R.string.parted_ended, words.startingHost) to null
            Parting.LOST -> stringResource(R.string.parted_lost, words.table) to stringResource(if (table.far) R.string.parted_lost_far_advice else R.string.parted_lost_advice, words.host)
            Parting.UNREACHABLE -> stringResource(R.string.parted_unreachable, words.table) to stringResource(if (table.far) R.string.parted_unreachable_far_advice else R.string.parted_unreachable_advice, words.host)
            Parting.OLD_INVITE -> stringResource(R.string.parted_old_invite) to stringResource(R.string.parted_old_invite_advice, words.host)
        }

        Text(said, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        advice?.let {
            Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }

        if (why == Parting.LOST) {
            Buttons(alignment = Alignment.CenterHorizontally) {
                OutlinedButton(onClick = onLeave) { Text(stringResource(R.string.leave)) }
                Button(onClick = onRejoin) { Text(stringResource(R.string.parted_rejoin)) }
            }
        } else {
            Button(onClick = onLeave) { Text(stringResource(R.string.parted_ok)) }
        }
    }
}
