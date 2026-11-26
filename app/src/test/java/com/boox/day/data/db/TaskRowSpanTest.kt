package com.boox.day.data.db

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.boox.day.data.AppRepository
import com.boox.day.data.PageDataManager
import com.boox.day.data.getDbDir
import com.boox.day.editor.utils.Pen
import com.boox.day.editor.utils.getDominantRowIndex
import com.boox.day.editor.utils.tasksTopOffset
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Tasks taller than one row (tasks/TaskRowSpans, Nov 2026): growing pushes the tasks below down (onto
 * the next page when needed), shrinking never hides ink, and moves keep a tall task in one piece.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TaskRowSpanTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var repo: TaskRepository
    private lateinit var tasks: TaskDao
    private lateinit var strokes: StrokeRepository

    @Before
    fun setUp() {
        deleteDatabaseFiles()
        repo = TaskRepository(context)
        repo.invalidateTaskCache()
        tasks = AppDatabase.getDatabase(context).taskDao()
        strokes = StrokeRepository(context)
    }

    @After
    fun tearDown() {
        repo.invalidateTaskCache()
        AppDatabase.closeDatabase()
        deleteDatabaseFiles()
    }

    @Test
    fun growingPushesTheTasksBelowDown() {
        val page = typed("A", "B", "C")

        val grown = repo.setTaskRowSpan(page[0].id, 2, CANVAS_HEIGHT)

        assertEquals(2, grown?.rowSpan)
        assertEquals(listOf("A", null, "B", "C", null), words(DAY, 0).take(5))
    }

    @Test
    fun growingAFullPageSendsItsLastTasksToTheTopOfTheNextPage() {
        val page = typed(*Array(10) { "T$it" })
        repo.setTypedText(repo.getOrCreateTasksForPage(DAY, 1).first[0].id, "Later")

        repo.setTaskRowSpan(page[0].id, 3, CANVAS_HEIGHT)

        assertEquals(listOf("T0", null, null, "T1", "T2", "T3", "T4", "T5", "T6", "T7"), words(DAY, 0))
        assertEquals(listOf("T8", "T9", "Later"), words(DAY, 1).take(3))
        assertEquals(3, tasks.getById(page[0].id)?.rowSpan)
    }

    @Test
    fun aTaskCannotPushItsOwnSubtasksOffThePage() {
        val page = typed(*Array(10) { "T$it" })
        (1 until 10).forEach { repo.setParentTask(page[it].id, page[0].id) }

        assertNull(repo.setTaskRowSpan(page[0].id, 2, CANVAS_HEIGHT))
        assertEquals(1, tasks.getById(page[0].id)?.rowSpan)
        assertEquals((0 until 10).map { "T$it" }, words(DAY, 0))
    }

    @Test
    fun aLineThatMadeTheTaskGrowStaysWhereItWasWritten() {
        val page = typed("A", null, "B")
        val line = inkOnRow(page[0].pageId, 1)

        repo.setTaskRowSpan(page[0].id, 2, CANVAS_HEIGHT, ownStrokeIds = setOf(line.id))

        assertEquals(listOf("A", null, "B"), words(DAY, 0).take(3))
        assertEquals(listOf(line.id), strokes.getAllForPage(page[0].pageId).map { it.id })
    }

    @Test
    fun shrinkingNeverHidesInk() {
        val page = typed("A", null, "B")
        tasks.setRowSpan(page[0].id, 2)
        inkOnRow(page[0].pageId, 1)

        assertNull(repo.setTaskRowSpan(page[0].id, 1, CANVAS_HEIGHT))
        assertEquals(2, tasks.getById(page[0].id)?.rowSpan)

        strokes.deleteAll(strokes.getAllForPage(page[0].pageId).map { it.id })
        assertEquals(1, repo.setTaskRowSpan(page[0].id, 1, CANVAS_HEIGHT)?.rowSpan)
    }

    @Test
    fun aTallTaskMovesToAnotherDayWithAllItsRowsAndInk() {
        val page = typed("A", null, "B")
        tasks.setRowSpan(page[0].id, 2)
        inkOnRow(page[0].pageId, 1)
        typedOn(TARGET, "Already there")

        val result = repo.moveTaskWithStrokes(tasks.getById(page[0].id)!!, TARGET, 0, CANVAS_HEIGHT, context)

        val moved = tasks.getById(result.movedTaskId!!)!!
        assertEquals(1, moved.rowIndex)
        assertEquals(2, moved.rowSpan)
        assertEquals(listOf(2), strokes.getAllForPage(moved.pageId).map { getDominantRowIndex(it, CANVAS_HEIGHT) })
        assertEquals(null, tasks.getById(tasks.getTasksForPage(TARGET, 0)[2].id)?.parentTaskId)
        assertEquals(1, tasks.getById(page[0].id)?.rowSpan)
    }

    @Test
    fun upAndDownStepOverAWholeTallTask() {
        val page = typed("A", "B", null, "C")
        tasks.setRowSpan(page[1].id, 2)

        repo.moveTaskByRowDelta(page[0].id, 1, CANVAS_HEIGHT)
        assertEquals(listOf("B", null, "A", "C"), words(DAY, 0).take(4))
        assertEquals(2, tasks.getTasksForPage(DAY, 0)[0].rowSpan)

        repo.moveTaskByRowDelta(tasks.getTasksForPage(DAY, 0)[3].id, -1, CANVAS_HEIGHT)
        assertEquals(listOf("B", null, "C", "A"), words(DAY, 0).take(4))
    }

    @Test
    fun aTallTaskIsOneTaskWithTheInkOfAllItsRows() {
        val page = typed(null, null, "B")
        tasks.setRowSpan(page[0].id, 2)
        repeat(2) { inkOnRow(page[0].pageId, 1) }
        runBlocking { PageDataManager.requestPageLoadJoin(AppRepository(context), page[0].pageId, null) }
        val fresh = tasks.getTasksForPage(DAY, 0).sortedBy { it.rowIndex }

        assertTrue(repo.taskHasRealContent(fresh[0], CANVAS_HEIGHT))
        assertFalse(repo.taskHasRealContent(fresh[1], CANVAS_HEIGHT))
        assertEquals(listOf(0, 2), repo.filterTasksWithRealContent(fresh, CANVAS_HEIGHT).map { it.rowIndex })
    }

    @Test
    fun convertingATallTaskTakesAllItsInkAndLeavesOneLine() {
        val page = typed(null, null, null, null)
        tasks.setRowSpan(page[0].id, 2)
        tasks.setRecognizedTextById(page[0].id, "Buy milk and eggs")
        tasks.setRecognizedTextById(page[1].id, "and eggs")
        inkOnRow(page[0].pageId, 0)
        inkOnRow(page[0].pageId, 1)
        val drawing = inkOnRow(page[0].pageId, 3)
        PageDataManager.setStrokes(page[0].pageId, strokes.getAllForPage(page[0].pageId))

        val result = repo.convertHandwritingOnPage(DAY, 0, CANVAS_HEIGHT)

        assertEquals(1, result.convertedCount)
        assertEquals(listOf("Buy milk and eggs", null, null, null), words(DAY, 0).take(4))
        assertEquals(1, tasks.getById(page[0].id)?.rowSpan)
        assertEquals(listOf(drawing.id), strokes.getAllForPage(page[0].pageId).map { it.id })
    }

    private fun typed(vararg words: String?): List<Task> = typedOn(DAY, *words)

    private fun typedOn(day: String, vararg words: String?): List<Task> {
        val (page, _) = repo.getOrCreateTasksForPage(day, 0)
        words.forEachIndexed { row, text -> if (text != null) repo.setTypedText(page[row].id, text) }
        return page
    }

    private fun words(day: String, pageIndex: Int) = tasks.getTasksForPage(day, pageIndex).sortedBy { it.rowIndex }.map { it.typedText }

    private fun inkOnRow(pageId: String, row: Int): Stroke {
        val rowHeight = (CANVAS_HEIGHT - tasksTopOffset()) / 10
        val y = tasksTopOffset() + row * rowHeight + rowHeight / 2
        val stroke = Stroke(size = 6f, pen = Pen.BALLPEN, top = y - 10f, bottom = y + 10f, left = 200f, right = 400f,
            points = (0..10).map { StrokePoint(200f + it * 20f, y) }, pageId = pageId)
        strokes.create(stroke)
        return stroke
    }

    private fun deleteDatabaseFiles() {
        val file = File(getDbDir(context), APP_DATABASE_FILE_NAME)
        listOf("", "-wal", "-shm", "-journal").forEach { File(file.path + it).delete() }
    }

    private companion object {
        const val DAY = "2026-11-02"
        const val TARGET = "2026-11-03"
        const val CANVAS_HEIGHT = 1386f
    }
}
