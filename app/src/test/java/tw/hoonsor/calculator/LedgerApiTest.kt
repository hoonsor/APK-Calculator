package tw.hoonsor.calculator

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import tw.hoonsor.calculator.core.EntryDraft
import tw.hoonsor.calculator.core.Person
import tw.hoonsor.calculator.core.Split
import tw.hoonsor.calculator.data.CookieCipher
import tw.hoonsor.calculator.data.CookieVault
import tw.hoonsor.calculator.data.LedgerApi
import tw.hoonsor.calculator.data.LedgerException
import tw.hoonsor.calculator.data.MemoryStore
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** 用 ServerSocket 寫的極簡 HTTP 伺服器（Android 單元測試沒有 com.sun.net.httpserver） */
class FakeServer : Closeable {
    data class Req(val method: String, val path: String, val headers: Map<String, String>, val body: String)
    data class Resp(val status: Int, val body: String, val headers: List<Pair<String, String>> = emptyList())

    val requests = CopyOnWriteArrayList<Req>()
    @Volatile var handler: (Req) -> Resp = { Resp(404, """{"error":"找不到"}""") }
    /** true＝收到連線就直接掛斷（模擬網路斷） */
    @Volatile var drop = false

    private val server = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
    val url = "http://127.0.0.1:${server.localPort}"

    init {
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val s = try { server.accept() } catch (e: Exception) { break }
                try {
                    s.use { sock ->
                        if (drop) return@use
                        val input = BufferedInputStream(sock.getInputStream())
                        val head = readHead(input)
                        val lines = head.split("\r\n")
                        val (method, path) = lines[0].split(" ").let { it[0] to it[1] }
                        val headers = lines.drop(1).filter { it.contains(":") }
                            .associate { it.substringBefore(":").trim().lowercase() to it.substringAfter(":").trim() }
                        val len = headers["content-length"]?.toInt() ?: 0
                        val bodyBytes = ByteArray(len)
                        var read = 0
                        while (read < len) { val n = input.read(bodyBytes, read, len - read); if (n < 0) break; read += n }
                        val req = Req(method, path, headers, String(bodyBytes, Charsets.UTF_8))
                        requests.add(req)
                        val resp = handler(req)
                        val bytes = resp.body.toByteArray(Charsets.UTF_8)
                        val sb = StringBuilder("HTTP/1.1 ${resp.status} X\r\n")
                        sb.append("Content-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n")
                        resp.headers.forEach { (k, v) -> sb.append(k).append(": ").append(v).append("\r\n") }
                        sb.append("\r\n")
                        sock.getOutputStream().apply { write(sb.toString().toByteArray(Charsets.UTF_8)); write(bytes); flush() }
                    }
                } catch (e: Exception) {
                    // 測試伺服器：忽略單一連線錯誤
                }
            }
        }
    }

    private fun readHead(input: BufferedInputStream): String {
        val out = ByteArrayOutputStream()
        var last4 = 0
        while (true) {
            val b = input.read()
            if (b < 0) break
            out.write(b)
            last4 = (last4 shl 8) or b
            if (last4 == 0x0D0A0D0A) break
        }
        return out.toString("UTF-8")
    }

    override fun close() = server.close()
}

/** 測試用「加密」：反轉位元組再 XOR，確保存進去的不是明文 */
class FakeCipher : CookieCipher {
    override fun encrypt(plain: ByteArray) = plain.reversedArray().map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
    override fun decrypt(blob: ByteArray) = blob.map { (it.toInt() xor 0x5A).toByte() }.toByteArray().reversedArray()
}

/** 解不開的加密（模擬重灌後 Keystore 金鑰不見） */
class BrokenCipher : CookieCipher {
    override fun encrypt(plain: ByteArray) = plain
    override fun decrypt(blob: ByteArray): ByteArray = throw javax.crypto.AEADBadTagException("bad tag")
}

