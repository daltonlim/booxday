package com.boox.day.autoimage

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.boox.day.ai.MemoPageContent
import com.boox.day.autoimage.AutoImageRenderer.TaskRow
import com.boox.day.data.db.Stroke
import com.boox.day.data.db.StrokePoint
import com.boox.day.editor.utils.Pen
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Tasks screensaver image (AutoImageRenderer.tasksPage): handwriting over several lines is one task,
 * with one checkbox and every line's ink where it was written (Nov 2026: each line was its own task,
 * shifted to the left edge, and ink below the first line was cut off).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TasksPageRenderTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun aTaskOverTwoLinesShowsBothLinesWithOneCheckbox() {
        val image = render(TaskRow(0, true, false, "", null, false, rowSpan = 2))

        assertEquals(INK, image.getPixel(CHECKBOX_LEFT, FIRST_LINE_Y))
        assertEquals(PAPER, image.getPixel(CHECKBOX_LEFT, SECOND_LINE_Y))
        assertEquals(INK, image.getPixel(SECOND_LINE_INK_X, SECOND_LINE_Y))
        assertEquals(PAPER, image.getPixel(STRIKE_X, SECOND_LINE_Y))
    }

    @Test
    fun aDoneTaskOverTwoLinesIsStruckThroughOnEachLine() {
        val image = render(TaskRow(0, true, true, "", null, false, rowSpan = 2))

        assertEquals(INK, image.getPixel(STRIKE_X, SECOND_LINE_Y))
        assertEquals(INK, image.getPixel(SECOND_LINE_INK_X, SECOND_LINE_Y))
    }

    @Test
    fun aOneLineTaskLeavesTheInkBelowItsLineOut() {
        val image = render(TaskRow(0, true, false, "", null, false))

        assertEquals(PAPER, image.getPixel(SECOND_LINE_INK_X, SECOND_LINE_Y))
    }

    private fun render(row: TaskRow): Bitmap {
        val strokes = listOf(line(200f, 50f, 400f, 50f), line(500f, 120f, 500f, 180f))
        val content = MemoPageContent.Page(PAGE_ID, strokes, emptyList(), emptyList())
        return AutoImageRenderer.tasksPage(context, content, listOf(row), 10, 1010f, 10f, 800, 0f)
    }

    private fun line(x1: Float, y1: Float, x2: Float, y2: Float) = Stroke(
        size = 8f, pen = Pen.BALLPEN, top = minOf(y1, y2), bottom = maxOf(y1, y2), left = minOf(x1, x2), right = maxOf(x1, x2),
        points = (0..10).map { StrokePoint(x1 + (x2 - x1) * it / 10f, y1 + (y2 - y1) * it / 10f) }, pageId = PAGE_ID
    )

    private companion object {
        const val PAGE_ID = "tasks-page"
        const val INK = Color.BLACK
        const val PAPER = Color.WHITE
        const val CHECKBOX_LEFT = 45
        const val FIRST_LINE_Y = 60
        const val SECOND_LINE_Y = 160

        /** The checkbox ends at 87 and the task's ink starts 30 later: x 500 on the page shows at 417. */
        const val SECOND_LINE_INK_X = 417
        const val STRIKE_X = 300
    }
}
