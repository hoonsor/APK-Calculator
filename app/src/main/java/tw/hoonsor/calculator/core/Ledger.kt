package tw.hoonsor.calculator.core

import org.json.JSONArray
import org.json.JSONObject

/*
 * 倬姬帳本（43 號記帳網站）的資料模型、JSON 轉換與本機分攤計算。
 * 唯一依據：43 號 docs/api-contract.md 與 src/lib/ledger.ts；公式要跟資料庫 generated column 一致。
 * 純 Kotlin（只用 org.json），JVM 單元測試可直接跑。
 */

/** 倬、姬 */
enum class Person(val wire: String, val label: String) {
    ZHUO("zhuo", "倬"),
    JI("ji", "姬");

    companion object {
        fun of(wire: String?): Person = entries.firstOrNull { it.wire == wire } ?: JI
    }
}

/** 消費、匯款／還款 */
enum class Kind(val wire: String, val label: String) {
    EXPENSE("expense", "消費"),
    TRANSFER("transfer", "匯款");

    companion object {
        fun of(wire: String?): Kind = entries.firstOrNull { it.wire == wire } ?: EXPENSE
    }
}

/** 平分、倬請、姬請 */
enum class Split(val wire: String, val label: String) {
    HALF("half", "平分"),
    ZHUO("zhuo", "倬請"),
    JI("ji", "姬請");

    companion object {
        fun of(wire: String?): Split = entries.firstOrNull { it.wire == wire } ?: HALF
    }
}

/** 與 43 號 CATEGORIES 相同 */
val LEDGER_CATEGORIES = listOf("餐飲", "日用品", "便利商店", "家居", "交通", "娛樂", "醫療", "服飾", "其他")

/** 要寫進帳本的一筆（尚未有 id） */
data class EntryDraft(
    val item: String,
    val amount: Int,
    val payer: Person = Person.JI,
    val split: Split = Split.HALF,
    val kind: Kind = Kind.EXPENSE,
    val category: String = "其他",
    val note: String? = null,
    /** ISO 8601（含時區），null＝伺服器用現在時間 */
    val occurredAt: String? = null,
    val rawText: String? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("kind", kind.wire)
        put("item", item)
        put("amount", amount)
        put("payer", payer.wire)
        // 匯款時 split 固定 half（契約規定）
        put("split", if (kind == Kind.TRANSFER) Split.HALF.wire else split.wire)
        put("category", category)
        putOpt("note", note)
        putOpt("occurred_at", occurredAt)
        putOpt("raw_text", rawText)
    }

    companion object {
        fun fromJson(o: JSONObject) = EntryDraft(
            item = o.optString("item"),
            amount = o.optInt("amount"),
            payer = Person.of(o.optStringOrNull("payer")),
            split = Split.of(o.optStringOrNull("split")),
            kind = Kind.of(o.optStringOrNull("kind")),
            category = o.optStringOrNull("category") ?: "其他",
            note = o.optStringOrNull("note"),
            occurredAt = o.optStringOrNull("occurred_at"),
            rawText = o.optStringOrNull("raw_text"),
        )
    }
}

/** 伺服器上的一筆帳 */
data class Entry(
    val id: Long,
    val draft: EntryDraft,
    val createdBy: String,
    val createdAt: String,
    val updatedAt: String,
    val deletedAt: String?,
    val zhuoShare: Int,
    val zhuoDelta: Int,
) {
    val item get() = draft.item
    val amount get() = draft.amount
    val occurredAt get() = draft.occurredAt

    fun toJson(): JSONObject = draft.toJson().apply {
        put("id", id)
        put("created_by", createdBy)
        put("created_at", createdAt)
        put("updated_at", updatedAt)
        put("deleted_at", deletedAt ?: JSONObject.NULL)
        put("zhuo_share", zhuoShare)
        put("zhuo_delta", zhuoDelta)
    }

    companion object {
        fun fromJson(o: JSONObject): Entry {
            val draft = EntryDraft.fromJson(o)
            return Entry(
                id = o.getLong("id"),
                draft = draft,
                createdBy = o.optString("created_by"),
                createdAt = o.optString("created_at"),
                updatedAt = o.optString("updated_at"),
                deletedAt = o.optStringOrNull("deleted_at"),
                // 舊資料或欄位缺漏時用本機公式補
                zhuoShare = if (o.has("zhuo_share") && !o.isNull("zhuo_share")) o.getInt("zhuo_share") else zhuoShare(draft),
                zhuoDelta = if (o.has("zhuo_delta") && !o.isNull("zhuo_delta")) o.getInt("zhuo_delta") else zhuoDelta(draft),
            )
        }
    }
}

