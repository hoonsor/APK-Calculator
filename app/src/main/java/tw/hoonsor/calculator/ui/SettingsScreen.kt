package tw.hoonsor.calculator.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import tw.hoonsor.agent.HoonsorAgent
import tw.hoonsor.calculator.BuildConfig
import tw.hoonsor.calculator.Graph
import tw.hoonsor.calculator.agent.CalcAgentCatalog
import tw.hoonsor.calculator.backup.Backup
import tw.hoonsor.calculator.data.Settings
import tw.hoonsor.calculator.ui.theme.Palette
import tw.hoonsor.calculator.widget.CalcWidget
import tw.hoonsor.calculator.widget.CalcWidgetProvider
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 設定：店家按鈕、幣別、帳本帳號、備份、Log、健康檢查、API 測試台 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(req: MainActivity.Request?, consumed: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = Graph.settings
    val scroll = rememberScrollState()
    var tick by remember { mutableIntStateOf(0) }
    var importMerge by remember { mutableStateOf(false) }
    fun toast(m: String) = Toast.makeText(ctx, m, Toast.LENGTH_LONG).show()
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Backup.import(ctx, uri, importMerge) } }
            r.onSuccess { toast("已匯入備份（${if (importMerge) "合併" else "取代"}）"); tick++; CalcWidget.renderAll(ctx) }.onFailure { toast("匯入失敗：${it.message}") }
        }
    }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch { withContext(Dispatchers.IO) { runCatching { Backup.writeTo(ctx, uri) } }.onSuccess { toast("已存檔") }.onFailure { toast("存檔失敗：${it.message}") } }
    }
    LaunchedEffect(req) {
        if (req?.section == MainActivity.SECTION_IMPORT) { importMerge = req.importMode == "merge"; importer.launch(arrayOf("application/zip", "application/octet-stream")) }
        if (req?.section == MainActivity.SECTION_CURRENCIES) scroll.animateScrollTo(0)
        if (req != null) consumed()
    }

    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // ── 幣別 ──
        var currencies by remember(tick) { mutableStateOf(s.fxCurrencies) }
        Section("小工具的幣別（點一下加入或移除，最多 ${Settings.MAX_CURRENCIES} 個）") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Settings.ALL_CURRENCIES.forEach { c ->
                    val on = c in currencies
                    Chip("$c ${Settings.CURRENCY_NAMES[c] ?: ""}", on = on) {
                        val next = if (on) currencies - c else if (currencies.size < Settings.MAX_CURRENCIES) currencies + c else currencies
                        if (next.isNotEmpty()) { currencies = next; s.fxCurrencies = next }
                        if (!on) scope.launch { runCatching { Graph.fx.refresh(listOf(c)) } }
                    }
                }
            }
            val updated = Graph.fx.lastUpdated()
            Body("匯率來源：臺灣銀行牌告（經 FinMind 公開資料），每 6 小時更新；上次更新：" +
                (if (updated == 0L) "還沒抓過" else SimpleDateFormat("M/d HH:mm", Locale.TAIWAN).format(Date(updated))), Palette.mute, 12)
            Btn("立即更新匯率") {
                scope.launch {
                    val ok = runCatching { Graph.fx.refresh(s.fxCurrencies) }.getOrDefault(false)
                    toast(if (ok) "匯率已更新" else "有幣別沒抓到，可能沒網路"); tick++; CalcWidget.renderAll(ctx)
                }
            }
        }

        // ── 店家按鈕 ──
        var stores by remember(tick) { mutableStateOf(s.storeButtons) }
        var newStore by remember { mutableStateOf("") }
        Section("記帳的店家按鈕（最多 ${Settings.MAX_STORES} 個）") {
            stores.forEachIndexed { i, name ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(name, color = Palette.ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Btn("↑", enabled = i > 0) { stores = stores.toMutableList().apply { add(i - 1, removeAt(i)) }; s.storeButtons = stores }
                    Btn("↓", enabled = i < stores.size - 1) { stores = stores.toMutableList().apply { add(i + 1, removeAt(i)) }; s.storeButtons = stores }
                    Btn("刪除", danger = true) { stores = stores - name; s.storeButtons = stores }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(newStore, { newStore = it.take(8) }, "新增店家（最多 8 字）", Modifier.weight(1f))
                Btn("加入", primary = true, enabled = newStore.isNotBlank() && stores.size < Settings.MAX_STORES) {
                    stores = stores + newStore.trim(); s.storeButtons = stores; newStore = ""
                }
            }
            Btn("恢復預設店家") { stores = Settings.DEFAULT_STORES; s.storeButtons = stores }
        }

        // ── 帳本帳號 ──
        Section("倬姬帳本") {
            val logged = remember(tick) { Graph.ledger.isLoggedIn() }
            Body(if (logged) "已登入（${s.ledgerEmail.ifBlank { "Email 未記錄" }}）" else "還沒登入：到「帳本」分頁登入", Palette.inkSoft, 13)
            Body("網站：voice-ledger-nine.vercel.app；待送出 ${Graph.ledger.pending().size} 筆", Palette.mute, 12)
            if (logged) Btn("登出", danger = true) {
                scope.launch { runCatching { Graph.ledger.logout() }; tick++; toast("已登出（待送出的帳保留）") }
            }
        }

        // ── 備份 ──
        Section("備份") {
            Body("備份內容：店家按鈕、幣別、記憶值、記帳草稿、還沒送出的帳。帳本登入不備份（換手機重新登入）。", Palette.mute, 12)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Btn("分享備份", primary = true) {
                    scope.launch { withContext(Dispatchers.IO) { runCatching { Backup.export(ctx) } }.onSuccess { ctx.startActivity(Backup.shareIntent(ctx, it)) }.onFailure { toast("備份失敗：${it.message}") } }
                }
                Btn("存到下載") {
                    scope.launch { withContext(Dispatchers.IO) { runCatching { Backup.saveToDownloads(ctx) } }.onSuccess { toast("已存到下載資料夾：$it") }.onFailure { toast("備份失敗：${it.message}") } }
                }
                Btn("存成檔案") { saver.launch(Backup.fileName()) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Btn("匯入（合併）") { importMerge = true; importer.launch(arrayOf("application/zip", "application/octet-stream")) }
                Btn("匯入（取代）", danger = true) { importMerge = false; importer.launch(arrayOf("application/zip", "application/octet-stream")) }
            }
            if (remember(tick) { Backup.hasUndo(ctx) }) Btn("復原到匯入前") {
                if (Backup.undoImport(ctx)) { toast("已復原到匯入前的設定"); tick++; CalcWidget.renderAll(ctx) }
            }
            AutoBackupBlock()
        }

        Section("問題排查紀錄") { LogBlock() }

        HealthSection(tick) { tick++ }
        ApiTestBench()
        Body("Hoonsor 計算機 ${BuildConfig.VERSION_NAME}${if (BuildConfig.APPLICATION_ID.endsWith(".lab")) "（LAB）" else ""}", Palette.mute, 12)
    }
}

