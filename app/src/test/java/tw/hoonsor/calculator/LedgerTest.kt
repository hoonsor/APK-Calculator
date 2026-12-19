package tw.hoonsor.calculator

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import tw.hoonsor.calculator.core.Entry
import tw.hoonsor.calculator.core.EntryDraft
import tw.hoonsor.calculator.core.EntryPatch
import tw.hoonsor.calculator.core.Kind
import tw.hoonsor.calculator.core.Person
import tw.hoonsor.calculator.core.Split
import tw.hoonsor.calculator.core.splitLabel
import tw.hoonsor.calculator.core.zhuoDelta
import tw.hoonsor.calculator.core.zhuoShare
import tw.hoonsor.calculator.data.AddResult
import tw.hoonsor.calculator.data.LedgerApi
import tw.hoonsor.calculator.data.LedgerQueue
import tw.hoonsor.calculator.data.LedgerRepository
import tw.hoonsor.calculator.data.MemoryStore
import tw.hoonsor.calculator.data.SessionStore
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit

class LedgerTest {

    // ───────── 帳務公式（與 43 號 ledger.ts 一致） ─────────

    private fun delta(amount: Int, payer: Person, split: Split, kind: Kind = Kind.EXPENSE) =
        zhuoDelta(EntryDraft("x", amount, payer, split, kind))

    @Test fun halfSplitOddAmountRemainderGoesToZhuo() {
        assertEquals(51, zhuoShare(EntryDraft("x", 101, split = Split.HALF)))
        assertEquals(-51, delta(101, Person.JI, Split.HALF))   // 姬付 101 平分：倬欠 51
        assertEquals(50, delta(101, Person.ZHUO, Split.HALF))  // 倬付 101 平分：倬多付 101−51
        assertEquals(-50, delta(100, Person.JI, Split.HALF))
        assertEquals(-1, delta(1, Person.JI, Split.HALF))
    }

    @Test fun treatCases() {
        assertEquals(300, delta(300, Person.ZHUO, Split.JI))   // 倬付、姬請：倬全額墊付
        assertEquals(0, delta(300, Person.JI, Split.JI))       // 姬付、姬請：不影響
        assertEquals(0, delta(300, Person.ZHUO, Split.ZHUO))   // 倬付、倬請：不影響
        assertEquals(-300, delta(300, Person.JI, Split.ZHUO))  // 姬付、倬請：倬欠全額
    }

    @Test fun 倬的例子_匯入200再倬付100平分() {
        // 倬 2026-12-20 問：初始 200，倬付 100 平分 → 250（姬欠倬的 50 加進預付餘額）
        val balance = delta(200, Person.ZHUO, Split.HALF, Kind.TRANSFER) + delta(100, Person.ZHUO, Split.HALF)
        assertEquals(250, balance)
        // 對照：姬付 100 平分 → 150（從倬的預付扣掉倬那一半）
        assertEquals(150, delta(200, Person.ZHUO, Split.HALF, Kind.TRANSFER) + delta(100, Person.JI, Split.HALF))
    }

    @Test fun transferCases() {
        assertEquals(1000, delta(1000, Person.ZHUO, Split.HALF, Kind.TRANSFER))
        assertEquals(-1000, delta(1000, Person.JI, Split.ZHUO, Kind.TRANSFER)) // 匯款不看 split
        assertEquals(0, zhuoShare(EntryDraft("匯款", 1000, kind = Kind.TRANSFER)))
        assertEquals("倬匯給姬", splitLabel(Kind.TRANSFER, Person.ZHUO, Split.HALF))
        assertEquals("姬還給倬", splitLabel(Kind.TRANSFER, Person.JI, Split.HALF))
        assertEquals("平分", splitLabel(Kind.EXPENSE, Person.JI, Split.HALF))
        assertEquals("倬請", Split.ZHUO.label)
        assertEquals("姬", Person.JI.label)
    }

    // ───────── JSON ─────────

    @Test fun draftJsonRoundTrip() {
        val d = EntryDraft("全家", 87, Person.ZHUO, Split.JI, Kind.EXPENSE, "便利商店", "咖啡", "2026-12-19T04:05:06.789Z", null)
        val o = d.toJson()
        assertFalse(o.has("raw_text"))
        assertEquals(d, EntryDraft.fromJson(JSONObject(o.toString())))
        // 匯款一律送 half
        assertEquals("half", EntryDraft("匯款", 500, Person.ZHUO, Split.JI, Kind.TRANSFER).toJson().getString("split"))
    }

