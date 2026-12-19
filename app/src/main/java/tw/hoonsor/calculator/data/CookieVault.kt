package tw.hoonsor.calculator.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/*
 * 帳本登入 cookie 保險箱。
 * cookie 就是帳號憑證（Supabase SSR 的 sb-<專案>-auth-token，可能拆成 .0、.1 多段），
 * 用 Android Keystore 的 AES-GCM 加密後存 SharedPreferences "ledger_vault"。
 * 不准把 cookie 名稱以外的內容寫進 Log。
 */

/** 加解密抽象：正式版用 Keystore，JVM 測試注入假的 */
interface CookieCipher {
    fun encrypt(plain: ByteArray): ByteArray
    fun decrypt(blob: ByteArray): ByteArray
}

/** 鍵值儲存抽象：正式版用 SharedPreferences，JVM 測試用記憶體 */
interface KeyValueStore {
    fun get(key: String): String?
    fun put(key: String, value: String)
    fun remove(key: String)
}

class PrefsStore(private val prefs: SharedPreferences) : KeyValueStore {
    override fun get(key: String): String? = prefs.getString(key, null)
    override fun put(key: String, value: String) { prefs.edit().putString(key, value).apply() }
    override fun remove(key: String) { prefs.edit().remove(key).apply() }
}

class MemoryStore : KeyValueStore {
    private val map = HashMap<String, String>()
    @Synchronized override fun get(key: String) = map[key]
    @Synchronized override fun put(key: String, value: String) { map[key] = value }
    @Synchronized override fun remove(key: String) { map.remove(key) }
}

/** Android Keystore AES-256-GCM；金鑰不可匯出，重灌或換機後解不開（就當作要重新登入） */
class KeystoreCipher(private val alias: String = "ledger_vault_key") : CookieCipher {
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    // 格式：[iv 長度 1 byte][iv][密文＋tag]
    override fun encrypt(plain: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val iv = c.iv
        return byteArrayOf(iv.size.toByte()) + iv + c.doFinal(plain)
    }

    override fun decrypt(blob: ByteArray): ByteArray {
        val ivLen = blob[0].toInt()
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, blob, 1, ivLen))
        return c.doFinal(blob, 1 + ivLen, blob.size - 1 - ivLen)
    }
}

/** 給 Repository 用的登入狀態介面 */
interface SessionStore {
    /** 有沒有 Supabase 登入 cookie（不保證伺服器端仍有效） */
    fun hasSession(): Boolean
    /** 登出：清掉所有 cookie */
    fun clear()
}

class CookieVault(
    private val store: KeyValueStore,
    private val cipher: CookieCipher,
    private val now: () -> Long = System::currentTimeMillis,
    private val encode: (ByteArray) -> String = { java.util.Base64.getEncoder().encodeToString(it) },
    private val decode: (String) -> ByteArray = { java.util.Base64.getDecoder().decode(it) },
    private val log: (String) -> Unit = {},
) : CookieJar, SessionStore {

    private var cache: MutableList<Cookie>? = null

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val list = load()
        var changed = false
        for (c in cookies) {
            // 同名同網域同路徑視為同一個：先移除舊的，未過期才放回（Max-Age=0 就是刪除）
            changed = list.removeAll { it.name == c.name && it.domain == c.domain && it.path == c.path } || changed
            if (c.expiresAt > now()) {
                list.add(c)
                changed = true
            }
        }
        if (changed) {
            persist(list)
            log("cookie 更新：${list.size} 個")
        }
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val list = load()
        val t = now()
        if (list.removeAll { it.expiresAt <= t }) persist(list)
        return list.filter { it.matches(url) }
    }

    @Synchronized
    override fun hasSession(): Boolean {
        val t = now()
        return load().any { it.expiresAt > t && it.name.startsWith("sb-") && it.name.contains("auth-token") }
    }

    @Synchronized
    override fun clear() {
        cache = mutableListOf()
        store.remove(KEY)
        log("cookie 已清除")
    }

    /** 給測試與診斷：目前保存的 cookie 名稱（不含值） */
    @Synchronized
    fun names(): List<String> = load().map { it.name }

    private fun load(): MutableList<Cookie> {
        cache?.let { return it }
        val list = mutableListOf<Cookie>()
        val raw = store.get(KEY)
        if (raw != null) {
            try {
                val arr = JSONArray(String(cipher.decrypt(decode(raw)), Charsets.UTF_8))
                for (i in 0 until arr.length()) fromJson(arr.getJSONObject(i))?.let(list::add)
            } catch (e: Exception) {
                // 金鑰遺失（重灌、還原備份）或資料毀損：丟掉，要求重新登入
                log("cookie 解密失敗，需要重新登入：${e.javaClass.simpleName}")
                store.remove(KEY)
            }
        }
        cache = list
        return list
    }

    private fun persist(list: List<Cookie>) {
        if (list.isEmpty()) { store.remove(KEY); return }
        val arr = JSONArray()
        list.forEach { arr.put(toJson(it)) }
        store.put(KEY, encode(cipher.encrypt(arr.toString().toByteArray(Charsets.UTF_8))))
    }

    private fun toJson(c: Cookie) = JSONObject().apply {
        put("name", c.name)
        put("value", c.value)
        put("expiresAt", c.expiresAt)
        put("domain", c.domain)
        put("path", c.path)
        put("secure", c.secure)
        put("httpOnly", c.httpOnly)
        put("hostOnly", c.hostOnly)
    }

    private fun fromJson(o: JSONObject): Cookie? = try {
        Cookie.Builder()
            .name(o.getString("name"))
            .value(o.getString("value"))
            .expiresAt(o.getLong("expiresAt"))
            .path(o.optString("path", "/"))
            .apply {
                val domain = o.getString("domain")
                if (o.optBoolean("hostOnly", true)) hostOnlyDomain(domain) else domain(domain)
                if (o.optBoolean("secure")) secure()
                if (o.optBoolean("httpOnly")) httpOnly()
            }
            .build()
    } catch (e: Exception) {
        null
    }

    companion object {
        private const val KEY = "cookies"
        const val PREFS_NAME = "ledger_vault"

        /** 正式版：Keystore 加密＋SharedPreferences "ledger_vault" */
        fun create(context: Context): CookieVault = CookieVault(
            store = PrefsStore(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)),
            cipher = KeystoreCipher(),
            encode = { Base64.encodeToString(it, Base64.NO_WRAP) },
            decode = { Base64.decode(it, Base64.NO_WRAP) },
            log = { tw.hoonsor.log.HLog.i("Ledger", it) },
        )
    }
}
