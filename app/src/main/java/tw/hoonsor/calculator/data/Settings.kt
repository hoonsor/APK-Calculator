package tw.hoonsor.calculator.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import tw.hoonsor.calculator.core.CalcEngine
import tw.hoonsor.calculator.core.CalcState
import java.math.BigDecimal

/**
 * 本機設定與小工具狀態（SharedPreferences "settings"，系統備份與 APP 備份都包含這份）。
 * 計算、匯率、記帳草稿是所有小工具與 APP 共用的一份；停在哪一頁每個小工具各自記。
 */
class Settings(context: Context) {
    private val p: SharedPreferences = context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    // ── 計算 ──
    var calc: CalcState
        get() = CalcState(
            p.getString("calc_expr", "") ?: "",
            p.getBoolean("calc_just", false),
            p.getString("calc_mem", "0")?.toBigDecimalOrNull() ?: BigDecimal.ZERO,
            p.getBoolean("calc_fresh", false),
            CalcEngine.decodeMemLog(p.getString("calc_mlog", "")),
        )
        set(v) = p.edit().putString("calc_expr", v.expr).putBoolean("calc_just", v.justEvaluated)
            .putString("calc_mem", v.memory.toPlainString()).putBoolean("calc_fresh", v.freshTail)
            .putString("calc_mlog", CalcEngine.encodeMemLog(v.memLog)).apply()

    /** 小工具計算頁是否展開記憶紀錄（取代數字鍵區） */
    var calcMemOpen: Boolean
        get() = p.getBoolean("calc_mopen", false)
        set(v) = p.edit().putBoolean("calc_mopen", v).apply()

    // ── 匯率 ──
    var fxAmount: String
        get() = p.getString("fx_amt", "10000") ?: ""
        set(v) = p.edit().putString("fx_amt", v).apply()
    var fxCurrency: String
        get() = p.getString("fx_cur", "JPY") ?: "JPY"
        set(v) = p.edit().putString("fx_cur", v).apply()
    /** true＝台幣換外幣（即期賣出）；false＝外幣換台幣（即期買入） */
    var fxTwdToForeign: Boolean
        get() = p.getBoolean("fx_out", true)
        set(v) = p.edit().putBoolean("fx_out", v).apply()
    /** 小工具顯示的幣別（倬 2026-12-19：預設 USD JPY KRW CNY，其他自己加） */
    var fxCurrencies: List<String>
        get() = list("fx_list", DEFAULT_CURRENCIES)
        set(v) = putList("fx_list", v.distinct().take(MAX_CURRENCIES))

    // ── 記帳草稿 ──
    var draftStore: String
        get() = p.getString("d_store", "") ?: ""
        set(v) = p.edit().putString("d_store", v).apply()
    var draftAmount: String
        get() = p.getString("d_amt", "") ?: ""
        set(v) = p.edit().putString("d_amt", v).apply()
    /** "zhuo"／"ji"；預設姬付（43 號規則：沒講就是姬付） */
    var draftPayer: String
        get() = p.getString("d_payer", "ji") ?: "ji"
        set(v) = p.edit().putString("d_payer", v).apply()
    /** "half"／"zhuo"／"ji" */
    var draftSplit: String
        get() = p.getString("d_split", "half") ?: "half"
        set(v) = p.edit().putString("d_split", v).apply()
    /** 「其他」輸入框打的店名 */
    var draftOther: String
        get() = p.getString("d_other", "") ?: ""
        set(v) = p.edit().putString("d_other", v).apply()
    /** 記帳頁顯示區的提示（已送出／錯誤），過 8 秒自動消失 */
    fun toast(): String? {
        val at = p.getLong("d_toast_at", 0)
        return p.getString("d_toast", null)?.takeIf { System.currentTimeMillis() - at < TOAST_MS }
    }
    fun setToast(msg: String?) = p.edit().putString("d_toast", msg).putLong("d_toast_at", System.currentTimeMillis()).apply()

