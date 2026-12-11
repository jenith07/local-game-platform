package com.sqftware.gamenight.device

import android.media.AudioAttributes
import android.media.SoundPool
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.View
import com.sqftware.gamenight.platform.Cue
import com.sqftware.gamenight.platform.Cues
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay

private const val TAG = "DeviceCues"

/**
 * Recorded sounds, at the volume of music and games, which the volume keys set and a phone on vibrate still plays, and the
 * haptic feedback of the app's [window], which unlike the vibrator takes no permission.
 */
class DeviceCues(private val window: View) : Cues, AutoCloseable {
    private val pool = SoundPool.Builder()
        .setMaxStreams(5)
        .setAudioAttributes(gameAudio(AudioAttributes.CONTENT_TYPE_SONIFICATION))
        .build()
        .apply { setOnLoadCompleteListener { _, sound, status -> if (status != 0) Log.w(TAG, "Sound $sound is not heard: $status") } }

    private val sounds = Cue.entries.associateWith { cue -> recordings(cue).map { pool.load(window.context, it, 1) } }

    override fun sound(cue: Cue) {
        // Out of sight, the app speaks up only for what its player may want to come back to
        if (cue.isSoundOfPlay && window.windowVisibility != View.VISIBLE) {
            return
        }

        pool.play(sounds.getValue(cue).random(), 1f, 1f, 1, 0, 1f)
    }

    override fun vibrate(cue: Cue) {
        window.performHapticFeedback(if (cue == Cue.YOUR_TURN) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.CONFIRM)
    }

    /** A phone's speaker sleeps after a few seconds with nothing to play, so this plays it a sound at no volume, over and over. */
    override suspend fun standBy(): Nothing {
        var unheard = 0

        try {
            // Nothing plays until it has been loaded
            while (unheard == 0) {
                // Of a higher priority than any sound, so that none takes its place
                unheard = pool.play(sounds.getValue(Cue.YOUR_TURN).first(), 0f, 0f, 2, -1, 1f)
                delay(100.milliseconds)
            }
            awaitCancellation()
        } finally {
            pool.stop(unheard)
        }
    }

    override fun close() = pool.release()

    private fun recordings(cue: Cue) = when (cue) {
        // Several, since no two cards sound quite alike
        Cue.CARD_MOVED -> listOf(R.raw.card_1, R.raw.card_2, R.raw.card_3, R.raw.card_4, R.raw.card_5)
        Cue.TILE_MOVED -> listOf(R.raw.tile_1, R.raw.tile_2, R.raw.tile_3, R.raw.tile_4)
        Cue.CHECKER_MOVED -> listOf(R.raw.checker_1, R.raw.checker_2, R.raw.checker_3)
        Cue.FLAP_MOVED -> listOf(R.raw.flap_1, R.raw.flap_2, R.raw.flap_3)
        Cue.CHIPS_MOVED -> listOf(R.raw.chips_1, R.raw.chips_2, R.raw.chips_3, R.raw.chips_4, R.raw.chips_5, R.raw.chips_6)
        Cue.COIN_MOVED -> listOf(R.raw.coin_1)
        Cue.GEM_MOVED -> listOf(R.raw.gem_1)
        Cue.PIN_MOVED -> listOf(R.raw.pin_1)
        Cue.HANDFUL_TAKEN -> listOf(R.raw.handful_1)
        Cue.PEN_USED -> listOf(R.raw.pen_1, R.raw.pen_2, R.raw.pen_3)
        Cue.TRAY_SHAKEN -> listOf(R.raw.tray_1)
        Cue.TIME_UP -> listOf(R.raw.time_up_1)
        Cue.KNOCK -> listOf(R.raw.knock_1)
        Cue.BUST -> listOf(R.raw.bust_1)
        // It starts with a moment of silence, for the piece that took it to land
        Cue.PIECE_TAKEN -> listOf(R.raw.taken_1, R.raw.taken_2, R.raw.taken_3)
        Cue.PIECE_TURNED -> listOf(R.raw.turned_1, R.raw.turned_2, R.raw.turned_3)
        Cue.PIECE_DROPPED -> listOf(R.raw.dropped_1, R.raw.dropped_2, R.raw.dropped_3)
        Cue.CHEER -> listOf(R.raw.cheer_1)
        // The last three are of a larger handful
        Cue.DICE_ROLLED -> listOf(R.raw.dice_1, R.raw.dice_2, R.raw.dice_3, R.raw.dice_4, R.raw.dice_5, R.raw.dice_6)
        Cue.PIGS_ROLLED -> listOf(R.raw.pigs_1, R.raw.pigs_2, R.raw.pigs_3)
        // Each starts with a moment of silence, for the card that brought it about to be heard first
        Cue.YOUR_TURN -> listOf(R.raw.your_turn)
        Cue.GAME_OVER -> listOf(R.raw.game_over)
    }
}