fun entryJson(id: Long, item: String, amount: Int, payer: String, split: String, occurredAt: String, delta: Int) = JSONObject()
    .put("id", id).put("kind", "expense").put("item", item).put("amount", amount).put("payer", payer).put("split", split)
    .put("category", "其他").put("note", JSONObject.NULL).put("occurred_at", occurredAt).put("raw_text", JSONObject.NULL)
    .put("created_by", "x@example.com").put("created_at", occurredAt).put("updated_at", occurredAt)
    .put("deleted_at", JSONObject.NULL).put("zhuo_share", 0).put("zhuo_delta", delta)

class LedgerApiTest {
    private lateinit var server: FakeServer
    private lateinit var store: MemoryStore
    private lateinit var vault: CookieVault
    private lateinit var api: LedgerApi

    @Before fun setUp() {
        server = FakeServer()
        store = MemoryStore()
        vault = CookieVault(store, FakeCipher())
        val client = OkHttpClient.Builder().cookieJar(vault).retryOnConnectionFailure(false)
            .readTimeout(5, TimeUnit.SECONDS).build()
        api = LedgerApi(server.url, client)
    }

    @After fun tearDown() = server.close()

    @Test fun successParsesMemberEntriesAndSummary() = runBlocking {
        server.handler = { r ->
            when {
                r.path == "/api/me" -> FakeServer.Resp(200, """{"member":{"email":"a@b.tw","code":"zhuo","name":"倬"}}""")
                r.path.startsWith("/api/entries?") -> FakeServer.Resp(200, JSONObject()
                    .put("entries", org.json.JSONArray().put(entryJson(7, "全聯", 101, "ji", "half", "2026-12-19T04:05:06.789+00:00", -51)))
                    .put("total", 1).put("page", 1).put("size", 10).toString())
                r.path == "/api/summary" -> FakeServer.Resp(200, """{"me":{"email":"a@b.tw","code":"zhuo","name":"倬"},"balance":-1234,"entryCount":9,"month":"2026-12","stats":{}}""")
                else -> FakeServer.Resp(404, """{"error":"找不到"}""")
            }
        }
        val me = api.me()
        assertEquals(Person.ZHUO, me.code)
        assertEquals("倬", me.name)
        val page = api.entries(1, 10)
        assertEquals(1, page.total)
        assertEquals("全聯", page.entries[0].item)
        assertEquals(-51, page.entries[0].zhuoDelta)
        assertEquals("/api/entries?page=1&size=10", server.requests[1].path)
        assertEquals(-1234, api.summary().balance)
    }

    @Test fun createSendsContractBody() = runBlocking {
        server.handler = { r ->
            val sent = JSONObject(r.body).getJSONArray("entries").getJSONObject(0)
            FakeServer.Resp(200, JSONObject()
                .put("entries", org.json.JSONArray().put(entryJson(8, sent.getString("item"), sent.getInt("amount"), "zhuo", "ji", sent.getString("occurred_at"), 300)))
                .put("learned", org.json.JSONArray().put("攪攪")).toString())
        }
        val draft = EntryDraft("攪攪", 300, Person.ZHUO, Split.JI, occurredAt = "2026-12-19T04:05:06.789Z")
        val result = api.create(listOf(draft), listOf("攪攪"))
        val body = JSONObject(server.requests[0].body)
        assertEquals("POST", server.requests[0].method)
        assertEquals("攪攪", body.getJSONArray("learn_stores").getString(0))
        val e = body.getJSONArray("entries").getJSONObject(0)
        assertEquals("zhuo", e.getString("payer"))
        assertEquals("ji", e.getString("split"))
        assertEquals("2026-12-19T04:05:06.789Z", e.getString("occurred_at"))
        assertFalse(e.has("note"))
        assertEquals(listOf("攪攪"), result.learned)
        assertEquals(300, result.entries[0].zhuoDelta)
    }

    @Test fun unauthorizedBecomes401() = runBlocking {
        server.handler = { FakeServer.Resp(401, """{"error":"請先登入"}""") }
        try {
            api.me(); fail("應該丟 401")
        } catch (e: LedgerException) {
            assertEquals(401, e.status)
            assertEquals("請先登入", e.message)
            assertTrue(e.isUnauthorized)
            assertFalse(e.isRetryable)
        }
    }

