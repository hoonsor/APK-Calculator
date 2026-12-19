package tw.hoonsor.calculator.data

import org.json.JSONArray
import org.json.JSONObject
import tw.hoonsor.calculator.core.EntryDraft
import java.io.File
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

/*
 * 離線佇列：送不出去的帳先存 filesDir/ledger_queue.json，連上網再補送（F12）。
 * occurred_at 一律記「按送出的時間」，補送時帶上，帳才不會跑到補送那天。
 * 寫檔用暫存檔＋改名，避免寫到一半當掉把整個佇列弄壞。
 */

data class QueuedDraft(
    val localId: String,
    /** 放進佇列的時間（epoch ms） */
    val createdAt: Long,
    val draft: EntryDraft,
    val learnStores: List<String> = emptyList(),
    /** 伺服器拒收（400/403 等，重送也沒用）的原因；有值就不再自動補送，等使用者修改或刪除 */
    val error: String? = null,
) {
    val rejected get() = error != null

    fun toJson(): JSONObject = JSONObject()
        .put("localId", localId)
        .put("createdAt", createdAt)
        .put("draft", draft.toJson())
        .put("learnStores", JSONArray(learnStores))
        .putOpt("error", error)

    companion object {
        fun fromJson(o: JSONObject) = QueuedDraft(
            localId = o.getString("localId"),
            createdAt = o.getLong("createdAt"),
            draft = EntryDraft.fromJson(o.getJSONObject("draft")),
            learnStores = o.optJSONArray("learnStores")?.let { a -> List(a.length()) { a.optString(it) } } ?: emptyList(),
            error = if (o.isNull("error")) null else o.optString("error").ifEmpty { null },
        )
    }
}

class LedgerQueue(private val file: File, private val now: () -> Long = System::currentTimeMillis) {

    /** 放進佇列；draft 沒有 occurredAt 就補上現在時間 */
    @Synchronized
    fun enqueue(draft: EntryDraft, learnStores: List<String> = emptyList()): QueuedDraft {
        val t = now()
        val item = QueuedDraft(
            localId = UUID.randomUUID().toString(),
            createdAt = t,
            draft = if (draft.occurredAt == null) draft.copy(occurredAt = isoMillis(t)) else draft,
            learnStores = learnStores,
        )
        write(read() + item)
        return item
    }

    /** 還原備份用：把備份裡的待送出併進來（同 localId 不重複），回傳新增幾筆 */
    @Synchronized
    fun mergeAll(items: List<QueuedDraft>): Int {
        val list = read()
        val have = list.map { it.localId }.toSet()
        val add = items.filter { it.localId !in have }
        if (add.isNotEmpty()) write((list + add).sortedBy { it.createdAt })
        return add.size
    }

    /** 全部（含被拒收的），依放入時間由舊到新 */
    @Synchronized
    fun pending(): List<QueuedDraft> = read()

    @Synchronized
    fun remove(localId: String): Boolean {
        val list = read()
        val rest = list.filterNot { it.localId == localId }
        if (rest.size == list.size) return false
        write(rest)
        return true
    }

    /** 替換同 localId 的一筆（標記拒收、使用者在 APP 修改待送出的帳） */
    @Synchronized
    fun replace(item: QueuedDraft): Boolean {
        val list = read()
        if (list.none { it.localId == item.localId }) return false
        write(list.map { if (it.localId == item.localId) item else it })
        return true
    }

    @Synchronized
    fun size(): Int = read().size

    private fun read(): List<QueuedDraft> {
        if (!file.exists()) return emptyList()
        return try {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            List(arr.length()) { QueuedDraft.fromJson(arr.getJSONObject(it)) }
        } catch (e: Exception) {
            // 檔案毀損：留一份備查，不要直接丟掉使用者的帳
            file.copyTo(File(file.parentFile, file.name + ".broken-" + now()), overwrite = true)
            emptyList()
        }
    }

    private fun write(list: List<QueuedDraft>) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(JSONArray().apply { list.forEach { put(it.toJson()) } }.toString(), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.delete()
            if (!tmp.renameTo(file)) throw java.io.IOException("無法寫入離線佇列")
        }
    }

    companion object {
        const val FILE_NAME = "ledger_queue.json"

        /** ISO 8601 UTC 到毫秒，例如 2026-12-19T04:05:06.789Z（43 號 zod iso.datetime 接受） */
        fun isoMillis(epochMs: Long): String = Instant.ofEpochMilli(epochMs).truncatedTo(ChronoUnit.MILLIS).toString()
    }
}
