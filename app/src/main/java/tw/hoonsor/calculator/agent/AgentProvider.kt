package tw.hoonsor.calculator.agent

import android.content.Intent
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import tw.hoonsor.agent.AgentRequest
import tw.hoonsor.agent.HoonsorAgent
import tw.hoonsor.agent.HoonsorAgentProvider
import tw.hoonsor.calculator.BuildConfig
import tw.hoonsor.calculator.Graph
import tw.hoonsor.calculator.backup.Backup
import tw.hoonsor.calculator.core.CalcEngine
import tw.hoonsor.calculator.core.FxMath
import tw.hoonsor.calculator.core.FxRate
import tw.hoonsor.calculator.data.Settings
import tw.hoonsor.calculator.ui.MainActivity
import tw.hoonsor.log.HLog
import java.math.BigDecimal

/** Agent API（語音總控呼叫）。動作說明見 docs/AGENT_API.md；summary 會被直接唸出 */
class AgentProvider : HoonsorAgentProvider() {
    override fun onCreate(): Boolean {
        context?.let { Graph.init(it) }
        return true
    }

    override fun describe(): JSONObject = CalcAgentCatalog.describe(BuildConfig.VERSION_NAME)
        .put("package", context?.packageName ?: CalcAgentCatalog.PACKAGE)

    override fun timeoutMs(action: String): Long = when (action) {
        "calc_evaluate", "backup_import" -> 5_000L
        else -> 15_000L
    }

    override fun health(): JSONObject {
        val issues = JSONArray()
        val ctx = context ?: return JSONObject().put("ok", false).put("issues", issues.put("APP 尚未啟動"))
        Graph.init(ctx)
        if (!Graph.ledger.isLoggedIn()) issues.put("還沒登入倬姬帳本")
        val waiting = Graph.ledger.pending()
        if (waiting.any { it.error != null }) issues.put("有 ${waiting.count { it.error != null }} 筆帳被帳本拒收，要在 APP 裡修改")
        if (Graph.fx.lastUpdated() == 0L) issues.put("還沒抓過匯率")
        return JSONObject().put("ok", issues.length() == 0).put("issues", issues)
    }

    override fun execute(request: AgentRequest): JSONObject {
        val started = System.currentTimeMillis()
        val result = executeInner(request)
        val code = if (result.optBoolean("ok")) "ok" else result.optJSONObject("error")?.optString("code") ?: "error"
        HLog.i("Agent", "execute ${request.action}${if (request.dryRun) "（dryRun）" else ""} → $code（${System.currentTimeMillis() - started} ms）")
        return result
    }

    private fun executeInner(request: AgentRequest): JSONObject = runBlocking {
        val ctx = context!!
        Graph.init(ctx)
        val p = request.params
        try {
            when (request.action) {
                "calc_evaluate" -> calc(p.optString("expression"))
                "fx_convert" -> fxConvert(p)
                "fx_rate" -> fxRate(p.optString("currency"))
                "ledger_recent" -> recent(p.optInt("count", 3).coerceIn(1, 10))
                "ledger_balance" -> balance()
                "backup_export" -> {
                    if (request.dryRun) return@runBlocking HoonsorAgent.ok("會把計算機設定備份到下載資料夾。")
                    val name = Backup.saveToDownloads(ctx)
                    HoonsorAgent.ok("計算機設定已經備份到下載資料夾，檔名 $name。", JSONObject().put("file", name))
                }
                "log_upload" -> {
                    if (request.dryRun) return@runBlocking HoonsorAgent.ok("會把計算機的 Log 存到備份資料夾。")
                    val file = try { HLog.upload(ctx, HLog.REASON_VOICE) } catch (e: Exception) {
                        return@runBlocking HoonsorAgent.fail(HoonsorAgent.INTERNAL, "Log 上傳失敗：${e.message}")
                    }
                    HoonsorAgent.ok("已經把計算機的 Log 傳上去了，Dropsync 同步後電腦就看得到。", JSONObject().put("file", file))
                }
                "backup_import" -> {
                    val mode = p.optString("mode", "replace").ifBlank { "replace" }
                    val token = "import-$mode"
                    if (request.confirmToken != token) return@runBlocking HoonsorAgent.needsConfirmation("匯入備份會覆蓋目前的計算機設定（匯入前會先自動備份），確定要開啟檔案選擇畫面嗎？", token)
                    val intent = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra(MainActivity.EXTRA_SECTION, MainActivity.SECTION_IMPORT).putExtra(MainActivity.EXTRA_IMPORT_MODE, mode)
                    HoonsorAgent.fail(HoonsorAgent.NEEDS_UI, "請在計算機 APP 選擇備份檔。", JSONObject().put("intentUri", intent.toUri(Intent.URI_INTENT_SCHEME)).put("leavesApp", true))
                }
                else -> HoonsorAgent.fail(HoonsorAgent.NOT_FOUND, "計算機沒有這個動作：${request.action}")
            }
        } catch (e: Exception) {
            HLog.e("Agent", "execute ${request.action} 例外", e)
            HoonsorAgent.fail(HoonsorAgent.INTERNAL, "計算機現在出了點問題，等一下再試一次。")
        }
    }

    private fun calc(expr: String): JSONObject {
        if (expr.isBlank()) return HoonsorAgent.fail(HoonsorAgent.INVALID_PARAMS, "要算什麼？請說一個算式。")
        val clean = expr.replace(" ", "").replace("*", "×").replace("/", "÷").replace("x", "×").replace("X", "×")
        val v = CalcEngine.evaluate(clean) ?: return HoonsorAgent.fail(HoonsorAgent.INVALID_PARAMS, "這個算式算不出來，可能有除以零或寫法不對。")
        val text = CalcEngine.format(v)
        return HoonsorAgent.ok("答案是 $text。", JSONObject().put("expression", clean).put("result", CalcEngine.raw(v)))
    }

