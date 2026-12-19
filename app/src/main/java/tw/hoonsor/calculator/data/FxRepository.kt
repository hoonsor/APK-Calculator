package tw.hoonsor.calculator.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import tw.hoonsor.calculator.core.FxCacheCodec
import tw.hoonsor.calculator.core.FxParse
import tw.hoonsor.calculator.core.FxRate
import tw.hoonsor.log.HLog
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * 臺灣銀行牌告匯率（經 FinMind 公開 API 取得）＋本機快取。
 *
 * - 來源：https://api.finmindtrade.com/api/v4/data?dataset=TaiwanExchangeRate&data_id=<幣別>&start_date=<10 天前>
 *   免 token 等級一次只能查一個幣別（不帶 data_id 會回 400），所以逐幣抓。
 * - 臺銀官網 rate.bot.com.tw 有防機器人驗證，不使用。
 * - 快取：SharedPreferences "fx_cache"，每個幣別一個 key（"rate_<幣別>"，內容見 FxCacheCodec），
 *   抓失敗不覆蓋舊值；沒網路時畫面用 cached() 並顯示其日期。
 */
class FxRepository(
    context: Context,
    private val client: OkHttpClient = defaultClient,
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * 逐幣更新。成功的寫進快取（新資料日期不早於舊快取才覆蓋），失敗的保留舊值。
     * 回傳：全部幣別都成功才 true。只要有一個成功就更新 lastUpdated()。
     */
    suspend fun refresh(currencies: List<String>): Boolean = withContext(Dispatchers.IO) {
        val list = currencies.map { it.trim().uppercase() }.filter { it.isNotEmpty() && it != "TWD" }.distinct()
        if (list.isEmpty()) return@withContext true
        val startDate = LocalDate.now(TAIPEI).minusDays(10).toString()
        var ok = 0
        var lastCode = -1
        for (cur in list) {
            val rate = try {
                fetchOne(cur, startDate) { lastCode = it }
            } catch (e: Exception) {
                HLog.w(TAG, "抓取失敗 host=$HOST 錯誤=${e.javaClass.simpleName}")
                null
            }
            if (rate != null) {
                val old = cached(cur)
                if (old == null || rate.date >= old.date) {
                    prefs.edit().putString(KEY_PREFIX + cur, FxCacheCodec.encode(rate)).apply()
                }
                ok++
            }
        }
        if (ok > 0) prefs.edit().putLong(KEY_UPDATED, System.currentTimeMillis()).apply()
        HLog.i(TAG, "更新 host=$HOST 最後狀態碼=$lastCode 成功 $ok/${list.size} 幣")
        ok == list.size
    }

    /** 抓單一幣別；HTTP 非 200、內容不是 success 或沒有資料回 null。 */
    private fun fetchOne(currency: String, startDate: String, onCode: (Int) -> Unit): FxRate? {
        val url = BASE_URL.toHttpUrl().newBuilder()
            .addQueryParameter("dataset", "TaiwanExchangeRate")
            .addQueryParameter("data_id", currency)
            .addQueryParameter("start_date", startDate)
            .build()
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { resp ->
            onCode(resp.code)
            if (!resp.isSuccessful) return null
            val body = resp.body?.string() ?: return null
            return FxParse.parseFinMind(body).firstOrNull { it.currency == currency }
        }
    }

    /** 快取中的匯率；沒有回 null。 */
    fun cached(currency: String): FxRate? =
        FxCacheCodec.decode(prefs.getString(KEY_PREFIX + currency.trim().uppercase(), null))

    /** 最近一次成功更新的時間（epoch 毫秒）；從未成功回 0。 */
    fun lastUpdated(): Long = prefs.getLong(KEY_UPDATED, 0L)

    companion object {
        private const val TAG = "Fx"
        private const val PREFS = "fx_cache"
        private const val KEY_PREFIX = "rate_"
        private const val KEY_UPDATED = "last_updated"
        private const val HOST = "api.finmindtrade.com"
        private const val BASE_URL = "https://$HOST/api/v4/data"
        private val TAIPEI: ZoneId = ZoneId.of("Asia/Taipei")

        private val defaultClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .callTimeout(20, TimeUnit.SECONDS)
                .build()
        }
    }
}
