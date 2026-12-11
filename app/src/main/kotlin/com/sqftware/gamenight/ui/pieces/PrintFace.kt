package com.sqftware.gamenight.ui.pieces

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalResources
import com.sqftware.gamenight.R
import com.sqftware.gamenight.table.Deck
import com.sqftware.gamenight.table.Print

private val sheets = mapOf(Deck.COURT to R.drawable.court, Deck.LOYALTY to R.drawable.loyalty, Deck.MISSION to R.drawable.mission, Deck.TABLEAU to R.drawable.tableau).mapValues { (deck, id) -> PictureSheet(id, columns = Print.sheets.getValue(deck).size + 1, rows = 1, room = 1f) }

/** The whole of a card of [deck], or with no [print] its back. */
@Composable
internal fun BoxScope.PrintFace(deck: Deck, print: Print?) {
    val sheet = sheets.getValue(deck)
    val picture = sheet.read(LocalResources.current)
    val prints = Print.sheets.getValue(deck)
    val column = if (print == null) prints.size else prints.indexOf(print)

    Box(Modifier.matchParentSize().drawBehind { with(sheet) { draw(picture, column, row = 0) } })
}