    private fun name(code: String) = if (code == "TWD") "台幣" else Settings.CURRENCY_NAMES[code] ?: code

    /** 有快取就用；沒有或超過 12 小時先抓一次 */
    private suspend fun rateOf(cur: String): FxRate? {
        val cached = Graph.fx.cached(cur)
        if (cached == null || System.currentTimeMillis() - Graph.fx.lastUpdated() > 12 * 3600_000L) runCatching { Graph.fx.refresh(listOf(cur)) }
        return Graph.fx.cached(cur)
    }

    private suspend fun fxConvert(p: JSONObject): JSONObject {
        val amount = runCatching { BigDecimal(p.get("amount").toString()) }.getOrNull()
            ?: return HoonsorAgent.fail(HoonsorAgent.INVALID_PARAMS, "要換多少錢？請說金額。")
        val from = p.optString("from", "TWD").ifBlank { "TWD" }.uppercase()
        val to = p.optString("to", "TWD").ifBlank { "TWD" }.uppercase()
        if ((from == "TWD") == (to == "TWD")) return HoonsorAgent.fail(HoonsorAgent.INVALID_PARAMS, "我只會台幣跟外幣互換，請說要從台幣換哪一種外幣，或哪一種外幣換台幣。")
        val cur = if (from == "TWD") to else from
        val out = from == "TWD"
        val r = rateOf(cur) ?: return HoonsorAgent.fail(HoonsorAgent.NOT_FOUND, "查不到${name(cur)}的匯率，可能是網路不通或臺銀沒有掛牌。")
        val res = FxMath.convert(amount, r, out) ?: return HoonsorAgent.fail(HoonsorAgent.NOT_FOUND, "臺銀今天沒有${name(cur)}的匯率。")
        val s = "${CalcEngine.format(amount)} ${name(from)}大約是 ${CalcEngine.format(res.value, 2)} ${name(to)}，用臺銀 ${FxMath.shortDate(r.date)} 的${res.rateLabel} ${res.rate.toPlainString()}。"
        return HoonsorAgent.ok(s, JSONObject().put("amount", amount.toPlainString()).put("from", from).put("to", to)
            .put("result", res.value.toPlainString()).put("rate", res.rate.toPlainString()).put("rateType", res.rateLabel).put("date", r.date))
    }

    private suspend fun fxRate(c: String): JSONObject {
        val cur = c.trim().uppercase()
        if (cur.isEmpty() || cur == "TWD") return HoonsorAgent.fail(HoonsorAgent.INVALID_PARAMS, "要查哪一種外幣的匯率？")
        val r = rateOf(cur) ?: return HoonsorAgent.fail(HoonsorAgent.NOT_FOUND, "查不到${name(cur)}的匯率，可能是網路不通或臺銀沒有掛牌。")
        val buy = FxMath.pickRate(r, twdToForeign = false)
        val sell = FxMath.pickRate(r, twdToForeign = true)
        if (buy == null && sell == null) return HoonsorAgent.fail(HoonsorAgent.NOT_FOUND, "臺銀今天沒有${name(cur)}的匯率。")
        val parts = listOfNotNull(sell?.let { "${it.second} ${it.first.toPlainString()}" }, buy?.let { "${it.second} ${it.first.toPlainString()}" })
        return HoonsorAgent.ok("臺銀 ${FxMath.shortDate(r.date)} ${name(cur)}：${parts.joinToString("，")}。",
            JSONObject().put("currency", cur).put("date", r.date).put("sell", sell?.first?.toPlainString()).put("buy", buy?.first?.toPlainString()))
    }

    private suspend fun recent(count: Int): JSONObject {
        if (!Graph.ledger.isLoggedIn() && Graph.ledger.pending().isEmpty()) return HoonsorAgent.fail(HoonsorAgent.PERMISSION_DENIED, "計算機還沒登入倬姬帳本，請先打開計算機 APP 登入。")
        runCatching { Graph.ledger.refreshRecent() }
        val rows = Graph.ledger.cachedRecent().take(count)
        if (rows.isEmpty()) return HoonsorAgent.ok("帳本裡還沒有紀錄。")
        val said = rows.joinToString("；") { r ->
            val tag = if (r.pending) "，待送出" else ""
            "${r.item} ${r.amount} 元，${r.payer.label}付${r.label}$tag"
        }
        val arr = JSONArray(rows.map { JSONObject().put("item", it.item).put("amount", it.amount).put("payer", it.payer.wire).put("split", it.split.wire).put("pending", it.pending).put("occurredAt", it.occurredAt) })
        return HoonsorAgent.ok("最近 ${rows.size} 筆：$said。", JSONObject().put("entries", arr))
    }

    private suspend fun balance(): JSONObject {
        if (!Graph.ledger.isLoggedIn()) return HoonsorAgent.fail(HoonsorAgent.PERMISSION_DENIED, "計算機還沒登入倬姬帳本，請先打開計算機 APP 登入。")
        runCatching { Graph.ledger.refreshRecent() }
        val b = Graph.ledger.cachedBalance() ?: return HoonsorAgent.fail(HoonsorAgent.INTERNAL, "現在連不上帳本，等一下再問我。")
        val s = when {
            b > 0 -> "倬目前多付了 ${"%,d".format(b)} 元。"
            b < 0 -> "倬目前欠姬 ${"%,d".format(-b)} 元。"
            else -> "目前兩個人剛好打平。"
        }
        val waiting = Graph.ledger.pending().size
        return HoonsorAgent.ok(if (waiting > 0) s + "另外有 $waiting 筆還沒送出，沒算進去。" else s, JSONObject().put("balance", b).put("pending", waiting))
    }
}