@Composable
private fun HealthSection(tick: Int, refresh: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<String?>(null) }
    Section("健康檢查") {
        val widgets = AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, CalcWidgetProvider::class.java)).size
        val pending = Graph.ledger.pending()
        val items = listOf(
            (widgets > 0) to "桌面小工具：${if (widgets > 0) "$widgets 個" else "還沒放（長按桌面 → 小工具 → Hoonsor 計算機）"}",
            Graph.ledger.isLoggedIn() to "倬姬帳本：${if (Graph.ledger.isLoggedIn()) "已登入" else "未登入"}",
            pending.none { it.error != null } to "待送出：${pending.size} 筆" + (pending.count { it.error != null }.takeIf { it > 0 }?.let { "（$it 筆被拒收，要到帳本分頁修改）" } ?: ""),
            (Graph.fx.lastUpdated() > 0) to "匯率：${if (Graph.fx.lastUpdated() > 0) "已有資料" else "還沒抓過"}",
        )
        items.forEach { (ok, text) -> Body((if (ok) "● " else "▲ ") + text, if (ok) Palette.okInk else Palette.amber, 13) }
        Body("ColorOS：設定 → 應用程式 → Hoonsor 計算機 → 允許「自動啟動」與「關聯啟動」，背景補送與語音總控才叫得動（選單名稱依版本可能不同，未在倬的手機上確認）。", Palette.mute, 12)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("測試匯率連線") {
                scope.launch {
                    val t = System.currentTimeMillis()
                    val ok = runCatching { Graph.fx.refresh(listOf("USD")) }.getOrDefault(false)
                    result = if (ok) "匯率連線正常（${System.currentTimeMillis() - t} ms）" else "匯率連線失敗"; refresh()
                }
            }
            Btn("測試帳本連線") {
                scope.launch {
                    result = runCatching { Graph.ledger.me() }.fold({ "帳本連線正常：${it.name}" }, { "帳本：${it.message}" }); refresh()
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("放到桌面", primary = widgets == 0) {
                val m = AppWidgetManager.getInstance(ctx)
                result = if (m.isRequestPinAppWidgetSupported && m.requestPinAppWidget(ComponentName(ctx, CalcWidgetProvider::class.java), null, null))
                    "請在跳出的視窗按「新增」" else "這個桌面不支援自動放置，請長按桌面 → 小工具 → Hoonsor 計算機"
            }
            Btn("重畫小工具") { CalcWidget.renderAll(ctx); result = "已重畫 ${CalcWidget.ids(ctx).size} 個小工具" }
        }
        result?.let { Body(it, Palette.ink, 13) }
    }
}

