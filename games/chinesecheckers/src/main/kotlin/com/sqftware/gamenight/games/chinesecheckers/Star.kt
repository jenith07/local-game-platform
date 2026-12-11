package com.sqftware.gamenight.games.chinesecheckers

import com.sqftware.gamenight.table.PileId

internal const val POINTS = 6

/** How far the middle of the star reaches, from its center. */
private const val MIDDLE = 4

/** A hole of the star, by how far it is from the center: so many holes to the right along its row, and so many down the row slanting to the right. */
data class Hole(val right: Int, val down: Int) {
    val pile: PileId get() = PileId("$right,$down")

    /** With these, the sum of all three is 0, and they say alike how far it is in three directions. */
    private val left get() = -right - down

    /** Which point of the star it is in, from the nearest one clockwise, or null in the middle. */
    val point: Int? get() = (0 until POINTS).find { turned(it).down > MIDDLE }

    val isInStar: Boolean get() = listOf(right, down, left).let { all -> all.all { it >= -MIDDLE } || all.all { it <= MIDDLE } }

    /** Where it lies on a board two columns for each hole across. */
    val column: Int get() = 3 * MIDDLE + 2 * right + down
    val row: Int get() = 2 * MIDDLE + down

    val beside: List<Hole> get() = listOf(Hole(1, 0), Hole(-1, 0), Hole(0, 1), Hole(0, -1), Hole(1, -1), Hole(-1, 1)).map { this + it }

    operator fun plus(other: Hole) = Hole(right + other.right, down + other.down)

    operator fun minus(other: Hole) = Hole(right - other.right, down - other.down)

    /** Where it is once the star is turned so that point [by] is the nearest. */
    fun turned(by: Int): Hole = (0 until by).fold(this) { hole, _ -> Hole(-hole.left, -hole.right) }
}

internal val star: Set<Hole> = (-2 * MIDDLE..2 * MIDDLE).flatMap { right -> (-2 * MIDDLE..2 * MIDDLE).map { Hole(right, it) } }.filterTo(linkedSetOf()) { it.isInStar }

private val byPoint = star.groupBy { it.point }

internal fun point(index: Int): List<Hole> = byPoint.getValue(index)
