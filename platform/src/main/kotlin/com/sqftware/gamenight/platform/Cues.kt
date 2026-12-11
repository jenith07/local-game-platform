package com.sqftware.gamenight.platform

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val SOUND = "sound"
private const val MUSIC = "music"
private const val TURN_SOUND = "turnSound"
private const val VIBRATION = "vibration"
private const val REMINDER = "reminder"

/** Something at the table that a player should know of without looking. */
enum class Cue {
    CARD_MOVED,
    TILE_MOVED,
    CHECKER_MOVED,
    FLAP_MOVED,
    CHIPS_MOVED,
    COIN_MOVED,
    GEM_MOVED,
    PIN_MOVED,
    STONE_MOVED,
    MARBLE_MOVED,

    /** Several pieces have been taken at once out of a hollow in a board. */
    HANDFUL_TAKEN,

    /** A piece has been taken off a board. */
    PIECE_TAKEN,

    /** A piece has been turned over where it lies. */
    PIECE_TURNED,

    /** A piece has been dropped into a board that stands upright. */
    PIECE_DROPPED,

    DICE_ROLLED,
    PIGS_ROLLED,
    KNOCK,
    BUST,
    BLAST,
    CHEER,
    YOUR_TURN,
    GAME_OVER,
    ;

    /** Whether it is only the sound of play going on, and nothing for its player to come back to the table for. */
    val isSoundOfPlay: Boolean get() = this != YOUR_TURN && this != GAME_OVER
}

/** Lets this device's player hear a cue, or feel it. */
interface Cues {
    fun sound(cue: Cue)

    fun vibrate(cue: Cue)

    /** Has every sound start at once, rather than after the device has woken to make it, until this is canceled. */
    suspend fun standBy(): Nothing
}

/**
 * Which cues a player wants, and whether [music] with them. Of the sounds, the one for their turn also takes [turnSound].
 * One kept waiting on is reminded each time another [reminder] goes by, unless that is null.
 */
data class CueSettings(
    val sound: Boolean = true,
    val turnSound: Boolean = true,
    val vibration: Boolean = true,
    val reminder: Duration? = null,
    val music: Boolean = true,
) {
    fun isHeard(cue: Cue): Boolean = sound && (turnSound || cue != Cue.YOUR_TURN)

    companion object {
        val reminders: List<Duration?> = listOf(null, 20.seconds, 45.seconds)
    }
}

/** The settings kept in [store], or the defaults for any it does not have. */
class SavedCueSettings(private val store: KeyValueStore) {
    var current: CueSettings
        get() = CueSettings(
            sound = store[SOUND]?.toBooleanStrictOrNull() ?: true,
            turnSound = store[TURN_SOUND]?.toBooleanStrictOrNull() ?: true,
            vibration = store[VIBRATION]?.toBooleanStrictOrNull() ?: true,
            reminder = store[REMINDER]?.toIntOrNull()?.seconds.takeIf { it in CueSettings.reminders },
            // A player who wanted quiet before there was music still does
            music = (store[MUSIC] ?: store[SOUND])?.toBooleanStrictOrNull() ?: true,
        )
        set(chosen) {
            store[SOUND] = chosen.sound.toString()
            store[TURN_SOUND] = chosen.turnSound.toString()
            store[VIBRATION] = chosen.vibration.toString()
            store[MUSIC] = chosen.music.toString()
            store[REMINDER] = chosen.reminder?.inWholeSeconds?.toString()
        }
}
