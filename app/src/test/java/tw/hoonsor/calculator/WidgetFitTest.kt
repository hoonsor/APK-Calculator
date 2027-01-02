package tw.hoonsor.calculator

import android.app.Activity
import android.app.Application
import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tw.hoonsor.calculator.widget.CalcWidget
import tw.hoonsor.calculator.widget.CalcWidgetProvider
import tw.hoonsor.calculator.widget.WidgetFit
import tw.hoonsor.calculator.widget.WidgetKeys
import java.io.File
import kotlin.math.abs

/** 用真正的 TextView 排版，檢查各種小工具尺寸下每個按鍵的字都置中、沒被切（倬 2026-12-21、2027-01-02 兩次回報）。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "zh-rTW-w700dp-h900dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetFitTest {
    private val sizes = listOf(360 to 370, 320 to 430, 250 to 320, 250 to 300, 360 to 300, 600 to 800)
    private val pages = listOf(WidgetKeys.calc, WidgetKeys.fx, WidgetKeys.ledger)

    @Test fun keysAreCenteredAndNotClippedAtEverySize() {
        val bad = mutableListOf<String>()
        sizes.forEach { (w, h) ->
            val act = Robolectric.buildActivity(Activity::class.java).setup().get()
            Graph.init(act)
            val d = act.resources.displayMetrics.density
            val box = FrameLayout(act)
            act.setContentView(FrameLayout(act).apply { addView(box, FrameLayout.LayoutParams((w * d).toInt(), (h * d).toInt())) })
            // 先停在匯率頁再切到別頁：藏起來的頁面會先被量測、還沒排版，倬的手機就是這樣偏左的
            val root = CalcWidget.build(act, 0, true, 1, w, h).apply(act, box)
            box.addView(root)
            idle()
            // 藏著的頁面（寬 0）不能把字捲走，不然切過去就是偏左
            pages.flatten().forEach { (label, id) ->
                texts(root.findViewById(id)).filter { it.scrollX != 0 }.forEach { bad += "${w}x$h 藏著時「$label」被捲動 ${it.scrollX}px" }
            }
            listOf(0, 1, 2).forEach { page ->
                CalcWidget.build(act, 0, false, page, w, h).reapply(act, root)
                idle()
                pages[page].forEach { (label, id) -> check(root.findViewById(id), d)?.let { bad += "${w}x$h 第 $page 頁「$label」$it" } }
                shot(root, "${w}x${h}_p$page")
            }
        }
        assertTrue("${bad.size} 個問題：\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    /** 桌面拉大縮小後，系統呼叫 onAppWidgetOptionsChanged，字級要照新尺寸重算 */
    @Test fun resizingTheWidgetChangesTextSize() {
        val act = Robolectric.buildActivity(Activity::class.java).setup().get()
        Graph.init(act)
        val m = AppWidgetManager.getInstance(act)
        val id = shadowOf(m).createWidget(CalcWidgetProvider::class.java, R.layout.widget_board)
        fun sizeAt(w: Int, h: Int): Float {
            m.updateAppWidgetOptions(id, Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, w)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, h); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h)
            })
            CalcWidgetProvider().onAppWidgetOptionsChanged(act, m, id, m.getAppWidgetOptions(id))
            idle()
            return shadowOf(m).getViewFor(id).findViewById<TextView>(R.id.k_calc_7_t).textSize / act.resources.displayMetrics.density
        }
        assertEquals(33f, sizeAt(360, 500), 0.1f)
        assertEquals(WidgetFit(360, 370).calc("7"), sizeAt(360, 370), 0.1f)
        assertEquals(WidgetFit(250, 300).calc("7"), sizeAt(250, 300), 0.1f)
    }

    private fun texts(v: View): List<TextView> = if (v is ViewGroup) (0 until v.childCount).flatMap { texts(v.getChildAt(it)) } else listOfNotNull(v as? TextView)

    private fun idle() = shadowOf(android.os.Looper.getMainLooper()).idle()

    private fun check(key: View, d: Float): String? {
        val t = (if (key is ViewGroup) key.getChildAt(0) else key) as? TextView ?: return null // 圖示鍵自己會置中
        val l = t.layout ?: return "沒有排版"
        val left = if (t === key) 0 else t.left
        val top = if (t === key) 0 else t.top
        val lines = 0 until l.lineCount
        val x0 = left + t.totalPaddingLeft - t.scrollX + lines.minOf { l.getLineLeft(it) }
        val x1 = left + t.totalPaddingLeft - t.scrollX + lines.maxOf { l.getLineRight(it) }
        val y0 = top + t.totalPaddingTop - t.scrollY
        val out = mutableListOf<String>()
        if (abs((x0 + x1) / 2 - key.width / 2f) > d) out += "水平偏 ${((x0 + x1) / 2 - key.width / 2f) / d}dp"
        if (x0 < -1 || x1 > key.width + 1) out += "太寬"
        if (y0 < -1 || y0 + l.height > key.height + 1) out += "太高 ${l.height / d}／${key.height / d}dp"
        if (abs(y0 + l.height / 2f - key.height / 2f) > d) out += "垂直偏 ${(y0 + l.height / 2f - key.height / 2f) / d}dp"
        return out.joinToString("、").ifEmpty { null }
    }

    private fun shot(v: View, name: String) {
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        File("build/widget-shots").apply { mkdirs() }.resolve("$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
