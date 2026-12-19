package tw.hoonsor.calculator.data

import android.content.Context
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import tw.hoonsor.calculator.core.Entry
import tw.hoonsor.calculator.core.EntryDraft
import tw.hoonsor.calculator.core.EntryPatch
import tw.hoonsor.calculator.core.Kind
import tw.hoonsor.calculator.core.Member
import tw.hoonsor.calculator.core.Person
import tw.hoonsor.calculator.core.Split
import tw.hoonsor.calculator.core.Store
import tw.hoonsor.calculator.core.StorePatch
import tw.hoonsor.calculator.core.splitLabel
import tw.hoonsor.calculator.core.zhuoDelta
import java.io.File
import java.time.Instant
import java.time.OffsetDateTime
import java.util.concurrent.TimeUnit

/*
 * 帳本的唯一寫入入口（APP 與桌面小工具都走這裡）。
 * - add：先試 API；網路／伺服器錯誤進離線佇列；未登入也進佇列並回 NotLoggedIn
 * - flush：補送佇列
 * - refreshRecent／cachedRecent／cachedBalance：小工具紀錄頁用的快取（SharedPreferences "ledger_cache"）
 * Log 只記動作、狀態碼、筆數；不記店名、金額、Email、cookie。
 */

sealed class AddResult {
    /** 已寫進帳本 */
    data class Sent(val entry: Entry) : AddResult()
    /** 暫存在手機，連上網自動補送 */
    data class Queued(val reason: String, val item: QueuedDraft) : AddResult()
    /** 沒登入或登入失效：已暫存，登入後自動補送 */
    data class NotLoggedIn(val item: QueuedDraft) : AddResult()
    /** 伺服器拒收（輸入錯誤、沒有權限），重送也沒用，沒有暫存 */
    data class Rejected(val message: String) : AddResult()
}

/** 紀錄頁的一列：伺服器上的帳，或還在佇列裡的「待送出」 */
data class RecentRow(
    val id: Long?,
    val localId: String?,
    val item: String,
    val amount: Int,
    val payer: Person,
    val split: Split,
    val kind: Kind,
    val occurredAt: String?,
    val zhuoDelta: Int,
    val pending: Boolean,
    /** 待送出但被伺服器拒收的原因 */
    val error: String? = null,
) {
    val label get() = splitLabel(kind, payer, split)
}