/** 修改一筆帳：null 的欄位不送（不改） */
data class EntryPatch(
    val item: String? = null,
    val amount: Int? = null,
    val payer: Person? = null,
    val split: Split? = null,
    val kind: Kind? = null,
    val category: String? = null,
    val note: String? = null,
    val occurredAt: String? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        putOpt("item", item)
        putOpt("amount", amount)
        putOpt("payer", payer?.wire)
        putOpt("split", split?.wire)
        putOpt("kind", kind?.wire)
        putOpt("category", category)
        putOpt("note", note)
        putOpt("occurred_at", occurredAt)
    }
}

/** 店家詞庫（ledger_stores） */
data class Store(
    val id: Long,
    val name: String,
    val aliases: List<String> = emptyList(),
    val category: String? = null,
    val useCount: Int = 0,
) {
    companion object {
        fun fromJson(o: JSONObject) = Store(
            id = o.getLong("id"),
            name = o.optString("name"),
            aliases = o.optJSONArray("aliases")?.let { a -> List(a.length()) { a.optString(it) } } ?: emptyList(),
            category = o.optStringOrNull("category"),
            useCount = o.optInt("use_count"),
        )
    }
}

/** 修改店家：null 的欄位不送 */
data class StorePatch(val name: String? = null, val aliases: List<String>? = null, val category: String? = null) {
    fun toJson(): JSONObject = JSONObject().apply {
        putOpt("name", name)
        aliases?.let { put("aliases", JSONArray(it)) }
        putOpt("category", category)
    }
}

/** 登入的記帳成員 */
data class Member(val email: String, val code: Person, val name: String) {
    companion object {
        fun fromJson(o: JSONObject) = Member(o.optString("email"), Person.of(o.optStringOrNull("code")), o.optString("name"))
    }
}

/** 倬的分攤額：平分時零頭算倬（無條件進位）；倬請＝全額；姬請＝0；匯款＝0 */
fun zhuoShare(kind: Kind, amount: Int, split: Split): Int = when {
    kind == Kind.TRANSFER -> 0
    split == Split.HALF -> (amount + 1) / 2 // 正整數的 ceil(amount / 2)
    split == Split.ZHUO -> amount
    else -> 0
}

fun zhuoShare(d: EntryDraft): Int = zhuoShare(d.kind, d.amount, d.split)

/** 對「倬預付餘額」的影響：正數＝倬多付、負數＝倬欠姬（與 43 號 ledger.ts 的 zhuoDelta 一致） */
fun zhuoDelta(kind: Kind, amount: Int, payer: Person, split: Split): Int {
    if (kind == Kind.TRANSFER) return if (payer == Person.ZHUO) amount else -amount
    val share = zhuoShare(kind, amount, split)
    return if (payer == Person.JI) -share else amount - share
}

fun zhuoDelta(d: EntryDraft): Int = zhuoDelta(d.kind, d.amount, d.payer, d.split)

/** 「平分」「倬請」「姬請」「倬匯給姬」「姬還給倬」 */
fun splitLabel(kind: Kind, payer: Person, split: Split): String = when {
    kind == Kind.TRANSFER -> if (payer == Person.ZHUO) "倬匯給姬" else "姬還給倬"
    else -> split.label
}

/** org.json 的 optString 對 null 會回 "null" 或 ""，這裡統一成 Kotlin null */
internal fun JSONObject.optStringOrNull(key: String): String? =
    if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }
