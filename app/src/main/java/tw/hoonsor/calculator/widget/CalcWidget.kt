package tw.hoonsor.calculator.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import kotlinx.coroutines.launch
import tw.hoonsor.calculator.Graph
import tw.hoonsor.calculator.R
import tw.hoonsor.calculator.core.CalcEngine
import tw.hoonsor.calculator.core.FxMath
import tw.hoonsor.calculator.data.Settings
import tw.hoonsor.calculator.ui.InputActivity
import tw.hoonsor.calculator.ui.MainActivity
import tw.hoonsor.log.HLog
import java.math.BigDecimal

/**
 * 桌面小工具 4×5：計算／匯率／記帳／紀錄四頁（docs/DESIGN.md）。
 * 用 RemoteViews（不用 Glance）：按鍵只用 partiallyUpdateAppWidget 送變動的文字，延遲最低。
 * 版面由 tools/gen_widget_layout.py 產生（res/layout/widget_board.xml、WidgetKeys.kt）。
 */
class CalcWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        Graph.init(context)
        ids.forEach { CalcWidget.render(context, it, full = true) }
    }

    /** 拉大縮小小工具：字級要跟著重算 */
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        Graph.init(context)
        CalcWidget.render(context, id, full = true)
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        Graph.init(context)
        ids.forEach { Graph.settings.forgetWidget(it) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            CalcWidget.ACTION -> {
                Graph.init(context)
                CalcWidget.handle(context, intent, goAsync())
            }
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                Graph.init(context)
                HLog.i("Widget", "APP 更新後重畫小工具 ${CalcWidget.ids(context).size} 個")
                CalcWidget.renderAll(context)
            }
            else -> super.onReceive(context, intent)
        }
    }
}

object CalcWidget {
    const val ACTION = "tw.hoonsor.calculator.widget.KEY"
    private const val EXTRA_ID = "id"
    private const val EXTRA_KEY = "key"
    const val PAGE_CALC = 0
    const val PAGE_FX = 1
    const val PAGE_LEDGER = 2
    const val PAGE_RECORDS = 3

    private val tabs = listOf(R.id.tab0, R.id.tab1, R.id.tab2, R.id.tab3)
    private val tabIcons = listOf(R.id.tab0_icon, R.id.tab1_icon, R.id.tab2_icon, R.id.tab3_icon)
    private val tabTexts = listOf(R.id.tab0_text, R.id.tab1_text, R.id.tab2_text, R.id.tab3_text)
    private val fxChips = listOf(R.id.fx_c0, R.id.fx_c1, R.id.fx_c2, R.id.fx_c3, R.id.fx_c4, R.id.fx_c5, R.id.fx_c6, R.id.fx_c7, R.id.fx_c8, R.id.fx_c9)
    private val storeChips = listOf(R.id.st0, R.id.st1, R.id.st2, R.id.st3, R.id.st4, R.id.st5, R.id.st6)

    /** 記憶紀錄在小工具上最多顯示幾行（完整的在 APP 計算頁） */
    private const val MEM_LINES = 10

