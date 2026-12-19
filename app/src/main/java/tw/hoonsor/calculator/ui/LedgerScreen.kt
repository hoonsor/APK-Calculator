package tw.hoonsor.calculator.ui

import android.widget.Toast
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import tw.hoonsor.calculator.Graph
import tw.hoonsor.log.HLog
import tw.hoonsor.calculator.ledgerTransfer
import tw.hoonsor.calculator.core.Entry
import tw.hoonsor.calculator.core.EntryDraft
import tw.hoonsor.calculator.core.Kind
import tw.hoonsor.calculator.core.EntryPatch
import tw.hoonsor.calculator.core.Person
import tw.hoonsor.calculator.core.Split
import tw.hoonsor.calculator.data.LedgerException
import tw.hoonsor.calculator.data.QueuedDraft
import tw.hoonsor.calculator.ui.theme.Palette
import tw.hoonsor.calculator.widget.CalcWidget
import java.time.OffsetDateTime
import java.time.ZoneId

private const val PAGE_SIZE = 20

/** 錯誤訊息只顯示給倬看，不寫進 Log（Log 只記狀態碼，在 LedgerRepository 裡） */
/** 錯誤訊息：帳本回的用原文；網路類給白話；其他記進 Log 再給類別名稱 */
private fun msg(e: Throwable): String = when (e) {
    is LedgerException -> e.message ?: "帳本回應錯誤"
    is java.net.UnknownHostException, is java.net.ConnectException -> "連不上帳本，請確認網路"
    is java.net.SocketTimeoutException, is java.io.InterruptedIOException -> "帳本回應太慢，等一下再試"
    else -> { HLog.e("Ledger", "畫面錯誤", e); "發生錯誤：${e.javaClass.simpleName}" }
}

private fun day(iso: String?): String = runCatching {
    val d = OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.of("Asia/Taipei"))
    "${d.monthValue}/${d.dayOfMonth}"
}.getOrDefault("")

