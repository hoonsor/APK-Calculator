package tw.hoonsor.calculator.core

import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * 某幣別某一天的臺灣銀行牌告匯率（1 外幣 = ? 台幣）。
 * 沒有該價格（例如 KRW 沒有即期價）時為 null。
 */
data class FxRate(
    val currency: String,
    val date: String, // yyyy-MM-dd
    val spotBuy: BigDecimal?,
    val spotSell: BigDecimal?,
    val cashBuy: BigDecimal?,
    val cashSell: BigDecimal?,
)

/** 換算結果：value 已依目標幣別取好小數位；rate 是實際用的匯率；rateLabel 例「即期賣出」。 */
data class FxResult(val value: BigDecimal, val rate: BigDecimal, val rateLabel: String)

object FxMath {
    /** 換成這些幣別時取整數，其他取 2 位。 */
    private val INTEGER_CURRENCIES = setOf("JPY", "KRW")

    private fun scaleOf(target: String) = if (target.uppercase() in INTEGER_CURRENCIES) 0 else 2

    /** 依方向挑匯率：台幣→外幣用賣出，外幣→台幣用買入；沒有即期價退回現金價。 */
    fun pickRate(r: FxRate, twdToForeign: Boolean): Pair<BigDecimal, String>? =
        if (twdToForeign) {
            r.spotSell?.let { it to "即期賣出" } ?: r.cashSell?.let { it to "現金賣出" }
        } else {
            r.spotBuy?.let { it to "即期買入" } ?: r.cashBuy?.let { it to "現金買入" }
        }

    /**
     * 換算（倬 2026-12-19 定案）：
     * - 台幣換外幣：amount ÷ 即期賣出
     * - 外幣換台幣：amount × 即期買入
     * 小數位：換成 JPY、KRW 取整數，其他 2 位，HALF_UP。都沒有價回 null。
     */
    fun convert(amount: BigDecimal, r: FxRate, twdToForeign: Boolean): FxResult? {
        val (rate, label) = pickRate(r, twdToForeign) ?: return null
        if (rate.signum() <= 0) return null
        val value = if (twdToForeign) {
            amount.divide(rate, scaleOf(r.currency), RoundingMode.HALF_UP)
        } else {
            amount.multiply(rate).setScale(scaleOf("TWD"), RoundingMode.HALF_UP)
        }
        return FxResult(value, rate, label)
    }

    /** 小工具右上角文字，例「臺銀 12/19 即期賣出 0.2105」；沒有價時「臺銀 12/19 無匯率」。 */
    fun headerLabel(r: FxRate, twdToForeign: Boolean): String {
        val md = shortDate(r.date)
        val picked = pickRate(r, twdToForeign) ?: return "臺銀 $md 無匯率"
        return "臺銀 $md ${picked.second} ${picked.first.stripTrailingZeros().toPlainString()}"
    }

    /** yyyy-MM-dd → M/d；格式不對就原樣回傳。 */
    fun shortDate(date: String): String {
        val p = date.split('-')
        if (p.size != 3) return date
        val m = p[1].toIntOrNull() ?: return date
        val d = p[2].toIntOrNull() ?: return date
        return "$m/$d"
    }
}

object FxParse {
    /**
     * 解析 FinMind TaiwanExchangeRate 回應；每個幣別只留最新日期一筆。
     * 值為 0、負數、缺值或無法解析都當 null。status 不是 200 或格式不對回空清單。
     */
    fun parseFinMind(json: String): List<FxRate> {
        val root = try {
            JSONObject(json)
        } catch (e: Exception) {
            return emptyList()
        }
        if (root.optInt("status", 0) != 200) return emptyList()
        val data = root.optJSONArray("data") ?: return emptyList()
        val latest = LinkedHashMap<String, FxRate>()
        for (i in 0 until data.length()) {
            val o = data.optJSONObject(i) ?: continue
            val cur = o.optString("currency", "").trim().uppercase()
            val date = o.optString("date", "").trim()
            if (cur.isEmpty() || !DATE_RE.matches(date)) continue
            val rate = FxRate(
                currency = cur,
                date = date,
                spotBuy = positive(o.opt("spot_buy")),
                spotSell = positive(o.opt("spot_sell")),
                cashBuy = positive(o.opt("cash_buy")),
                cashSell = positive(o.opt("cash_sell")),
            )
            val old = latest[cur]
            if (old == null || date >= old.date) latest[cur] = rate
        }
        return latest.values.toList()
    }

    private val DATE_RE = Regex("""\d{4}-\d{2}-\d{2}""")

    /** 轉成正的 BigDecimal；0、負數、NaN、缺值回 null。用字串轉，避免浮點誤差。 */
    internal fun positive(v: Any?): BigDecimal? {
        if (v == null || v == JSONObject.NULL) return null
        val s = v.toString().trim()
        if (s.isEmpty()) return null
        val d = try {
            BigDecimal(s)
        } catch (e: NumberFormatException) {
            return null
        }
        return if (d.signum() > 0) d.stripTrailingZeros() else null
    }
}

/** 匯率快取的 JSON 格式（FxRepository 存進 SharedPreferences 用，獨立出來方便測試）。 */
object FxCacheCodec {
    fun encode(r: FxRate): String = JSONObject().apply {
        put("currency", r.currency)
        put("date", r.date)
        // 存字串，讀回來不經過 double
        r.spotBuy?.let { put("spot_buy", it.toPlainString()) }
        r.spotSell?.let { put("spot_sell", it.toPlainString()) }
        r.cashBuy?.let { put("cash_buy", it.toPlainString()) }
        r.cashSell?.let { put("cash_sell", it.toPlainString()) }
    }.toString()

    fun decode(s: String?): FxRate? {
        if (s.isNullOrBlank()) return null
        return try {
            val o = JSONObject(s)
            val cur = o.optString("currency", "")
            val date = o.optString("date", "")
            if (cur.isEmpty() || date.isEmpty()) return null
            FxRate(
                currency = cur,
                date = date,
                spotBuy = FxParse.positive(o.opt("spot_buy")),
                spotSell = FxParse.positive(o.opt("spot_sell")),
                cashBuy = FxParse.positive(o.opt("cash_buy")),
                cashSell = FxParse.positive(o.opt("cash_sell")),
            )
        } catch (e: Exception) {
            null
        }
    }
}