/** API 測試台：直接呼叫自己的 AgentProvider（跟語音總控走同一條路） */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ApiTestBench() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val names = CalcAgentCatalog.actions.map { it.getString("name") }
    var action by remember { mutableStateOf(names.first()) }
    var params by remember { mutableStateOf("""{"expression":"3500*1.05-200"}""") }
    var dry by remember { mutableStateOf(true) }
    var out by remember { mutableStateOf("") }
    val samples = mapOf(
        "calc_evaluate" to """{"expression":"3500*1.05-200"}""", "fx_convert" to """{"amount":10000,"from":"TWD","to":"JPY"}""",
        "fx_rate" to """{"currency":"JPY"}""", "ledger_recent" to """{"count":3}""", "backup_import" to """{"mode":"merge"}""",
    )
    Section("API 測試台（語音總控會呼叫的動作）") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            names.forEach { n -> Chip(n, on = n == action) { action = n; params = samples[n] ?: "{}" } }
        }
        Field(params, { params = it }, "參數 JSON")
        ToggleRow("dryRun（只說會做什麼，不真的做）", null, dry) { dry = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("執行", primary = true) {
                scope.launch {
                    out = withContext(Dispatchers.IO) {
                        runCatching {
                            val req = JSONObject().put("requestId", "bench").put("action", action).put("params", JSONObject(params.ifBlank { "{}" })).put("dryRun", dry)
                            val b = ctx.contentResolver.call(Uri.parse("content://${ctx.packageName}.agent"), "execute", null,
                                Bundle().apply { putString(HoonsorAgent.EXTRA_JSON, req.toString()) })
                            JSONObject(b?.getString(HoonsorAgent.EXTRA_JSON) ?: "{}").toString(2)
                        }.getOrElse { "錯誤：${it.message}" }
                    }
                }
            }
            Btn("health") {
                scope.launch {
                    out = withContext(Dispatchers.IO) {
                        runCatching {
                            val b = ctx.contentResolver.call(Uri.parse("content://${ctx.packageName}.agent"), "health", null, null)
                            JSONObject(b?.getString(HoonsorAgent.EXTRA_JSON) ?: "{}").toString(2)
                        }.getOrElse { "錯誤：${it.message}" }
                    }
                }
            }
        }
        if (out.isNotEmpty()) Text(out, color = Palette.inkSoft, fontSize = 12.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
    }
}
