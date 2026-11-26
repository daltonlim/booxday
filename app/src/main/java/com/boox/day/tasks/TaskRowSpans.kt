package com.boox.day.tasks

import com.boox.day.data.db.Task
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Tasks taller than one row (Nov 2026): handwriting of several lines. A task takes [Task.rowSpan]
 * rows from its own row down; the rows below it stay empty slots of the page, covered by it. Its ink
 * is the ink of every row it takes. Spans stay on their page: a task never covers a row of the next.
 */
object TaskRowSpans {
    /** Ink reaching this far into the row below (share of a row) makes the task take that row. */
    const val GROW_THRESHOLD = 0.3f

    fun span(task: Task): Int = task.rowSpan.coerceAtLeast(1)

    /** Rows [task] takes on a page of [rowCount] rows. */
    fun rows(task: Task, rowCount: Int): IntRange =
        task.rowIndex until minOf(rowCount, task.rowIndex + span(task))

    /** Row index → the task above it that covers it (a task's own row is not in the map). */
    fun coveringTasks(pageTasks: List<Task>): Map<Int, Task> {
        val covered = mutableMapOf<Int, Task>()
        for (task in pageTasks) {
            for (row in task.rowIndex + 1 until task.rowIndex + span(task)) covered[row] = task
        }
        return covered
    }

    /** IDs of the slots covered by a task above them. */
    fun coveredIds(pageTasks: List<Task>): Set<String> {
        val covered = coveringTasks(pageTasks)
        return pageTasks.filter { it.rowIndex in covered }.map { it.id }.toSet()
    }

    /** [tasks] plus the tasks of [pageTasks] covering any of them: a tall task counts as a whole. */
    fun withHeads(tasks: List<Task>, pageTasks: List<Task>): List<Task> {
        val covering = coveringTasks(pageTasks)
        val ids = tasks.map { it.id }.toSet()
        val heads = tasks.mapNotNull { covering[it.rowIndex] }.distinctBy { it.id }.filter { it.id !in ids }
        return tasks + heads
    }

    /** The task whose rows include [rowIndex]: the covering task, or the row's own. */
    fun taskAt(pageTasks: List<Task>, rowIndex: Int): Task? =
        coveringTasks(pageTasks)[rowIndex] ?: pageTasks.firstOrNull { it.rowIndex == rowIndex }

    /**
     * For rows shown in [shown] order: position → rows it takes on screen (its span, cut where the
     * rows below aren't its own page's next rows), for every row that isn't covered. Covered rows
     * are left out: they're drawn as part of the task above.
     */
    fun shownSpans(shown: List<Task>): Map<Int, Int> {
        val spans = linkedMapOf<Int, Int>()
        var position = 0
        while (position < shown.size) {
            val head = shown[position]
            var rows = 1
            while (rows < span(head) && position + rows < shown.size) {
                val next = shown[position + rows]
                val sameRun = next.dayDate == head.dayDate && next.taskPageIndex == head.taskPageIndex &&
                    next.rowIndex == head.rowIndex + rows
                if (!sameRun) break
                rows++
            }
            spans[position] = rows
            position += rows
        }
        return spans
    }

    /** Positions in [shown] whose bottom line is inside a task (hidden: it reads as one tall row). */
    fun hiddenLines(shown: List<Task>): Set<Int> =
        shownSpans(shown).flatMap { (position, rows) -> position until position + rows - 1 }.toSet()

    /**
     * The page's slots as units in row order: a task with the rows it covers, or one slot. Moves
     * shift whole units, so a tall task never gets split.
     */
    fun units(pageTasks: List<Task>): List<List<Task>> {
        val sorted = pageTasks.sortedBy { it.rowIndex }
        val covered = coveringTasks(sorted)
        val units = mutableListOf<MutableList<Task>>()
        for (task in sorted) {
            if (task.rowIndex in covered) {
                val head = covered.getValue(task.rowIndex)
                units.lastOrNull()?.takeIf { it.first().id == head.id }?.add(task) ?: units.add(mutableListOf(task))
            } else {
                units.add(mutableListOf(task))
            }
        }
        return units
    }

    /**
     * The task a fresh pen line grows, and the span it then needs, or null when nothing grows. The
     * line belongs to the task whose rows it starts in; it grows the task when it reaches far enough
     * into the row below ([GROW_THRESHOLD]), unless most of it lies on a row holding something else
     * ([usedRows]): then it's writing on that row, not more of this task.
     */
    fun grownSpan(
        lineTop: Float,
        lineBottom: Float,
        dominantRow: Int,
        topOffset: Float,
        rowHeight: Float,
        pageTasks: List<Task>,
        usedRows: Set<Int>
    ): Pair<Task, Int>? {
        if (rowHeight <= 0f || lineTop < topOffset) return null
        val task = taskAt(pageTasks, floor((lineTop - topOffset) / rowHeight).toInt()) ?: return null
        val current = span(task)
        if (dominantRow !in task.rowIndex until task.rowIndex + current && dominantRow in usedRows) return null
        val wanted = spanToShow(topOffset + task.rowIndex * rowHeight, rowHeight, lineBottom, current)
        return if (wanted > current) task to wanted else null
    }

    /**
     * Span that shows ink reaching down to [inkBottom], for a task whose first row starts at
     * [taskTop]: whole rows, at least [current]. Ink only a little into the next row doesn't count.
     */
    fun spanToShow(taskTop: Float, rowHeight: Float, inkBottom: Float, current: Int): Int {
        if (rowHeight <= 0f) return current
        val rowsReached = (inkBottom - taskTop) / rowHeight
        val needed = ceil(rowsReached - GROW_THRESHOLD).toInt()
        return maxOf(current, needed)
    }
}
