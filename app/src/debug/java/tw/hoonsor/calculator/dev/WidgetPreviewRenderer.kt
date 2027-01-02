package tw.hoonsor.calculator.dev

import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.ContextThemeWrapper
import android.widget.RemoteViews
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import tw.hoonsor.calculator.Graph
import tw.hoonsor.calculator.core.CalcEngine
import tw.hoonsor.calculator.core.CalcState
import tw.hoonsor.calculator.widget.CalcWidget

/**
 * 把桌面小工具用虛構資料畫成預覽圖（appwidget-provider 的 previewImage）。只在 debug 版。
 * 小工具外觀改了就重跑：用法見 AGENTS.md「小工具預覽圖」。固定繁中、字級 1、480dpi，每次產出一致。
 */
class WidgetPreviewRenderer : Instrumentation() {
    /** [w]、[h]：桌面上的預設大小（dp）；[night]：深色模式；[backdrop]：半透明小工具後面墊的虛擬桌布 */
    private class Shot(val name: String, val w: Int, val h: Int, val night: Boolean = true, val backdrop: Drawable? = null, val views: suspend (Context) -> RemoteViews)

    override fun onCreate(arguments: Bundle?) { super.onCreate(arguments); start() }

    override fun onStart() {
        val out = Bundle()
        val act = startActivitySync(Intent(targetContext, WidgetPreviewActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as WidgetPreviewActivity
        shots().forEach { s ->
            val config = Configuration(act.resources.configuration).apply {
                setLocale(Locale.TAIWAN); fontScale = 1f; densityDpi = DPI
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or (if (s.night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
            }
            val ctx = ContextThemeWrapper(act.createConfigurationContext(config), android.R.style.Theme_DeviceDefault)
            val rv = runBlocking { s.views(ctx) }
            val px = { dp: Int -> dp * DPI / 160 }
            runOnMainSync { act.show(ctx, rv, px(s.w), px(s.h), s.backdrop) }
            Thread.sleep(1_000) // 等清單列與動畫畫完
            val latch = CountDownLatch(1)
            var bmp: Bitmap? = null
            runOnMainSync { act.capture { bmp = it; latch.countDown() } }
            latch.await(5, TimeUnit.SECONDS)
            val file = File(targetContext.getExternalFilesDir(null), s.name + ".png")
            val ok = bmp?.let { b -> file.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } } ?: false
            out.putString(s.name, if (ok) "${bmp!!.width}x${bmp!!.height}" else "失敗")
        }
        finish(Activity.RESULT_OK, out)
    }

    private fun shots() = listOf(
        Shot("widget_calc_preview", 320, 430) { ctx ->
            Graph.init(ctx)
            val keep = Graph.settings.calc
            Graph.settings.calc = "1280×3+450".fold(CalcState()) { s, k -> CalcEngine.press(s, k.toString()) }
            try { CalcWidget.build(ctx, 0, full = false, page = CalcWidget.PAGE_CALC, w = 320, h = 430) } finally { Graph.settings.calc = keep }
        },
    )

    private companion object { const val DPI = 480 }
}
