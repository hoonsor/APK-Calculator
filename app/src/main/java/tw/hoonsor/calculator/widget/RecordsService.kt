package tw.hoonsor.calculator.widget

import android.content.Context
import android.content.Intent
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import tw.hoonsor.calculator.Graph
import tw.hoonsor.calculator.R
import tw.hoonsor.calculator.data.RecentRow
import tw.hoonsor.calculator.ui.MainActivity
import java.time.OffsetDateTime
import java.time.ZoneId

/** 紀錄頁可捲列表：待送出的在最前面，後面接帳本最近 10 筆（LedgerRepository.cachedRecent） */
class RecordsService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = Factory(applicationContext)

    private class Factory(private val ctx: Context) : RemoteViewsFactory {
        private var rows: List<RecentRow> = emptyList()
        override fun onCreate() { Graph.init(ctx) }
        override fun onDataSetChanged() { rows = Graph.ledger.cachedRecent() }
        override fun onDestroy() {}
        override fun getCount() = rows.size
        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount() = 1
        override fun getItemId(position: Int) = position.toLong()
        override fun hasStableIds() = false

        override fun getViewAt(position: Int): RemoteViews {
            val r = rows[position]
            val v = RemoteViews(ctx.packageName, R.layout.widget_record_item)
            v.setTextViewText(R.id.rec_date, shortDate(r.occurredAt))
            val tag = when {
                r.error != null -> "被拒收"
                r.pending -> "待送出"
                r.kind == tw.hoonsor.calculator.core.Kind.TRANSFER -> r.label // 「倬匯給姬」不用再加「倬付」
                else -> r.payer.label + "付・" + r.label
            }
            val sb = SpannableStringBuilder(r.item).append("  ")
            val start = sb.length
            sb.append(tag)
            val tagColor = ctx.getColor(if (r.pending || r.error != null) R.color.amber else R.color.mute)
            sb.setSpan(ForegroundColorSpan(tagColor), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.setSpan(AbsoluteSizeSpan(11, true), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            v.setTextViewText(R.id.rec_store, sb)
            v.setTextViewText(R.id.rec_amount, "%,d".format(r.amount))
            // 點一筆：開 APP 那筆的編輯畫面（待送出的開待送出清單）
            val fill = Intent().putExtra(MainActivity.EXTRA_SECTION, MainActivity.SECTION_LEDGER)
            r.id?.let { fill.putExtra(MainActivity.EXTRA_ENTRY_ID, it) }
            r.localId?.let { fill.putExtra(MainActivity.EXTRA_LOCAL_ID, it) }
            v.setOnClickFillInIntent(R.id.rec_row, fill)
            return v
        }

        private fun shortDate(iso: String?): String = runCatching {
            val d = OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.of("Asia/Taipei"))
            "${d.monthValue}/${d.dayOfMonth}"
        }.getOrDefault("")
    }
}