    @Test fun serverErrorKeepsChineseMessage() = runBlocking {
        server.handler = { FakeServer.Resp(500, """{"error":"伺服器發生錯誤，請稍後再試"}""") }
        try {
            api.stores(); fail("應該丟 500")
        } catch (e: LedgerException) {
            assertEquals(500, e.status)
            assertEquals("伺服器發生錯誤，請稍後再試", e.message)
            assertTrue(e.isRetryable)
        }
    }

    @Test fun nonJsonErrorHasFallbackMessage() = runBlocking {
        server.handler = { FakeServer.Resp(502, "<html>Bad Gateway</html>") }
        try {
            api.me(); fail()
        } catch (e: LedgerException) {
            assertEquals(502, e.status)
            assertEquals("帳本回應錯誤（HTTP 502）", e.message)
        }
    }

    @Test fun networkDownIsStatusZero() = runBlocking {
        server.drop = true
        try {
            api.me(); fail("應該丟網路錯誤")
        } catch (e: LedgerException) {
            assertEquals(0, e.status)
            assertEquals("連不上帳本，稍後自動補送", e.message)
        }
    }

    @Test fun setCookieIsSavedRenewedAndDeleted() = runBlocking {
        var step = 0
        server.handler = { r ->
            step++
            when (step) {
                // 登入：Supabase SSR 把 token 拆兩段
                1 -> FakeServer.Resp(200, """{"ok":true,"member":{"code":"zhuo","name":"倬"}}""", listOf(
                    "Set-Cookie" to "sb-abc-auth-token.0=base64-AAA; Path=/; Max-Age=31536000; HttpOnly; SameSite=Lax",
                    "Set-Cookie" to "sb-abc-auth-token.1=BBB; Path=/; Max-Age=31536000; HttpOnly; SameSite=Lax",
                ))
                // 續期：.0 換新值、.1 刪掉（變成一段）
                2 -> FakeServer.Resp(200, """{"member":{"email":"a@b.tw","code":"zhuo","name":"倬"}}""", listOf(
                    "Set-Cookie" to "sb-abc-auth-token.0=base64-NEW; Path=/; Max-Age=31536000; HttpOnly; SameSite=Lax",
                    "Set-Cookie" to "sb-abc-auth-token.1=; Path=/; Max-Age=0",
                ))
                else -> FakeServer.Resp(200, """{"member":{"email":"a@b.tw","code":"zhuo","name":"倬"}}""")
            }
        }
        assertFalse(vault.hasSession())
        val member = api.verify("a@b.tw", "123456")
        assertEquals("a@b.tw", member?.email)
        assertTrue(vault.hasSession())
        assertEquals(setOf("sb-abc-auth-token.0", "sb-abc-auth-token.1"), vault.names().toSet())

        api.me() // 帶兩段 cookie，收到續期
        val sentCookie = server.requests[1].headers["cookie"].orEmpty()
        assertTrue(sentCookie.contains("sb-abc-auth-token.0=base64-AAA"))
        assertTrue(sentCookie.contains("sb-abc-auth-token.1=BBB"))
        assertEquals(listOf("sb-abc-auth-token.0"), vault.names())

        api.me() // 帶續期後的新值
        assertEquals("sb-abc-auth-token.0=base64-NEW", server.requests[2].headers["cookie"])

        // 存起來的是加密後的內容，且重開 APP（新的 vault 實例）還讀得到
        val raw = store.get("cookies").orEmpty()
        assertFalse(raw.contains("NEW"))
        val reopened = CookieVault(store, FakeCipher())
        assertEquals(listOf("sb-abc-auth-token.0"), reopened.names())
        assertTrue(reopened.hasSession())

        reopened.clear()
        assertFalse(reopened.hasSession())
        assertEquals(null, store.get("cookies"))
    }

    @Test fun undecryptableVaultMeansLoggedOut() {
        store.put("cookies", "AAAA")
        val v = CookieVault(store, BrokenCipher())
        assertFalse(v.hasSession())
        assertEquals(null, store.get("cookies"))
    }
}