    fun ids(ctx: Context): IntArray = AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, CalcWidgetProvider::class.java))

    /** APP 改了設定、帳本有新資料時呼叫：全部小工具重畫 */
    fun renderAll(ctx: Context) {
        val m = AppWidgetManager.getInstance(ctx)
        ids(ctx).forEach {
            render(ctx, it, full = true)
            m.notifyAppWidgetViewDataChanged(it, R.id.rec_list)
        }
    }

    // ───────────────────────── 按鍵處理 ─────────────────────────

    fun handle(ctx: Context, intent: Intent, pending: android.content.BroadcastReceiver.PendingResult) {
        val id = intent.getIntExtra(EXTRA_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val key = intent.getStringExtra(EXTRA_KEY) ?: return pending.finish()
        val s = Graph.settings
        var async = false
        try {
            when {
                key.startsWith("tab:") -> {
                    val page = key.removePrefix("tab:").toInt()
                    s.setWidgetPage(id, page)
                    render(ctx, id, full = false)
                    // 切到紀錄頁、或匯率太舊時，背景更新
                    if (page == PAGE_RECORDS) refreshRecords(ctx)
                    else if (page == PAGE_FX && System.currentTimeMillis() - Graph.fx.lastUpdated() > FX_STALE_MS) refreshFx(ctx)
                }
                key.startsWith("calc:") -> {
                    val k = key.removePrefix("calc:")
                    s.calc = CalcEngine.press(s.calc, k)
                    if (k == "MC") s.calcMemOpen = false
                    render(ctx, id, full = false)
                }
                key == "mlog" -> {
                    // 有紀錄才展開；沒有紀錄時點顯示區不做事
                    s.calcMemOpen = !s.calcMemOpen && s.calc.memLog.isNotEmpty()
                    render(ctx, id, full = false)
                }
                key.startsWith("fx:") -> { fxPress(s, key.removePrefix("fx:")); render(ctx, id, full = false) }
                key.startsWith("cur:") -> {
                    val i = key.removePrefix("cur:").toInt()
                    s.fxCurrencies.getOrNull(i)?.let { s.fxCurrency = it }
                    render(ctx, id, full = false)
                }
                key == "cur_add" -> openApp(ctx, MainActivity.SECTION_CURRENCIES)
                key.startsWith("st:") -> {
                    s.storeButtons.getOrNull(key.removePrefix("st:").toInt())?.let { s.draftStore = it }
                    s.setToast(null); render(ctx, id, full = false)
                }
                key == "other" -> ctx.startActivity(Intent(ctx, InputActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                key.startsWith("pay:") -> { s.draftPayer = key.removePrefix("pay:"); s.setToast(null); render(ctx, id, full = false) }
                key.startsWith("sp:") -> { s.draftSplit = key.removePrefix("sp:"); s.setToast(null); render(ctx, id, full = false) }
                key.startsWith("led:") -> {
                    val k = key.removePrefix("led:")
                    when (k) {
                        "送出" -> { async = true; send(ctx, pending) }
                        "詳細" -> openApp(ctx, MainActivity.SECTION_NEW_ENTRY)
                        else -> { ledgerPress(s, k); s.setToast(null); render(ctx, id, full = false) }
                    }
                }
            }
        } catch (e: Exception) {
            HLog.e("Widget", "按鍵處理例外 ${key.substringBefore(':')}", e)
        } finally {
            if (!async) pending.finish()
        }
    }

    private fun fxPress(s: Settings, k: String) {
        var a = s.fxAmount
        when (k) {
            "⌫" -> a = a.dropLast(1)
            "C" -> a = ""
            "⇄" -> s.fxTwdToForeign = !s.fxTwdToForeign
            "." -> if (!a.contains('.')) a = (a.ifEmpty { "0" }) + "."
            "帶入計算機結果" -> a = CalcEngine.evaluate(s.calc.expr)?.abs()?.let { CalcEngine.raw(it) } ?: a
            else -> a = if (a == "0") k.trimStart('0').ifEmpty { "0" } else a + k
        }
        s.fxAmount = a.take(12)
    }

    private fun ledgerPress(s: Settings, k: String) {
        var a = s.draftAmount
        when (k) {
            "⌫" -> a = a.dropLast(1)
            "C" -> a = ""
            else -> a = (a + k).trimStart('0')
        }
        s.draftAmount = a.take(7)
    }

    private fun send(ctx: Context, pending: android.content.BroadcastReceiver.PendingResult) {
        val s = Graph.settings
        val store = s.draftStore.trim()
        val amount = s.draftAmount.toIntOrNull() ?: 0
        if (store.isEmpty() || amount <= 0) {
            s.setToast("先選店家、輸入金額"); renderAllPartial(ctx); pending.finish(); return
        }
        Graph.appScope.launch {
            try {
                val msg = Graph.ledgerAdd(store, amount, s.draftPayer, s.draftSplit)
                s.setToast(msg)
                if (!msg.startsWith("✓") && !msg.startsWith("⏳")) return@launch
                s.draftAmount = ""
                renderAllPartial(ctx)
                runCatching { Graph.ledger.refreshRecent() }
                notifyRecords(ctx)
            } catch (e: Exception) {
                HLog.e("Widget", "送出記帳例外", e)
                s.setToast("送出失敗，請開 APP 看看")
            } finally {
                renderAllPartial(ctx)
                pending.finish()
            }
        }
    }

    /**
     * 切到紀錄頁：畫面先用快取（cachedRecent），背景再抓新的。
     * 不能把 goAsync 的 pending 留到網路抓完：同一個 receiver 的廣播是排隊處理的，
     * 抓資料的 1～3 秒內按其他分頁都會卡住（倬 2026-12-20 實機影片：切頁慢約 3 秒）。
     * 一分鐘內抓過就不再抓；同時只跑一個。
     */
    private fun refreshRecords(ctx: Context) {
        val now = System.currentTimeMillis()
        if (now - lastRecordsRefresh < RECORDS_FRESH_MS || !recordsRefreshing.compareAndSet(false, true)) return
        Graph.appScope.launch {
            val started = System.currentTimeMillis()
            try {
                if (Graph.ledger.pending().isNotEmpty()) runCatching { Graph.ledger.flush() }
                runCatching { Graph.ledger.refreshRecent() }.onSuccess { lastRecordsRefresh = System.currentTimeMillis() }
                notifyRecords(ctx)
            } catch (e: Exception) {
                HLog.e("Widget", "背景更新紀錄例外", e)
            } finally {
                recordsRefreshing.set(false)
                HLog.i("Widget", "背景更新紀錄 ${System.currentTimeMillis() - started} ms")
            }
        }
    }

    /** 匯率太舊時背景更新，同樣不擋按鍵 */
    private fun refreshFx(ctx: Context) {
        if (!fxRefreshing.compareAndSet(false, true)) return
        Graph.appScope.launch {
            try {
                runCatching { Graph.fx.refresh(Graph.settings.fxCurrencies) }
                renderAllPartial(ctx)
            } finally { fxRefreshing.set(false) }
        }
    }

    private val recordsRefreshing = java.util.concurrent.atomic.AtomicBoolean(false)
    private val fxRefreshing = java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile private var lastRecordsRefresh = 0L
    private const val RECORDS_FRESH_MS = 60_000L

    private fun notifyRecords(ctx: Context) {
        val m = AppWidgetManager.getInstance(ctx)
        ids(ctx).forEach { m.notifyAppWidgetViewDataChanged(it, R.id.rec_list) }
        renderAllPartial(ctx)
    }

    fun renderAllPartial(ctx: Context) = ids(ctx).forEach { render(ctx, it, full = false) }

    private fun openApp(ctx: Context, section: String) {
        ctx.startActivity(Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_SECTION, section)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
    }

    // ───────────────────────── 畫面 ─────────────────────────

    /**
     * full：整份版面＋所有點擊（新放的小工具、APP 更新後）；
     * 否則只送目前頁的文字與樣式（partiallyUpdateAppWidget，按鍵用這個）。
     */
    fun render(ctx: Context, id: Int, full: Boolean) {
        val started = System.nanoTime()
        val page = Graph.settings.widgetPage(id).coerceIn(0, 3)
        val m = AppWidgetManager.getInstance(ctx)
        val (w, h) = sizeOf(ctx, m.getAppWidgetOptions(id))
        val v = build(ctx, id, full, page, w, h)
        if (full) m.updateAppWidget(id, v) else m.partiallyUpdateAppWidget(id, v)
        val ms = (System.nanoTime() - started) / 1_000_000
        if (full || ms > 50) HLog.i("Widget", "render page=$page full=$full ${w}x$h dp ${ms} ms")
    }

    /** 桌面回報的小工具大小（dp）：直向是 最小寬×最大高，橫向相反。桌面沒回報就當最小的預設尺寸，字寧可小不要被切 */
    private fun sizeOf(ctx: Context, o: Bundle?): Pair<Int, Int> {
        val land = ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val w = o?.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) ?: 0
        val h = o?.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) ?: 0
        return (if (w > 0) w else DEFAULT_W) to (if (h > 0) h else DEFAULT_H)
    }

    /** 組出小工具畫面（不送出）；預覽圖產生器也用這個 */
    internal fun build(ctx: Context, id: Int, full: Boolean, page: Int, w: Int, h: Int): RemoteViews {
        val s = Graph.settings
        val v = RemoteViews(ctx.packageName, R.layout.widget_board)
        if (full) bindClicks(ctx, v, id)
        v.setDisplayedChild(R.id.flipper, page)
        tabs.indices.forEach { i ->
            val on = i == page
            v.setInt(tabs[i], "setBackgroundResource", if (on) R.drawable.bg_tab_on else 0)
            val c = ctx.getColor(if (on) R.color.accent else R.color.mute)
            v.setInt(tabIcons[i], "setColorFilter", c)
            v.setTextColor(tabTexts[i], c)
        }
        val fit = WidgetFit(w, h, if (s.fxCurrencies.size >= 5) 2 else 1)
        fun sizes(keys: List<Pair<String, Int>>, size: (String) -> Float) = keys.forEach { (label, key) ->
            WidgetKeys.text[key]?.let { v.setTextViewTextSize(it, TypedValue.COMPLEX_UNIT_DIP, size(label)) }
        }
        if (full || page == PAGE_CALC) sizes(WidgetKeys.calc, fit::calc)
        if (full || page == PAGE_LEDGER) sizes(WidgetKeys.ledger, fit::ledger)
        // 全部重畫時四頁都要填；按鍵時只填目前這頁（其他頁的內容留在桌面上不變）
        if (full || page == PAGE_CALC) bindCalc(ctx, v, s)
        if (full || page == PAGE_FX) bindFx(ctx, v, s, fit)
        if (full || page == PAGE_LEDGER) bindLedger(ctx, v, s)
        if (full || page == PAGE_RECORDS) bindRecords(ctx, v)
        return v
    }

    private fun bindCalc(ctx: Context, v: RemoteViews, s: Settings) {
        val c = s.calc
        val open = s.calcMemOpen && c.memLog.isNotEmpty()
        val hasMem = c.memory.signum() != 0 || c.memLog.isNotEmpty()
        v.setTextViewText(R.id.calc_mem, if (hasMem) "M " + CalcEngine.format(c.memory) + if (c.memLog.isNotEmpty()) (if (open) " ▴" else " ▾") else "" else "")
        v.setTextViewText(R.id.calc_expr, c.expr)
        v.setTextViewText(R.id.calc_result, CalcEngine.preview(c))
        v.setViewVisibility(R.id.calc_grid, if (open) View.GONE else View.VISIBLE)
        v.setViewVisibility(R.id.calc_mpanel, if (open) View.VISIBLE else View.GONE)
        if (open) {
            val shown = c.memLog.takeLast(MEM_LINES)
            val more = c.memLog.size - shown.size
            v.setTextViewText(R.id.calc_mtitle, "記憶紀錄 ${c.memLog.size} 筆")
            v.setTextViewText(
                R.id.calc_mlog,
                (if (more > 0) "（前面還有 $more 筆，APP 裡看全部）\n" else "") +
                    shown.joinToString("\n") { CalcEngine.memLine(it) } +
                    "\n＝ " + CalcEngine.format(c.memory),
            )
        }
    }

    private fun bindFx(ctx: Context, v: RemoteViews, s: Settings, fit: WidgetFit) {
        val cur = s.fxCurrency
        val out = s.fxTwdToForeign
        val sym = { code: String -> Settings.CURRENCY_SYMBOLS[code] ?: code }
        v.setTextViewText(R.id.fx_from, if (out) "TWD → $cur" else "$cur → TWD")
        WidgetKeys.fx.forEach { (label, key) ->
            WidgetKeys.text[key]?.let { v.setTextViewTextSize(it, TypedValue.COMPLEX_UNIT_DIP, if (key == R.id.k_fx_take) fit.take.second else fit.fx(label)) }
        }
        v.setTextViewText(R.id.k_fx_take_t, fit.take.first)
        fxChips.forEach { v.setTextViewTextSize(it, TypedValue.COMPLEX_UNIT_DIP, fit.chip) }
        val amount = s.fxAmount.toBigDecimalOrNull() ?: BigDecimal.ZERO
        v.setTextViewText(R.id.fx_amount, sym(if (out) "TWD" else cur) + " " + (if (s.fxAmount.endsWith(".")) CalcEngine.format(amount) + "." else CalcEngine.format(amount)))
        val rate = Graph.fx.cached(cur)
        if (rate == null) {
            v.setTextViewText(R.id.fx_rate, "還沒有匯率（需要網路）")
            v.setTextViewText(R.id.fx_result, "≈ —")
        } else {
            v.setTextViewText(R.id.fx_rate, FxMath.headerLabel(rate, out))
            val r = FxMath.convert(amount, rate, out)
            v.setTextViewText(R.id.fx_result, if (r == null) "≈ —" else "≈ " + sym(if (out) cur else "TWD") + " " + CalcEngine.format(r.value, 2))
        }
        val list = s.fxCurrencies
        fxChips.forEachIndexed { i, chip ->
            when {
                i < list.size -> {
                    val on = list[i] == cur
                    v.setViewVisibility(chip, android.view.View.VISIBLE)
                    v.setTextViewText(chip, list[i])
                    v.setInt(chip, "setBackgroundResource", if (on) R.drawable.bg_chip_on else R.drawable.bg_chip)
                    v.setTextColor(chip, ctx.getColor(if (on) R.color.ink else R.color.ink_soft))
                }
                i == list.size -> {
                    v.setViewVisibility(chip, android.view.View.VISIBLE)
                    v.setTextViewText(chip, "＋幣別")
                    v.setInt(chip, "setBackgroundResource", R.drawable.bg_chip)
                    v.setTextColor(chip, ctx.getColor(R.color.accent))
                }
                else -> v.setViewVisibility(chip, android.view.View.INVISIBLE)
            }
        }
        v.setViewVisibility(R.id.fx_row1, if (list.size >= 5) android.view.View.VISIBLE else android.view.View.GONE)
    }

    private fun bindLedger(ctx: Context, v: RemoteViews, s: Settings) {
        val toast = s.toast()
        val other = s.draftOther.trim()
        val store = s.draftStore
        if (toast != null) {
            v.setTextViewText(R.id.led_store, toast)
            v.setInt(R.id.led_store, "setMaxLines", 2)
            v.setTextViewTextSize(R.id.led_store, TypedValue.COMPLEX_UNIT_DIP, 12f)
            v.setTextColor(R.id.led_store, ctx.getColor(if (toast.startsWith("✓") || toast.startsWith("⏳")) R.color.ok_ink else R.color.amber))
            v.setTextViewText(R.id.led_amount, "")
        } else {
            v.setTextViewText(R.id.led_store, store.ifBlank { "選店家" })
            v.setInt(R.id.led_store, "setMaxLines", 1)
            v.setTextViewTextSize(R.id.led_store, TypedValue.COMPLEX_UNIT_DIP, 14f)
            v.setTextColor(R.id.led_store, ctx.getColor(R.color.ink_soft))
            v.setTextViewText(R.id.led_amount, "$ " + (s.draftAmount.toIntOrNull()?.let { "%,d".format(it) } ?: "0"))
        }
        val names = s.storeButtons
        storeChips.forEachIndexed { i, chip ->
            val name = names.getOrNull(i)
            if (name == null) { v.setViewVisibility(chip, android.view.View.INVISIBLE); return@forEachIndexed }
            val on = name == store && name != other
            v.setViewVisibility(chip, android.view.View.VISIBLE)
            v.setTextViewText(chip, name)
            v.setInt(chip, "setBackgroundResource", if (on) R.drawable.bg_chip_on else R.drawable.bg_chip_st)
            v.setTextColor(chip, ctx.getColor(if (on) R.color.ink else R.color.ink_soft))
        }
        val otherOn = other.isNotEmpty() && store == other
        v.setTextViewText(R.id.led_other, if (other.isEmpty()) "其他　輸入店名" else "其他　$other")
        v.setInt(R.id.led_other, "setBackgroundResource", if (otherOn) R.drawable.bg_oth_on else R.drawable.bg_oth)
        v.setTextColor(R.id.led_other, ctx.getColor(if (otherOn) R.color.ink else R.color.accent))
        listOf(R.id.pay_z to "zhuo", R.id.pay_j to "ji").forEach { (vid, k) ->
            val on = s.draftPayer == k
            v.setInt(vid, "setBackgroundResource", if (on) R.drawable.bg_chip_pay_on else R.drawable.bg_chip_pay)
            v.setTextColor(vid, ctx.getColor(if (on) R.color.ink else R.color.amber_soft))
        }
        listOf(R.id.sp_h to "half", R.id.sp_z to "zhuo", R.id.sp_j to "ji").forEach { (vid, k) ->
            val on = s.draftSplit == k
            v.setInt(vid, "setBackgroundResource", if (on) R.drawable.bg_chip_sp_on else R.drawable.bg_chip_sp)
            v.setTextColor(vid, ctx.getColor(if (on) R.color.ink else R.color.violet_soft))
        }
    }

    private fun bindRecords(ctx: Context, v: RemoteViews) {
        val bal = Graph.ledger.cachedBalance()
        v.setTextViewText(R.id.rec_balance, bal?.let { (if (it >= 0) "+" else "−") + "%,d".format(kotlin.math.abs(it)) } ?: if (Graph.ledger.isLoggedIn()) "—" else "未登入")
        v.setTextViewText(R.id.rec_empty, if (Graph.ledger.isLoggedIn()) "還沒有紀錄" else "還沒登入倬姬帳本\n點這裡打開 APP 登入")
    }

    private fun bindClicks(ctx: Context, v: RemoteViews, id: Int) {
        tabs.forEachIndexed { i, t -> v.setOnClickPendingIntent(t, keyIntent(ctx, id, "tab:$i")) }
        WidgetKeys.calc.forEach { (k, vid) -> v.setOnClickPendingIntent(vid, keyIntent(ctx, id, "calc:$k")) }
        WidgetKeys.fx.forEach { (k, vid) -> v.setOnClickPendingIntent(vid, keyIntent(ctx, id, "fx:$k")) }
        WidgetKeys.ledger.forEach { (k, vid) -> v.setOnClickPendingIntent(vid, keyIntent(ctx, id, "led:$k")) }
        val n = Graph.settings.fxCurrencies.size
        fxChips.forEachIndexed { i, chip -> v.setOnClickPendingIntent(chip, keyIntent(ctx, id, if (i == n) "cur_add" else "cur:$i")) }
        storeChips.forEachIndexed { i, chip -> v.setOnClickPendingIntent(chip, keyIntent(ctx, id, "st:$i")) }
        v.setOnClickPendingIntent(R.id.calc_display, keyIntent(ctx, id, "mlog"))
        v.setOnClickPendingIntent(R.id.calc_mpanel, keyIntent(ctx, id, "mlog"))
        v.setOnClickPendingIntent(R.id.led_other, keyIntent(ctx, id, "other"))
        v.setOnClickPendingIntent(R.id.pay_z, keyIntent(ctx, id, "pay:zhuo"))
        v.setOnClickPendingIntent(R.id.pay_j, keyIntent(ctx, id, "pay:ji"))
        v.setOnClickPendingIntent(R.id.sp_h, keyIntent(ctx, id, "sp:half"))
        v.setOnClickPendingIntent(R.id.sp_z, keyIntent(ctx, id, "sp:zhuo"))
        v.setOnClickPendingIntent(R.id.sp_j, keyIntent(ctx, id, "sp:ji"))
        // 紀錄頁：可捲列表（RemoteViewsService），點一筆開 APP 那筆的編輯畫面
        val svc = Intent(ctx, RecordsService::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        svc.data = Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME))
        v.setRemoteAdapter(R.id.rec_list, svc)
        v.setEmptyView(R.id.rec_list, R.id.rec_empty)
        val template = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        v.setPendingIntentTemplate(R.id.rec_list, PendingIntent.getActivity(ctx, id, template, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE))
        val ledgerApp = Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_SECTION, MainActivity.SECTION_LEDGER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val openLedger = PendingIntent.getActivity(ctx, 1000 + id, ledgerApp, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        v.setOnClickPendingIntent(R.id.rec_footer, openLedger)
        v.setOnClickPendingIntent(R.id.rec_empty, openLedger)
    }

    private fun keyIntent(ctx: Context, id: Int, key: String): PendingIntent {
        val i = Intent(ctx, CalcWidgetProvider::class.java).setAction(ACTION)
            .setData(Uri.parse("hcalc://key/$id/${Uri.encode(key)}"))
            .putExtra(EXTRA_ID, id).putExtra(EXTRA_KEY, key)
        return PendingIntent.getBroadcast(ctx, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private const val DEFAULT_W = 250
    private const val DEFAULT_H = 320
    private const val FX_STALE_MS = 6 * 60 * 60 * 1000L
}