/** 帳本分頁（F13）：登入、新增（詳細）、待送出、帳本紀錄分頁（修改、刪除、還原） */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LedgerScreen(req: MainActivity.Request?, consumed: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = Graph.ledger
    var tick by remember { mutableIntStateOf(0) }
    var loggedIn by remember { mutableStateOf(repo.isLoggedIn()) }
    var page by remember { mutableIntStateOf(1) }
    var trash by remember { mutableStateOf(false) }
    var entries by remember { mutableStateOf<List<Entry>>(emptyList()) }
    var total by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Entry?>(null) }
    var editingPending by remember { mutableStateOf<QueuedDraft?>(null) }
    var newEntry by remember { mutableStateOf(false) }
    var newTransfer by remember { mutableStateOf(false) }
    val pending = remember(tick) { repo.pending() }
    val balance = remember(tick) { repo.cachedBalance() }

    fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_LONG).show()
    fun changed() { tick++; CalcWidget.renderAll(ctx) }

    LaunchedEffect(req) {
        when {
            req == null -> {}
            req.section == MainActivity.SECTION_NEW_ENTRY -> newEntry = true
            req.localId != null -> editingPending = repo.pending().firstOrNull { it.localId == req.localId }
            req.entryId != null -> runCatching { repo.entry(req.entryId) }.onSuccess { editing = it }.onFailure { if (it !is CancellationException) toast(msg(it)) }
        }
        if (req != null) consumed()
    }
    LaunchedEffect(loggedIn, page, trash, tick) {
        if (!loggedIn) return@LaunchedEffect
        loading = true; error = null
        try {
            if (pending.any { it.error == null }) runCatching { repo.flush() }
            runCatching { repo.refreshRecent() }
            val p = repo.entries(page, PAGE_SIZE, trash)
            entries = p.entries; total = p.total; error = null
        } catch (e: CancellationException) {
            // 換頁、送出後重整時舊的讀取被取消：正常，不是錯誤（倬 2026-12-20 回報出現 LeftCompositionCancellationException）
            throw e
        } catch (e: Exception) {
            if ((e as? LedgerException)?.isUnauthorized == true) loggedIn = false
            error = msg(e)
        }
        loading = false
    }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("倬預付餘額", color = Palette.mute, fontSize = 12.sp)
                    Text(balance?.let { (if (it >= 0) "+" else "−") + "%,d".format(kotlin.math.abs(it)) } ?: "—", color = Palette.okInk, fontSize = 28.sp)
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Btn("＋ 記一筆", primary = true) { newEntry = true }
                    Btn("＋ 倬匯入") { newTransfer = true }
                }
            }
        }
        if (!loggedIn) item { LoginCard { loggedIn = true; changed() } }
        if (pending.isNotEmpty()) {
            item { Text("待送出 ${pending.size} 筆（連上網、登入後自動補送）", color = Palette.amber, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
            items(pending, key = { it.localId }) { q ->
                Row2(day(q.draft.occurredAt), q.draft.item, q.draft.amount, q.error?.let { "被拒收：$it" } ?: "待送出・${rowLabel(q.draft)}", warn = true) { editingPending = q }
            }
        }
        if (loggedIn) {
            item {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (trash) "垃圾桶" else "帳本紀錄", color = Palette.amber, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Chip("紀錄", on = !trash) { trash = false; page = 1 }
                    Chip("垃圾桶", on = trash) { trash = true; page = 1 }
                }
            }
            error?.let { e -> item { Body(e, Palette.danger, 13) } }
            if (loading && entries.isEmpty()) item { Body("讀取中…", Palette.mute, 13) }
            if (!loading && entries.isEmpty() && error == null) item { Body(if (trash) "垃圾桶是空的" else "還沒有紀錄", Palette.mute, 13) }
            items(entries, key = { it.id }) { e ->
                Row2(day(e.occurredAt), e.item, e.amount, if (trash) "已刪除・點一下還原" else rowLabel(e.draft)) {
                    if (trash) scope.launch {
                        runCatching { repo.restore(e.id) }.onSuccess { toast("已還原：${e.item}"); changed() }.onFailure { if (it !is CancellationException) toast(msg(it)) }
                    } else editing = e
                }
            }
            item {
                val pages = maxOf(1, (total + PAGE_SIZE - 1) / PAGE_SIZE)
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn("上一頁", enabled = page > 1) { page-- }
                    Text("第 $page／$pages 頁・共 $total 筆", color = Palette.mute, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Btn("下一頁", enabled = page < pages) { page++ }
                }
            }
        }
    }

    if (newEntry) EntryDialog("記一筆", EntryDraft(item = Graph.settings.draftStore, amount = Graph.settings.draftAmount.toIntOrNull() ?: 0,
        payer = Person.of(Graph.settings.draftPayer), split = Split.of(Graph.settings.draftSplit)), onDismiss = { newEntry = false }) { d ->
        scope.launch {
            val m = Graph.ledgerAdd(d.item, d.amount, d.payer.wire, d.split.wire, d.note)
            toast(m)
            if (m.startsWith("✓") || m.startsWith("⏳")) { Graph.settings.draftAmount = ""; newEntry = false; changed() }
        }
    }
    if (newTransfer) EntryDialog("倬匯入金額", EntryDraft(item = "倬匯款給姬", amount = 0, payer = Person.ZHUO, kind = Kind.TRANSFER, category = "轉帳"),
        onDismiss = { newTransfer = false }) { d ->
        scope.launch {
            val m = Graph.ledgerTransfer(d.amount, d.payer, d.note)
            toast(m)
            if (m.startsWith("✓") || m.startsWith("⏳")) { newTransfer = false; changed() }
        }
    }
    editing?.let { e ->
        EntryDialog("修改這筆帳", e.draft, onDismiss = { editing = null }, onDelete = {
            scope.launch { runCatching { repo.delete(e.id) }.onSuccess { toast("已刪除，可以到垃圾桶還原"); editing = null; changed() }.onFailure { if (it !is CancellationException) toast(msg(it)) } }
        }) { d ->
            scope.launch {
                runCatching { repo.update(e.id, EntryPatch(item = d.item, amount = d.amount, payer = d.payer, split = d.split, note = d.note)) }
                    .onSuccess { toast("已修改"); editing = null; changed() }.onFailure { if (it !is CancellationException) toast(msg(it)) }
            }
        }
    }
    editingPending?.let { q ->
        EntryDialog("修改待送出的帳", q.draft, onDismiss = { editingPending = null }, onDelete = {
            repo.removePending(q.localId); toast("已刪除這筆待送出的帳"); editingPending = null; changed()
        }) { d ->
            repo.editPending(q.localId, q.draft.copy(item = d.item, amount = d.amount, payer = d.payer, split = d.split, note = d.note))
            toast("已修改，會自動補送"); editingPending = null; changed()
            tw.hoonsor.calculator.work.Jobs.flushWhenOnline(ctx)
        }
    }
}

