package com.sqftware.gamenight.table

/** A die for each letter, with the U that a Q comes with. */
fun letterDice(text: String): List<LetterDie> = text.filter { it != ' ' }.map { LetterDie(if (it == 'Q') "QU" else "$it", turns = 0) }
