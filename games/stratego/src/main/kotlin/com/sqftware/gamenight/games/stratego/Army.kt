package com.sqftware.gamenight.games.stratego

import com.sqftware.gamenight.table.Seat
import com.sqftware.gamenight.table.SoldierRole
import com.sqftware.gamenight.table.SoldierRole.BOMB
import com.sqftware.gamenight.table.SoldierRole.CAPTAIN
import com.sqftware.gamenight.table.SoldierRole.COLONEL
import com.sqftware.gamenight.table.SoldierRole.FLAG
import com.sqftware.gamenight.table.SoldierRole.GENERAL
import com.sqftware.gamenight.table.SoldierRole.LIEUTENANT
import com.sqftware.gamenight.table.SoldierRole.MAJOR
import com.sqftware.gamenight.table.SoldierRole.MARSHAL
import com.sqftware.gamenight.table.SoldierRole.MINER
import com.sqftware.gamenight.table.SoldierRole.SCOUT
import com.sqftware.gamenight.table.SoldierRole.SERGEANT
import com.sqftware.gamenight.table.SoldierRole.SPY
import com.sqftware.gamenight.table.Square
import kotlin.random.Random

/** How many of each an army has. */
internal val army = mapOf(FLAG to 1, BOMB to 6, SPY to 1, SCOUT to 8, MINER to 5, SERGEANT to 4, LIEUTENANT to 4, CAPTAIN to 4, MAJOR to 3, COLONEL to 2, GENERAL to 1, MARSHAL to 1)

internal val SoldierRole.isMovable get() = this != FLAG && this != BOMB

/** Whether this takes [other] when it attacks it, or null if each takes the other. */
internal fun SoldierRole.beaten(other: SoldierRole): Boolean? = when (this to other) {
    MINER to BOMB, SPY to MARSHAL -> true
    else -> if (this == other) null else this > other
}

/** How far back to keep each that does not belong in front. */
private val rear = mapOf(MINER to 2.0, SPY to 1.5, GENERAL to 1.0, MARSHAL to 1.0, SERGEANT to 1.0, BOMB to 1.5)

/** [seat]'s army as a player might arrange it: its flag on the back row with a bomb or two beside it, and those to keep for later behind the rest. */
internal fun arranged(seat: Seat, random: Random): Map<Square, Man> {
    val home = Square(random.nextInt(10), 0)
    val guards = listOf(home.toward(-1, 0), home.toward(1, 0), home.toward(0, 1)).filter { it in board && random.nextInt(4) > 0 }
    val placed = mapOf(home to FLAG) + guards.associateWith { BOMB }

    val left = army.flatMap { (role, count) -> List(count - placed.values.count { it == role }) { role } }
    val others = board.squares.filter { it.row < 4 && it !in placed }.shuffled(random).sortedByDescending { it.row }
    val ordered = left.map { it to (rear[it] ?: 0.0) + random.nextDouble() * 2.5 }.sortedBy { it.second }.map { it.first }

    return (placed + others.zip(ordered)).entries.associate { (at, role) -> (if (seat.index == 0) at else Square(at.column, 9 - at.row)) to Man(seat, role) }
}