@Composable
private fun Row2(date: String, item: String, amount: Int, sub: String, warn: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().border(1.dp, if (warn) Palette.amber.copy(alpha = .35f) else Palette.line, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(date, color = Palette.mute, fontSize = 12.sp, modifier = Modifier.padding(end = 10.dp))
        Column(Modifier.weight(1f)) {
            Text(item, color = Palette.ink, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = if (warn) Palette.amber else Palette.mute, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("%,d".format(amount), color = Palette.ink, fontSize = 17.sp)
    }
}

@Composable
private fun LoginCard(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf(Graph.settings.ledgerEmail) }
    var code by remember { mutableStateOf("") }
    var sent by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    Section("登入倬姬帳本") {
        Body("用帳本網站的 Email 收驗證碼，登入一次就好（約一年）。登入前記的帳會先存手機，登入後自動補送。", Palette.mute, 12)
        Field(email, { email = it.trim() }, "Email")
        if (sent) Field(code, { code = it.filter(Char::isDigit).take(8) }, "信裡的驗證碼", number = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn(if (sent) "重寄驗證碼" else "寄驗證碼", primary = !sent, enabled = !busy && email.contains('@')) {
                busy = true
                scope.launch {
                    runCatching { Graph.ledger.requestOtp(email) }
                        .onSuccess { sent = true; Graph.settings.ledgerEmail = email; message = "已寄出，請到信箱收驗證碼" }
                        .onFailure { if (it !is CancellationException) message = msg(it) }
                    busy = false
                }
            }
            if (sent) Btn("登入", primary = true, enabled = !busy && code.length >= 6) {
                busy = true
                scope.launch {
                    runCatching { Graph.ledger.verify(email, code) }
                        .onSuccess { m ->
                            if (m != null) { Toast.makeText(ctx, "已登入：${m.name}", Toast.LENGTH_SHORT).show(); onDone() } else message = "驗證碼不對或過期了"
                        }
                        .onFailure { if (it !is CancellationException) message = msg(it) }
                    busy = false
                }
            }
        }
        message?.let { Body(it, Palette.ink, 12) }
    }
}

/** 新增／修改一筆：店家（按鈕或自己打）、金額、誰付、怎麼分、備註 */
/** 列表的說明：消費「倬付・平分」；匯款「倬匯給姬」 */
private fun rowLabel(d: EntryDraft): String =
    if (d.kind == Kind.TRANSFER) tw.hoonsor.calculator.core.splitLabel(d.kind, d.payer, d.split)
    else "${d.payer.label}付・${tw.hoonsor.calculator.core.splitLabel(d.kind, d.payer, d.split)}"

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryDialog(title: String, start: EntryDraft, onDismiss: () -> Unit, onDelete: (() -> Unit)? = null, onSave: (EntryDraft) -> Unit) {
    var item by remember { mutableStateOf(start.item) }
    var amount by remember { mutableStateOf(if (start.amount > 0) start.amount.toString() else "") }
    var payer by remember { mutableStateOf(start.payer) }
    var split by remember { mutableStateOf(start.split) }
    var note by remember { mutableStateOf(start.note ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }
    val transfer = start.kind == Kind.TRANSFER
    val ok = item.isNotBlank() && (amount.toIntOrNull() ?: 0) > 0
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.panel,
        title = { Text(title, color = Palette.ink, fontSize = 18.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (transfer) {
                    // 匯款／還款：方向決定加或減倬預付餘額（全額），不分攤
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip("倬 → 姬（匯入）", on = payer == Person.ZHUO, onColor = Palette.amber) { payer = Person.ZHUO; item = "倬匯款給姬" }
                        Chip("姬 → 倬（還款）", on = payer == Person.JI, onColor = Palette.amber) { payer = Person.JI; item = "姬還款給倬" }
                    }
                    Field(amount, { amount = it.filter(Char::isDigit).take(7) }, "金額", number = true)
                    Body(
                        if (payer == Person.ZHUO) "倬預付餘額會加上這筆的全額" else "倬預付餘額會減掉這筆的全額",
                        Palette.mute, 12,
                    )
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Graph.settings.storeButtons.forEach { s -> Chip(s, on = item == s) { item = s } }
                    }
                    Field(item, { item = it.take(40) }, "店家或項目")
                    Field(amount, { amount = it.filter(Char::isDigit).take(7) }, "金額", number = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Person.entries.forEach { p -> Chip("${p.label}付", on = payer == p, onColor = Palette.amber) { payer = p } }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Split.entries.forEach { s -> Chip(s.label, on = split == s, onColor = Palette.violet) { split = s } }
                    }
                }
                Field(note, { note = it.take(100) }, "備註（可不填）")
                if (confirmDelete) Body("確定刪除？刪掉的帳本紀錄可以到垃圾桶還原。", Palette.danger, 13)
            }
        },
        confirmButton = {
            Btn("儲存", primary = true, enabled = ok) {
                onSave(start.copy(item = item.trim(), amount = amount.toInt(), payer = payer, split = split, note = note.trim().ifEmpty { null }))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onDelete != null) Btn(if (confirmDelete) "確定刪除" else "刪除", danger = true) { if (confirmDelete) onDelete() else confirmDelete = true }
                Btn("取消", onClick = onDismiss)
            }
        },
    )
}