class LedgerRepository(
    private val api: LedgerApi,
    private val queue: LedgerQueue,
    private val cache: KeyValueStore,
    private val session: SessionStore,
    private val now: () -> Long = System::currentTimeMillis,
    private val log: (String) -> Unit = {},
) {
    private val flushLock = Mutex()

    // ───────── 登入 ─────────

    fun isLoggedIn(): Boolean = session.hasSession()

    suspend fun requestOtp(email: String) {
        api.requestOtp(email)
        log("寄送驗證碼：成功")
    }

    /** 驗證碼正確就登入，並順手補送佇列；錯誤丟 [LedgerException] */
    suspend fun verify(email: String, token: String): Member? {
        val member = try {
            api.verify(email, token)
        } catch (e: LedgerException) {
            log("登入驗證：失敗 ${e.status}")
            throw e
        }
        log("登入驗證：成功")
        runCatching { flush() }
        runCatching { refreshRecent() }
        return member
    }

    suspend fun me(): Member = api.me()

    /** 登出：清 cookie 與紀錄快取；離線佇列保留（重新登入後補送） */
    suspend fun logout() {
        runCatching { api.logout() }
        session.clear()
        cache.remove(CACHE_KEY)
        log("登出")
    }

    // ───────── 記帳 ─────────

    suspend fun add(draft: EntryDraft, learnStores: List<String> = emptyList()): AddResult {
        // occurred_at 記下按送出的時間；之後補送也帶這個時間
        val stamped = if (draft.occurredAt == null) draft.copy(occurredAt = LedgerQueue.isoMillis(now())) else draft
        if (!session.hasSession()) {
            val item = queue.enqueue(stamped, learnStores)
            log("記帳：未登入，暫存（佇列 ${queue.size()} 筆）")
            return AddResult.NotLoggedIn(item)
        }
        return try {
            val entry = api.create(listOf(stamped), learnStores).entries.first()
            putCached(listOf(entry))
            log("記帳：成功")
            AddResult.Sent(entry)
        } catch (e: LedgerException) {
            when {
                e.isUnauthorized -> {
                    val item = queue.enqueue(stamped, learnStores)
                    log("記帳：401 未登入，暫存（佇列 ${queue.size()} 筆）")
                    AddResult.NotLoggedIn(item)
                }
                e.isRetryable -> {
                    val item = queue.enqueue(stamped, learnStores)
                    log("記帳：失敗 ${e.status}，暫存（佇列 ${queue.size()} 筆）")
                    AddResult.Queued(e.message ?: LedgerException.OFFLINE_MESSAGE, item)
                }
                else -> {
                    log("記帳：被拒 ${e.status}")
                    AddResult.Rejected(e.message ?: "帳本拒收")
                }
            }
        } catch (e: Exception) {
            // 回應格式不對：伺服器可能已寫入，進佇列，補送時會先比對避免重複
            val item = queue.enqueue(stamped, learnStores)
            log("記帳：回應異常 ${e.javaClass.simpleName}，暫存")
            AddResult.Queued("帳本回應異常，稍後自動補送", item)
        }
    }

    /**
     * 補送佇列，回傳這次成功送出的筆數。
     * 送出前先抓最近 50 筆比對（occurred_at＋項目＋金額＋付款人相同就視為已送過），
     * 避免「伺服器其實收到了、只是回應沒傳回來」造成重複記帳。
     */
    suspend fun flush(): Int = flushLock.withLock {
        val todo = queue.pending().filterNot { it.rejected }
        if (todo.isEmpty() || !session.hasSession()) return@withLock 0
        val recent = try {
            api.entries(page = 1, size = 50).entries
        } catch (e: LedgerException) {
            log("補送：讀取最近紀錄失敗 ${e.status}，略過（佇列 ${todo.size} 筆）")
            return@withLock 0
        }
        var sent = 0
        for (q in todo) {
            if (recent.any { sameEntry(it, q.draft) }) {
                queue.remove(q.localId)
                sent++
                continue
            }
            try {
                val entries = api.create(listOf(q.draft), q.learnStores).entries
                queue.remove(q.localId)
                putCached(entries)
                sent++
            } catch (e: LedgerException) {
                if (e.isUnauthorized || e.isRetryable) {
                    log("補送：中斷 ${e.status}（已送 $sent 筆，剩 ${queue.size()} 筆）")
                    return@withLock sent
                }
                queue.replace(q.copy(error = e.message ?: "帳本拒收"))
                log("補送：一筆被拒 ${e.status}，標記待修改")
            }
        }
        log("補送：完成 $sent 筆（剩 ${queue.size()} 筆）")
        sent
    }

    /** 佇列內容（APP 顯示「待送出」、修改或刪除用） */
    fun pending(): List<QueuedDraft> = queue.pending()

    /** 還原備份：待送出的帳併回佇列（不會重複），回傳新增幾筆 */
    fun importPending(items: List<QueuedDraft>): Int = queue.mergeAll(items)

    fun removePending(localId: String): Boolean = queue.remove(localId)

    /** 修改待送出的帳；會清掉拒收標記，下次 flush 重送 */
    fun editPending(localId: String, draft: EntryDraft): Boolean {
        val old = queue.pending().firstOrNull { it.localId == localId } ?: return false
        return queue.replace(old.copy(draft = draft.copy(occurredAt = draft.occurredAt ?: old.draft.occurredAt), error = null))
    }

    // ───────── 紀錄頁快取 ─────────

    /** 抓最近 10 筆＋倬預付餘額寫進快取；失敗回 false（快取保留舊的） */
    suspend fun refreshRecent(): Boolean = try {
        val page = api.entries(page = 1, size = RECENT_SIZE)
        val summary = api.summary()
        writeCache(page.entries, summary.balance)
        log("更新紀錄：${page.entries.size} 筆")
        true
    } catch (e: LedgerException) {
        log("更新紀錄：失敗 ${e.status}")
        false
    } catch (e: Exception) {
        log("更新紀錄：回應異常 ${e.javaClass.simpleName}")
        false
    }

    /** 同步讀取（小工具用）：待送出的排最前面（新到舊），接著是快取的最近 10 筆 */
    fun cachedRecent(): List<RecentRow> {
        val pendingRows = queue.pending().sortedByDescending { it.createdAt }.map { q ->
            val d = q.draft
            RecentRow(null, q.localId, d.item, d.amount, d.payer, d.split, d.kind, d.occurredAt, zhuoDelta(d), pending = true, error = q.error)
        }
        val serverRows = readCache()?.entries.orEmpty().map { e ->
            val d = e.draft
            RecentRow(e.id, null, d.item, d.amount, d.payer, d.split, d.kind, d.occurredAt, e.zhuoDelta, pending = false)
        }
        return pendingRows + serverRows
    }

    /** 快取的倬預付餘額（不含待送出）；從沒抓過回 null */
    fun cachedBalance(): Int? = readCache()?.balance

    /** 快取更新時間（epoch ms）；從沒抓過回 null */
    fun cachedAt(): Long? = readCache()?.fetchedAt

    // ───────── 編輯、刪除、還原（APP 主畫面，F13）：失敗丟 LedgerException ─────────

    suspend fun entries(page: Int = 1, size: Int = 20, trash: Boolean = false): EntryPage = api.entries(page, size, trash)

    suspend fun entry(id: Long): Entry = api.entry(id)

    suspend fun update(id: Long, patch: EntryPatch): Entry {
        val e = api.update(id, patch)
        log("修改：成功")
        refreshRecent()
        return e
    }

    /** 軟刪除，可用 [restore] 還原 */
    suspend fun delete(id: Long) {
        api.delete(id)
        log("刪除：成功")
        refreshRecent()
    }

    suspend fun restore(id: Long): Entry {
        val e = api.restore(id)
        log("還原：成功")
        refreshRecent()
        return e
    }

    // ───────── 店家詞庫（伺服器 ledger_stores；按鈕顯示與順序是本機設定，不在這裡） ─────────

    suspend fun stores(): List<Store> = api.stores()
    suspend fun createStore(name: String, aliases: List<String> = emptyList(), category: String? = null): Store =
        api.createStore(name, aliases, category)
    suspend fun updateStore(id: Long, patch: StorePatch): Store = api.updateStore(id, patch)
    suspend fun deleteStore(id: Long) = api.deleteStore(id)

    // ───────── 內部 ─────────

    private class Cached(val fetchedAt: Long, val balance: Int?, val entries: List<Entry>)

    private fun readCache(): Cached? {
        val raw = cache.get(CACHE_KEY) ?: return null
        return try {
            val o = JSONObject(raw)
            val arr = o.getJSONArray("entries")
            Cached(
                fetchedAt = o.optLong("fetchedAt"),
                balance = if (o.has("balance") && !o.isNull("balance")) o.getInt("balance") else null,
                entries = List(arr.length()) { Entry.fromJson(arr.getJSONObject(it)) },
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun writeCache(entries: List<Entry>, balance: Int?) {
        val o = JSONObject()
            .put("fetchedAt", now())
            .put("balance", balance ?: JSONObject.NULL)
            .put("entries", JSONArray().apply { entries.forEach { put(it.toJson()) } })
        cache.put(CACHE_KEY, o.toString())
    }

    /** 剛送出的帳直接放進快取（不用再抓一次），餘額跟著加 zhuo_delta */
    @Synchronized
    private fun putCached(added: List<Entry>) {
        val old = readCache()
        val merged = (added + old?.entries.orEmpty().filterNot { o -> added.any { it.id == o.id } })
            .sortedWith(compareByDescending<Entry> { instantOf(it.occurredAt) ?: Instant.EPOCH }.thenByDescending { it.id })
            .take(RECENT_SIZE)
        writeCache(merged, old?.balance?.let { b -> b + added.sumOf { it.zhuoDelta } })
    }

    private fun sameEntry(e: Entry, d: EntryDraft): Boolean {
        val a = instantOf(e.occurredAt) ?: return false
        return a == instantOf(d.occurredAt) && e.item == d.item.trim() && e.amount == d.amount && e.draft.payer == d.payer && e.draft.kind == d.kind
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://voice-ledger-nine.vercel.app"
        const val CACHE_PREFS = "ledger_cache"
        private const val CACHE_KEY = "recent"
        private const val RECENT_SIZE = 10

        /** "2026-12-19T04:05:06.789Z" 或 Postgres 的 "+00:00" 格式都可 */
        internal fun instantOf(iso: String?): Instant? = try {
            iso?.let { OffsetDateTime.parse(it).toInstant() }
        } catch (e: Exception) {
            null
        }

        @Volatile private var instance: LedgerRepository? = null

        /** 正式版單例：Keystore 加密 cookie、filesDir 佇列、"ledger_cache" 快取 */
        fun get(context: Context): LedgerRepository = instance ?: synchronized(this) {
            instance ?: build(context.applicationContext).also { instance = it }
        }

        private fun build(app: Context): LedgerRepository {
            val logger: (String) -> Unit = { tw.hoonsor.log.HLog.i("Ledger", it) }
            val vault = CookieVault.create(app)
            val client = OkHttpClient.Builder()
                .cookieJar(vault)
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .callTimeout(30, TimeUnit.SECONDS)
                .build()
            return LedgerRepository(
                api = LedgerApi(DEFAULT_BASE_URL, client),
                queue = LedgerQueue(File(app.filesDir, LedgerQueue.FILE_NAME)),
                cache = PrefsStore(app.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)),
                session = vault,
                log = logger,
            )
        }
    }
}