    @Test fun entryJsonRoundTripAndNulls() {
        val o = entryJson(12, "IKEA", 999, "zhuo", "half", "2026-12-19T04:05:06.789+00:00", 499)
        val e = Entry.fromJson(o)
        assertEquals(12L, e.id)
        assertNull(e.draft.note)
        assertNull(e.deletedAt)
        assertEquals(499, e.zhuoDelta)
        assertEquals(e, Entry.fromJson(JSONObject(e.toJson().toString())))
        // 缺 zhuo_delta 時用本機公式補
        o.remove("zhuo_delta"); o.remove("zhuo_share")
        assertEquals(499, Entry.fromJson(o).zhuoDelta)
    }

    @Test fun patchOnlySendsChangedFields() {
        val o = EntryPatch(amount = 120, split = Split.ZHUO).toJson()
        assertEquals(setOf("amount", "split"), o.keySet())
        assertEquals("zhuo", o.getString("split"))
    }

    // ───────── 離線佇列 ─────────

    private lateinit var dir: File
    @Before fun mkDir() { dir = Files.createTempDirectory("ledgerq").toFile() }
    @After fun rmDir() { dir.deleteRecursively() }

    @Test fun queueEnqueueRemoveAndSurviveRestart() {
        val file = File(dir, LedgerQueue.FILE_NAME)
        val t = 1_797_652_706_789L
        val q = LedgerQueue(file) { t }
        val a = q.enqueue(EntryDraft("全聯", 250), listOf("全聯"))
        val b = q.enqueue(EntryDraft("餐車", 90, occurredAt = "2026-12-18T10:00:00Z"))
        assertEquals(LedgerQueue.isoMillis(t), a.draft.occurredAt) // 沒給時間就記放入當下
        assertEquals("2026-12-18T10:00:00Z", b.draft.occurredAt)     // 有給就保留

        val reopened = LedgerQueue(file)
        assertEquals(listOf(a, b), reopened.pending())
        assertTrue(reopened.remove(a.localId))
        assertFalse(reopened.remove(a.localId))
        assertEquals(listOf(b), LedgerQueue(file).pending())
    }

    @Test fun corruptQueueIsBackedUpNotLost() {
        val file = File(dir, LedgerQueue.FILE_NAME)
        file.writeText("{壞掉")
        assertEquals(0, LedgerQueue(file).pending().size)
        assertTrue(dir.listFiles()!!.any { it.name.startsWith("ledger_queue.json.broken-") })
    }

    // ───────── Repository：斷網 → 佇列 → 補送 ─────────

    private class FakeSession(var loggedIn: Boolean = true) : SessionStore {
        override fun hasSession() = loggedIn
        override fun clear() { loggedIn = false }
    }

    private fun repo(server: FakeServer, session: SessionStore, now: Long = 1_797_652_706_789L): Pair<LedgerRepository, LedgerQueue> {
        val client = OkHttpClient.Builder().retryOnConnectionFailure(false).readTimeout(5, TimeUnit.SECONDS).build()
        val queue = LedgerQueue(File(dir, LedgerQueue.FILE_NAME))
        return LedgerRepository(LedgerApi(server.url, client), queue, MemoryStore(), session, now = { now }) to queue
    }

    @Test fun offlineQueuesThenFlushSendsWithOriginalTime() = runBlocking {
        FakeServer().use { server ->
            val (repo, queue) = repo(server, FakeSession())
            server.drop = true
            val r = repo.add(EntryDraft("大全聯", 456, Person.JI, Split.HALF))
            assertTrue(r is AddResult.Queued)
            assertEquals("連不上帳本，稍後自動補送", (r as AddResult.Queued).reason)
            assertEquals(1, queue.pending().size)
            val stamped = queue.pending()[0].draft.occurredAt!!
            assertEquals(LedgerQueue.isoMillis(1_797_652_706_789L), stamped)

            // 紀錄頁：待送出排最前面
            val rows = repo.cachedRecent()
            assertEquals(1, rows.size)
            assertTrue(rows[0].pending)
            assertEquals(-228, rows[0].zhuoDelta)

            // 網路恢復
            server.drop = false
            server.handler = { req ->
                when {
                    req.method == "GET" && req.path.startsWith("/api/entries") ->
                        FakeServer.Resp(200, """{"entries":[],"total":0,"page":1,"size":50}""")
                    req.method == "POST" && req.path == "/api/entries" -> {
                        val e = JSONObject(req.body).getJSONArray("entries").getJSONObject(0)
                        FakeServer.Resp(200, JSONObject().put("entries", JSONArray().put(
                            entryJson(21, e.getString("item"), e.getInt("amount"), "ji", "half", e.getString("occurred_at"), -228)
                        )).put("learned", JSONArray()).toString())
                    }
                    else -> FakeServer.Resp(404, """{"error":"找不到"}""")
                }
            }
            assertEquals(1, repo.flush())
            assertTrue(queue.pending().isEmpty())
            val post = server.requests.first { it.method == "POST" }
            assertEquals(stamped, JSONObject(post.body).getJSONArray("entries").getJSONObject(0).getString("occurred_at"))
            val after = repo.cachedRecent()
            assertEquals(1, after.size)
            assertFalse(after[0].pending)
            assertEquals(21L, after[0].id)
        }
    }