    /** 小工具的店家按鈕（最多 7 個，倬 2026-12-19 定案的預設） */
    var storeButtons: List<String>
        get() = list("stores", DEFAULT_STORES)
        set(v) = putList("stores", v.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_STORES))

    // ── 帳本 ──
    var ledgerEmail: String
        get() = p.getString("ledger_email", "") ?: ""
        set(v) = p.edit().putString("ledger_email", v).apply()

    // ── 小工具各自停的頁 ──
    fun widgetPage(id: Int): Int = p.getInt("w_page_$id", 0)
    fun setWidgetPage(id: Int, page: Int) = p.edit().putInt("w_page_$id", page).apply()
    fun forgetWidget(id: Int) = p.edit().remove("w_page_$id").apply()

    // ── 備份 ──
    /** 備份用：全部設定（不含帳本登入憑證，那在 ledger_vault） */
    fun export(): JSONObject = JSONObject().apply {
        p.all.toSortedMap().forEach { (k, v) -> if (!k.startsWith("w_page_") && !k.startsWith("d_toast")) put(k, v) }
    }

    /** merge＝false 時先清掉現有設定（小工具停的頁保留） */
    fun import(o: JSONObject, merge: Boolean = true) {
        val e = p.edit()
        if (!merge) p.all.keys.filterNot { it.startsWith("w_page_") }.forEach { e.remove(it) }
        o.keys().forEach { k ->
            when (val v = o.get(k)) {
                is Boolean -> e.putBoolean(k, v)
                is Int -> e.putInt(k, v)
                is Long -> e.putLong(k, v)
                is Number -> e.putLong(k, v.toLong())
                else -> e.putString(k, v.toString())
            }
        }
        e.apply()
    }

    private fun list(key: String, def: List<String>): List<String> =
        p.getString(key, null)?.let { s -> runCatching { JSONArray(s).let { a -> (0 until a.length()).map { a.getString(it) } } }.getOrNull() } ?: def

    private fun putList(key: String, v: List<String>) = p.edit().putString(key, JSONArray(v).toString()).apply()

    companion object {
        const val NAME = "settings"
        const val MAX_STORES = 7
        const val MAX_CURRENCIES = 9
        const val TOAST_MS = 8_000L
        val DEFAULT_STORES = listOf("大全聯", "全家", "健康餐", "餐車", "IKEA", "涮金鍋", "攪攪")
        val DEFAULT_CURRENCIES = listOf("USD", "JPY", "KRW", "CNY")
        /** 「＋幣別」可選的幣別（臺銀有掛牌、FinMind 有資料） */
        val ALL_CURRENCIES = listOf("USD", "JPY", "KRW", "CNY", "EUR", "HKD", "GBP", "AUD", "SGD", "THB", "CAD", "CHF", "NZD", "VND", "MYR", "PHP", "IDR", "ZAR", "SEK")
        val CURRENCY_NAMES = mapOf(
            "USD" to "美金", "JPY" to "日圓", "KRW" to "韓元", "CNY" to "人民幣", "EUR" to "歐元", "HKD" to "港幣", "GBP" to "英鎊",
            "AUD" to "澳幣", "SGD" to "新加坡幣", "THB" to "泰銖", "CAD" to "加拿大幣", "CHF" to "瑞士法郎", "NZD" to "紐西蘭幣",
            "VND" to "越南盾", "MYR" to "馬來幣", "PHP" to "菲律賓披索", "IDR" to "印尼盾", "ZAR" to "南非幣", "SEK" to "瑞典幣",
        )
        val CURRENCY_SYMBOLS = mapOf("TWD" to "NT$", "USD" to "US$", "JPY" to "¥", "KRW" to "₩", "CNY" to "CN¥", "EUR" to "€", "HKD" to "HK$", "GBP" to "£", "THB" to "฿")
    }
}
