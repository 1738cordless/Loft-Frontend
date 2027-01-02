package dev.cordless.loft.ui.screens.androidapps

import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.data.androidapps.QuickApps

internal enum class QuickSection { Pins, Recent, All }
internal data class QuickCell(val section: QuickSection = QuickSection.Pins, val index: Int = 0)

/** Only the current tray can restore its viewport after the screen question. */
internal class QuickScroll {
    private var owner: QuickGrid? = null
    private var position = 0 to 0

    fun save(grid: QuickGrid, index: Int, offset: Int) {
        if (grid.picking) return
        owner = grid
        position = index to offset
    }

    fun start(grid: QuickGrid, target: Int) = if (grid === owner) position else target to 0
}

internal data class QuickRow(val section: QuickSection, val first: Int, val count: Int, val columns: Int) {
    val hasHeading get() = first == 0 && section != QuickSection.Pins
    fun cell(column: Int) = QuickCell(section, first + column.coerceIn(0, count - 1))
}

/** The lazy list may not have composed the next row yet. Count only the rows between it and
 * the measured anchor, using the same rounded pixels as the tiles, headings and gaps. */
internal data class QuickRowSizes(val slot: Int, val side: Int, val heading: Int, val gap: Int) {
    private fun height(row: QuickRow) = when {
        row.section == QuickSection.Pins -> slot
        row.count == 0 -> heading
        row.hasHeading -> heading + gap + side
        else -> side
    }

    fun distance(rows: List<QuickRow>, first: Int, offset: Int, target: Int, room: Int): Int {
        var top = offset
        for (i in first until target) top += height(rows[i]) + gap
        for (i in target until first) top -= height(rows[i]) + gap
        val bottom = top + height(rows[target])
        // On a very short screen let the heading scroll away before clipping the tile.
        return when {
            bottom > room -> bottom - room
            top < 0 -> maxOf(top, bottom - room)
            else -> 0
        }
    }
}

/** The same rows drive layout, touch and pad navigation. Short rows are left aligned, never stretched. */
internal class QuickGrid(val apps: QuickApps, val columns: Int, val picking: Boolean = false) {
    val recent = apps.recent.take(columns)
    val rows = buildList {
        if (!picking) {
            add(QuickRow(QuickSection.Pins, 0, apps.pins.size, apps.pins.size))
            add(QuickRow(QuickSection.Recent, 0, recent.size, columns))
        }
        for (first in apps.all.indices step columns) {
            add(QuickRow(QuickSection.All, first, minOf(columns, apps.all.size - first), columns))
        }
    }

    fun item(cell: QuickCell) = when (cell.section) {
        QuickSection.Pins -> apps.pins.getOrNull(cell.index)
        QuickSection.Recent -> recent.getOrNull(cell.index)
        QuickSection.All -> apps.all.getOrNull(cell.index)
    }

    fun rowOf(cell: QuickCell): Int = when (cell.section) {
        QuickSection.Pins -> 0
        QuickSection.Recent -> 1
        QuickSection.All -> cell.index / columns + if (picking) 0 else 2
    }

    fun step(from: QuickCell, action: PadAction, page: Int = 1): QuickCell? {
        val row = rowOf(from)
        val here = rows.getOrNull(row) ?: return null
        val column = from.index - here.first
        var next = when (action) {
            PadAction.Left -> return if (column > 0) here.cell(column - 1) else null
            PadAction.Right -> return if (column + 1 < here.count) here.cell(column + 1) else null
            PadAction.Up -> row - 1
            PadAction.Down -> row + 1
            PadAction.PrevPage -> (row - page).coerceAtLeast(0)
            PadAction.NextPage -> (row + page).coerceAtMost(rows.lastIndex)
            else -> return null
        }
        if (row == next) return null
        // Empty Recent is a line of text, not a target for a direction or a trigger.
        if (rows.getOrNull(next)?.count == 0) next += if (next > row) 1 else -1
        val there = rows.getOrNull(next) ?: return null
        return there.cell(((column + 0.5f) * there.columns / here.columns).toInt())
    }
}