    @Test fun flushSkipsEntryServerAlreadyHas() = runBlocking {
        FakeServer().use { server ->
            val (repo, queue) = repo(server, FakeSession())
            val q = queue.enqueue(EntryDraft("全家", 60, occurredAt = "2026-12-19T04:05:06.789Z"))
            server.handler = { req ->
                if (req.method == "GET") FakeServer.Resp(200, JSONObject().put("entries", JSONArray().put(
                    entryJson(5, "全家", 60, "ji", "half", "2026-12-19T04:05:06.789+00:00", -30))).put("total", 1).toString())
                else FakeServer.Resp(500, """{"error":"不應該送出"}""")
            }
            assertEquals(1, repo.flush())
            assertTrue(queue.pending().none { it.localId == q.localId })
            assertTrue(server.requests.none { it.method == "POST" })
        }
    }

    @Test fun unauthorizedKeepsInQueue() = runBlocking {
        FakeServer().use { server ->
            server.handler = { FakeServer.Resp(401, """{"error":"請先登入"}""") }
            val (repo, queue) = repo(server, FakeSession(loggedIn = true))
            assertTrue(repo.add(EntryDraft("IKEA", 1200)) is AddResult.NotLoggedIn)
            assertEquals(1, queue.pending().size)
            assertEquals(0, repo.flush()) // 仍未登入：不送、不丟
            assertEquals(1, queue.pending().size)

            // 沒有 cookie：不打 API 直接暫存
            val before = server.requests.size
            val (repo2, _) = repo(server, FakeSession(loggedIn = false))
            assertTrue(repo2.add(EntryDraft("餐車", 80)) is AddResult.NotLoggedIn)
            assertEquals(before, server.requests.size)
        }
    }

    @Test fun badRequestIsRejectedNotQueued() = runBlocking {
        FakeServer().use { server ->
            server.handler = { FakeServer.Resp(400, """{"error":"金額要大於 0"}""") }
            val (repo, queue) = repo(server, FakeSession())
            val r = repo.add(EntryDraft("全聯", 0))
            assertEquals(AddResult.Rejected("金額要大於 0"), r)
            assertTrue(queue.pending().isEmpty())
        }
    }

    @Test fun refreshRecentFillsCacheAndBalance() = runBlocking {
        FakeServer().use { server ->
            server.handler = { req ->
                when {
                    req.path.startsWith("/api/entries") -> FakeServer.Resp(200, JSONObject().put("entries", JSONArray()
                        .put(entryJson(3, "攪攪", 120, "zhuo", "half", "2026-12-19T05:00:00+00:00", 60))
                        .put(entryJson(2, "涮金鍋", 800, "ji", "half", "2026-12-18T12:00:00+00:00", -400))).put("total", 2).toString())
                    req.path.startsWith("/api/summary") -> FakeServer.Resp(200, """{"balance":-340,"entryCount":2,"month":"2026-12","stats":{}}""")
                    else -> FakeServer.Resp(404, """{"error":"找不到"}""")
                }
            }
            val (repo, _) = repo(server, FakeSession())
            assertNull(repo.cachedBalance())
            assertTrue(repo.refreshRecent())
            assertEquals(-340, repo.cachedBalance())
            assertEquals(listOf(3L, 2L), repo.cachedRecent().map { it.id })
            assertEquals("/api/entries?page=1&size=10", server.requests[0].path)

            // 伺服器掛掉：回 false，快取保留
            server.handler = { FakeServer.Resp(500, """{"error":"伺服器發生錯誤，請稍後再試"}""") }
            assertFalse(repo.refreshRecent())
            assertEquals(-340, repo.cachedBalance())
        }
    }
}
