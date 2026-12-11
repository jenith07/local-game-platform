package com.sqftware.gamenight.words

import com.sqftware.gamenight.table.resource
import org.junit.Assert.assertEquals
import org.junit.Test

class WordListTest {
    private val all = resource("words/words.txt").readText().trim().lines()

    @Test
    fun everyWordOfTheListIsFoundAndNoneBesideIt() {
        assertEquals(emptyList<String>(), all.filterNot { it in WordList })
        assertEquals(emptyList<String>(), all.map { "${it}q" }.filter { it in WordList && it !in all })
        assertEquals(emptyList<String>(), listOf("", "a", "zzzzz", "recieve", "new york").filter { it in WordList })
    }

    @Test
    fun wordsPlayersExpectAreInItInEitherCase() = assertEquals(emptyList<String>(), listOf("QI", "za", "ok", "Hangman", "blog").filterNot { it in WordList })

    @Test
    fun itIsInTheOrderItIsSearchedIn() = assertEquals(all.sorted().distinct(), all)
}
