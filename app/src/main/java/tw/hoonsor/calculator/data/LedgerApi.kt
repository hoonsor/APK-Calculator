package tw.hoonsor.calculator.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import tw.hoonsor.calculator.core.Entry
import tw.hoonsor.calculator.core.EntryDraft
import tw.hoonsor.calculator.core.EntryPatch
import tw.hoonsor.calculator.core.Member
import tw.hoonsor.calculator.core.Store
import tw.hoonsor.calculator.core.StorePatch
import java.io.IOException

/*
 * 倬姬帳本（43 號）API 用戶端。契約見 43 號 docs/api-contract.md。
 * 登入靠 cookie：OkHttpClient 必須掛上 CookieVault 當 cookieJar（伺服器每次請求都可能回 Set-Cookie 續期）。
 */

/** 帳本錯誤：status 0＝網路不通；其他是 HTTP 狀態碼，message 用伺服器的中文 error */
class LedgerException(val status: Int, message: String) : Exception(message) {
    val isNetwork get() = status == 0
    val isUnauthorized get() = status == 401
    /** 稍後重送可能會成功（網路、逾時、太頻繁、伺服器錯誤） */
    val isRetryable get() = status == 0 || status == 408 || status == 429 || status >= 500

    companion object {
        const val OFFLINE_MESSAGE = "連不上帳本，稍後自動補送"
    }
}

data class EntryPage(val entries: List<Entry>, val total: Int, val page: Int, val size: Int)
data class CreateResult(val entries: List<Entry>, val learned: List<String>)
data class Summary(val me: Member?, val balance: Int, val entryCount: Int, val month: String)

class LedgerApi(baseUrl: String, private val client: OkHttpClient) {
    private val base = baseUrl.trimEnd('/')

    suspend fun requestOtp(email: String) {
        call("POST", "/api/auth/otp", JSONObject().put("email", email))
    }

    /** 驗證成功後伺服器以 Set-Cookie 寫入一年效期的登入 cookie */
    suspend fun verify(email: String, token: String): Member? =
        call("POST", "/api/auth/verify", JSONObject().put("email", email).put("token", token))
            .optJSONObject("member")?.let { m -> Member.fromJson(m.put("email", m.optString("email", email))) }

    suspend fun logout() {
        call("POST", "/api/auth/logout", JSONObject())
    }

    suspend fun me(): Member = Member.fromJson(call("GET", "/api/me").getJSONObject("member"))

    suspend fun entries(page: Int = 1, size: Int = 10, trash: Boolean = false, month: String? = null): EntryPage {
        val q = buildString {
            append("/api/entries?page=").append(page).append("&size=").append(size)
            if (trash) append("&trash=1")
            if (month != null) append("&month=").append(month)
        }
        val o = call("GET", q)
        return EntryPage(o.getJSONArray("entries").entryList(), o.optInt("total"), o.optInt("page", page), o.optInt("size", size))
    }

    suspend fun entry(id: Long): Entry = Entry.fromJson(call("GET", "/api/entries/$id").getJSONObject("entry"))

    suspend fun create(drafts: List<EntryDraft>, learnStores: List<String> = emptyList()): CreateResult {
        val body = JSONObject()
            .put("entries", JSONArray().apply { drafts.forEach { put(it.toJson()) } })
            .put("learn_stores", JSONArray(learnStores))
        val o = call("POST", "/api/entries", body)
        val learned = o.optJSONArray("learned")?.let { a -> List(a.length()) { a.optString(it) } } ?: emptyList()
        return CreateResult(o.getJSONArray("entries").entryList(), learned)
    }

    suspend fun update(id: Long, fields: EntryPatch): Entry =
        Entry.fromJson(call("PATCH", "/api/entries/$id", fields.toJson()).getJSONObject("entry"))

    /** 軟刪除（移到垃圾桶，可用 [restore] 還原） */
    suspend fun delete(id: Long) {
        call("DELETE", "/api/entries/$id")
    }

    suspend fun restore(id: Long): Entry =
        Entry.fromJson(call("PATCH", "/api/entries/$id", JSONObject().put("restore", true)).getJSONObject("entry"))

    suspend fun stores(): List<Store> {
        val a = call("GET", "/api/stores").getJSONArray("stores")
        return List(a.length()) { Store.fromJson(a.getJSONObject(it)) }
    }

    suspend fun createStore(name: String, aliases: List<String> = emptyList(), category: String? = null): Store {
        val body = JSONObject().put("name", name).put("aliases", JSONArray(aliases)).putOpt("category", category)
        return Store.fromJson(call("POST", "/api/stores", body).getJSONObject("store"))
    }

    suspend fun updateStore(id: Long, patch: StorePatch): Store =
        Store.fromJson(call("PATCH", "/api/stores/$id", patch.toJson()).getJSONObject("store"))

    suspend fun deleteStore(id: Long) {
        call("DELETE", "/api/stores/$id")
    }

    /** 倬預付餘額與筆數；month 為 YYYY-MM，null＝本月 */
    suspend fun summary(month: String? = null): Summary {
        val o = call("GET", "/api/summary" + (month?.let { "?month=$it" } ?: ""))
        return Summary(
            me = o.optJSONObject("me")?.let(Member::fromJson),
            balance = o.optInt("balance"),
            entryCount = o.optInt("entryCount"),
            month = o.optString("month"),
        )
    }

    private suspend fun call(method: String, path: String, body: JSONObject? = null): JSONObject = withContext(Dispatchers.IO) {
        val reqBody = body?.toString()?.toRequestBody(JSON)
            ?: if (method == "POST" || method == "PATCH") "{}".toRequestBody(JSON) else null
        val request = Request.Builder()
            .url(base + path)
            .header("Accept", "application/json")
            .method(method, reqBody)
            .build()
        try {
            client.newCall(request).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                val json = try { JSONObject(text) } catch (e: Exception) { null }
                if (!resp.isSuccessful) {
                    val msg = json?.optString("error")?.takeIf { it.isNotBlank() } ?: "帳本回應錯誤（HTTP ${resp.code}）"
                    throw LedgerException(resp.code, msg)
                }
                json ?: throw LedgerException(resp.code, "帳本回應格式不正確")
            }
        } catch (e: IOException) {
            throw LedgerException(0, LedgerException.OFFLINE_MESSAGE)
        }
    }

    private fun JSONArray.entryList(): List<Entry> = List(length()) { Entry.fromJson(getJSONObject(it)) }

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
