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

/**
 * Every game there is, by name, and then the table for any other. A new one is added here, and its picture to
 * [GamePictures]: the app offers it, and the tests over all games play it.
 */
val Catalog: List<Game<*>> = listOf(
    Backgammon,
    Blackjack,
    Bs,
    Bridge,
    Checkers,
    Chess,
    ChineseCheckers,
    Clue,
    Coup,
    Cribbage,
    DiceJiuJitsu,
    Dominoes,
    Euchre,
    Flip7,
    FourInARow,
    Fs,
    GinRummy,
    Go,
    GoFish,
    Golf,
    GuessWho,
    Hearts,
    IndianPoker,
    Kings,
    LiarsDice,
    Mancala,
    Mastermind,
    MexicanTrain,
    NoccaNocca,
    OldMaid,
    PassThePigs,
    Phase10,
    Pig,
    PsychologicalJiuJitsu,
    RatScrew,
    Reversi,
    Rummy,
    Shithead,
    ShutTheBox,
    Slapjack,
    Snap,
    Spades,
    Speed,
    Spoons,
    Stratego,
    UltimateTicTacToe,
    Uno,
    War,
    Whist,
    Whosit,
    Yahtzee,
).sortedBy { it.name } + OpenPlay
