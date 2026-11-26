package com.boox.day.tasks

import com.boox.day.data.db.Task
import com.boox.day.tasks.TaskRowSpans.coveredIds
import com.boox.day.tasks.TaskRowSpans.coveringTasks
import com.boox.day.tasks.TaskRowSpans.grownSpan
import com.boox.day.tasks.TaskRowSpans.hiddenLines
import com.boox.day.tasks.TaskRowSpans.rows
import com.boox.day.tasks.TaskRowSpans.shownSpans
import com.boox.day.tasks.TaskRowSpans.span
import com.boox.day.tasks.TaskRowSpans.spanToShow
import com.boox.day.tasks.TaskRowSpans.taskAt
import com.boox.day.tasks.TaskRowSpans.units
import com.boox.day.tasks.TaskRowSpans.withHeads
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TaskRowSpansTest {

    private fun slot(row: Int, span: Int = 1, page: Int = 0, day: String = "2026-11-26") =
        Task(id = "$day/$page/$row", dayDate = day, taskPageIndex = page, rowIndex = row, pageId = "p$page", rowSpan = span)

    private fun page(vararg spans: Pair<Int, Int>): List<Task> {
        val tall = spans.toMap()
        return (0 until 10).map { slot(it, tall[it] ?: 1) }
    }

    private fun ids(tasks: Collection<Task>) = tasks.map { it.rowIndex }

    @Test
    fun spanIsAtLeastOneRow() {
        assertEquals(1, span(slot(0, span = 0)))
        assertEquals(3, span(slot(0, span = 3)))
    }

    @Test
    fun rowsStopAtThePageEnd() {
        assertEquals(2..4, rows(slot(2, span = 3), 10))
        assertEquals(8..9, rows(slot(8, span = 5), 10))
    }

    @Test
    fun coveredRowsPointAtTheirTask() {
        val tasks = page(1 to 3, 6 to 2)

        assertEquals(mapOf(2 to 1, 3 to 1, 7 to 6), coveringTasks(tasks).mapValues { it.value.rowIndex })
        assertEquals(setOf("2026-11-26/0/2", "2026-11-26/0/3", "2026-11-26/0/7"), coveredIds(tasks))
    }

    @Test
    fun withHeadsAddsTheTallTaskOfACoveredRowOnce() {
        val tasks = page(1 to 3)

        assertEquals(listOf(5, 2, 3, 1), ids(withHeads(listOf(tasks[5], tasks[2], tasks[3]), tasks)))
        assertEquals(listOf(1, 2), ids(withHeads(listOf(tasks[1], tasks[2]), tasks)))
    }

    @Test
    fun taskAtGivesTheTaskWhoseRowsHoldTheRow() {
        val tasks = page(1 to 3)

        assertEquals(1, taskAt(tasks, 3)?.rowIndex)
        assertEquals(4, taskAt(tasks, 4)?.rowIndex)
        assertNull(taskAt(tasks.take(5), 7))
    }

    @Test
    fun shownSpansLeaveOutCoveredRows() {
        assertEquals(mapOf(0 to 1, 1 to 3, 4 to 1, 5 to 1, 6 to 1, 7 to 1, 8 to 2), shownSpans(page(1 to 3, 8 to 4)))
    }

    @Test
    fun shownSpansStopWhereTheRowsBelowAreNotTheTasksNextRows() {
        val otherPage = listOf(slot(9, span = 3), slot(0, page = 1), slot(1, page = 1))
        val gap = listOf(slot(0, span = 3), slot(2))
        val otherDay = listOf(slot(0, span = 2), slot(1, day = "2026-11-27"))

        assertEquals(mapOf(0 to 1, 1 to 1, 2 to 1), shownSpans(otherPage))
        assertEquals(mapOf(0 to 1, 1 to 1), shownSpans(gap))
        assertEquals(mapOf(0 to 1, 1 to 1), shownSpans(otherDay))
    }

    @Test
    fun linesInsideATallTaskAreHidden() {
        assertEquals(setOf(1, 2, 7), hiddenLines(page(1 to 3, 7 to 2)))
        assertEquals(emptySet<Int>(), hiddenLines(page()))
    }

    @Test
    fun unitsKeepATallTaskWithItsRows() {
        val units = units(page(1 to 3, 7 to 2).shuffled())

        assertEquals(
            listOf(listOf(0), listOf(1, 2, 3), listOf(4), listOf(5), listOf(6), listOf(7, 8), listOf(9)),
            units.map { ids(it) }
        )
    }

    @Test
    fun unitsStartANewUnitWhenAnotherTallTaskTakesOverTheRows() {
        val overlapping = listOf(slot(0, span = 2), slot(1, span = 3), slot(2), slot(3))

        assertEquals(listOf(listOf(0, 1), listOf(2), listOf(3)), units(overlapping).map { ids(it) })
    }

    @Test
    fun spanToShowCountsRowsTheInkReachesWellInto() {
        assertEquals(1, spanToShow(taskTop = 10f, rowHeight = 100f, inkBottom = 130f, current = 1))
        assertEquals(2, spanToShow(taskTop = 10f, rowHeight = 100f, inkBottom = 145f, current = 1))
        assertEquals(3, spanToShow(taskTop = 10f, rowHeight = 100f, inkBottom = 250f, current = 1))
        assertEquals(3, spanToShow(taskTop = 10f, rowHeight = 100f, inkBottom = 50f, current = 3))
        assertEquals(2, spanToShow(taskTop = 10f, rowHeight = 0f, inkBottom = 500f, current = 2))
    }

    @Test
    fun aLineRunningIntoTheRowBelowGrowsItsTask() {
        val grown = grownSpan(lineTop = 220f, lineBottom = 360f, dominantRow = 2, topOffset = 10f, rowHeight = 100f, pageTasks = page(), usedRows = setOf(3))

        assertEquals(2, grown?.first?.rowIndex)
        assertEquals(2, grown?.second)
    }

    @Test
    fun aLineMostlyOnAnEmptyRowBelowStillGrowsItsTask() {
        val grown = grownSpan(lineTop = 280f, lineBottom = 400f, dominantRow = 3, topOffset = 10f, rowHeight = 100f, pageTasks = page(), usedRows = emptySet())

        assertEquals(2, grown?.first?.rowIndex)
        assertEquals(2, grown?.second)
    }

    @Test
    fun aLineStartingOnACoveredRowGrowsTheTallTask() {
        val grown = grownSpan(lineTop = 320f, lineBottom = 480f, dominantRow = 3, topOffset = 10f, rowHeight = 100f, pageTasks = page(2 to 2), usedRows = setOf(3))

        assertEquals(2, grown?.first?.rowIndex)
        assertEquals(3, grown?.second)
    }

    @Test
    fun nothingGrowsWhenTheLineIsWritingOnAnotherTasksRow() {
        assertNull(grownSpan(lineTop = 280f, lineBottom = 400f, dominantRow = 3, topOffset = 10f, rowHeight = 100f, pageTasks = page(), usedRows = setOf(3)))
    }

    @Test
    fun nothingGrowsWhenTheLineStaysInItsRows() {
        assertNull(grownSpan(lineTop = 220f, lineBottom = 300f, dominantRow = 2, topOffset = 10f, rowHeight = 100f, pageTasks = page(), usedRows = emptySet()))
    }

    @Test
    fun nothingGrowsOutsideTheRows() {
        assertNull(grownSpan(lineTop = 5f, lineBottom = 300f, dominantRow = 0, topOffset = 10f, rowHeight = 100f, pageTasks = page(), usedRows = emptySet()))
        assertNull(grownSpan(lineTop = 220f, lineBottom = 400f, dominantRow = 2, topOffset = 10f, rowHeight = 0f, pageTasks = page(), usedRows = emptySet()))
        assertNull(grownSpan(lineTop = 1200f, lineBottom = 1400f, dominantRow = 9, topOffset = 10f, rowHeight = 100f, pageTasks = page(), usedRows = emptySet()))
    }
}
