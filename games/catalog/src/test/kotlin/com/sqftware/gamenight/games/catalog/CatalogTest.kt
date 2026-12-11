package com.sqftware.gamenight.games.catalog

import com.sqftware.gamenight.games.backgammon.Backgammon
import com.sqftware.gamenight.games.blackjack.Blackjack
import com.sqftware.gamenight.games.bs.Bs
import com.sqftware.gamenight.games.bridge.Bridge
import com.sqftware.gamenight.games.checkers.Checkers
import com.sqftware.gamenight.games.chess.Chess
import com.sqftware.gamenight.games.chinesecheckers.ChineseCheckers
import com.sqftware.gamenight.games.clue.Clue
import com.sqftware.gamenight.games.coup.Coup
import com.sqftware.gamenight.games.cribbage.Cribbage
import com.sqftware.gamenight.games.dicejiujitsu.DiceJiuJitsu
import com.sqftware.gamenight.games.dominoes.Dominoes
import com.sqftware.gamenight.games.euchre.Euchre
import com.sqftware.gamenight.games.flip7.Flip7
import com.sqftware.gamenight.games.fourinarow.FourInARow
import com.sqftware.gamenight.games.fs.Fs
import com.sqftware.gamenight.games.ginrummy.GinRummy
import com.sqftware.gamenight.games.go.Go
import com.sqftware.gamenight.games.gofish.GoFish
import com.sqftware.gamenight.games.golf.Golf
import com.sqftware.gamenight.games.guesswho.GuessWho
import com.sqftware.gamenight.games.hearts.Hearts
import com.sqftware.gamenight.games.indianpoker.IndianPoker
import com.sqftware.gamenight.games.jiujitsu.PsychologicalJiuJitsu
import com.sqftware.gamenight.games.kings.Kings
import com.sqftware.gamenight.games.liarsdice.LiarsDice
import com.sqftware.gamenight.games.mancala.Mancala
import com.sqftware.gamenight.games.mastermind.Mastermind
import com.sqftware.gamenight.games.mexicantrain.MexicanTrain
import com.sqftware.gamenight.games.nocca.NoccaNocca
import com.sqftware.gamenight.games.oldmaid.OldMaid
import com.sqftware.gamenight.games.open.OpenPlay
import com.sqftware.gamenight.games.phase10.Phase10
import com.sqftware.gamenight.games.pig.PassThePigs
import com.sqftware.gamenight.games.pig.Pig
import com.sqftware.gamenight.games.ratscrew.RatScrew
import com.sqftware.gamenight.games.reversi.Reversi
import com.sqftware.gamenight.games.rummy.Rummy
import com.sqftware.gamenight.games.shithead.Shithead
import com.sqftware.gamenight.games.shutthebox.ShutTheBox
import com.sqftware.gamenight.games.slapjack.Slapjack
import com.sqftware.gamenight.games.snap.Snap
import com.sqftware.gamenight.games.spades.Spades
import com.sqftware.gamenight.games.speed.Speed
import com.sqftware.gamenight.games.spoons.Spoons
import com.sqftware.gamenight.games.stratego.Stratego
import com.sqftware.gamenight.games.ultimate.UltimateTicTacToe
import com.sqftware.gamenight.games.uno.Uno
import com.sqftware.gamenight.games.war.War
import com.sqftware.gamenight.games.whist.Whist
import com.sqftware.gamenight.games.whosit.Whosit
import com.sqftware.gamenight.games.yahtzee.Yahtzee
import com.sqftware.gamenight.table.Game
import com.sqftware.gamenight.table.Match
import com.sqftware.gamenight.table.Rules
import com.sqftware.gamenight.table.sensibleMove
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogTest {
    /** Players run from a computer choose so, and have to come to the end of whatever game they are dealt, but for one that takes more sense than that: in Whosit, they would have to work out who everybody is. */
    @Test
    fun playersWithSomeSenseFinishEveryGame() {
        for (game in Catalog - Whosit) {
            for (players in game.players) {
                for (seed in 1L..2L) {
                    assertTrue("${game.name}, $players players, seed $seed", game.ends(players, seed))
                }
            }
        }
    }

    @Test
    fun everyGameHasAPicture() {
        val pictured = Regex("<symbol id=\"(\\w+)\"").findAll(GamePictures.svg).map { it.groupValues[1] }

        assertEquals(Catalog.map { GamePictures.symbolOf(it.name) }.sorted(), pictured.sorted().toList())
    }

    /** A device remembers a house rule by its key alone. */
    @Test
    fun noTwoGamesShareANameOrTheKeyOfAHouseRule() {
        for (names in listOf(Catalog.map { it.name }, Catalog.flatMap { it.options }.map { it.key })) {
            assertEquals(names.distinct(), names)
        }
    }

    @Test
    fun aGameOfTurnsIsPlayedOnOnePhonePassedAroundWhereSeatsHaveSecretsOrASheetToWriteOn() {
        val (passed, open) = Catalog.filter { it.takesTurns }.partition { it.isPassedAround }

        assertEquals(listOf(Backgammon, Blackjack, Checkers, Chess, ChineseCheckers, FourInARow, Go, Golf, Mancala, NoccaNocca, Reversi, UltimateTicTacToe, War), open)
        assertEquals(listOf(Bridge, Clue, Cribbage, DiceJiuJitsu, Dominoes, Euchre, Flip7, GinRummy, GoFish, GuessWho, Hearts, IndianPoker, Kings, Whist, LiarsDice, Mastermind, MexicanTrain, OldMaid, PassThePigs, Phase10, Pig, PsychologicalJiuJitsu, Rummy, Shithead, ShutTheBox, Spades, Stratego, Whosit, Yahtzee), passed)
    }

    @Test
    fun theGamesPlayedWithoutTurnsSaySo() {
        assertEquals(listOf(Bs, Coup, RatScrew, Fs, Slapjack, Snap, Speed, Spoons, Uno, OpenPlay), Catalog.filterNot { it.takesTurns })
    }

    @Test
    fun theGamesThatAreRacesSaySo() {
        assertEquals(listOf(Bs, Coup, RatScrew, Fs, Shithead, Slapjack, Snap, Speed, Spoons, Uno), Catalog.filter { it.comesToARace() })
    }

    private fun <S> Game<S>.comesToARace(): Boolean {
        val random = Random(1)
        val matches = generateSequence(Match.start(this, players.first, Rules.DEFAULT, seed = 1)) { match ->
            match.onward ?: match.able.randomOrNull(random)?.let { seat -> match.play(seat, checkNotNull(match.snapshot(seat).sensibleMove(random)), match.version) }
        }

        return matches.take(LONGEST).any { it.isRace }
    }

    private fun <S> Game<S>.ends(players: Int, seed: Long): Boolean {
        val random = Random(seed)
        var match = Match.start(this, players, Rules.DEFAULT, seed)

        while (match.outcome == null && match.version < LONGEST) {
            match = match.onward ?: match.able.random(random).let { seat ->
                checkNotNull(match.play(seat, checkNotNull(match.snapshot(seat).sensibleMove(random)), match.version))
            }
        }

        return match.outcome != null
    }

    private companion object {
        // Moves in one game, past which nobody would wait for its end
        const val LONGEST = 10_000
    }
}
