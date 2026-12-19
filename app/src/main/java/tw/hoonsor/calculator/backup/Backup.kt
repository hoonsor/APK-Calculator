package tw.hoonsor.calculator.backup

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import tw.hoonsor.calculator.BuildConfig
import tw.hoonsor.calculator.Graph
import tw.hoonsor.calculator.data.QueuedDraft
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * 備份四件套（F15）：分享、存到下載資料夾、從檔案匯入（合併／取代）、匯入前自動備份可復原。
 * 內容：設定（店家按鈕、幣別、記憶值、記帳草稿）＋還沒送出的帳。
 * 不備份：帳本登入憑證（Keystore 加密，換手機解不開，重新登入即可）、匯率與紀錄快取（可重抓）。
 */
object Backup {
    const val SCHEMA = 1
    private const val APP_ID = "tw.hoonsor.calculator"

    private fun body(): JSONObject = JSONObject().put("schema", SCHEMA).put("app", APP_ID)
        .put("settings", Graph.settings.export())
        .put("pending", JSONArray(Graph.ledger.pending().map { it.toJson() }))

    /** 每日自動備份用：輸出可重現（不寫時間、zip 項目時間固定），內容沒變模組就不另存 */
    fun writeStable(out: java.io.OutputStream) {
        val z = ZipOutputStream(out)
        z.putNextEntry(ZipEntry("backup.json").apply { time = FIXED_ZIP_TIME })
        z.write(body().toString(2).toByteArray(Charsets.UTF_8))
        z.closeEntry()
        z.finish()
    }

    private const val FIXED_ZIP_TIME = 1_767_196_800_000L

    fun fileName() = "Calculator-backup-${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))}.zip"

    fun export(context: Context): File {
        val dir = File(context.cacheDir, "backup").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val f = File(dir, fileName())
        val o = body().put("version", BuildConfig.VERSION_NAME).put("exportedAt", LocalDateTime.now().toString())
        ZipOutputStream(f.outputStream()).use { z ->
            z.putNextEntry(ZipEntry("backup.json")); z.write(o.toString(2).toByteArray(Charsets.UTF_8)); z.closeEntry()
        }
        return f
    }

    fun shareIntent(context: Context, f: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", f)
        return Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).let { Intent.createChooser(it, "分享計算機備份").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            .also { it.clipData = android.content.ClipData.newRawUri("backup", uri) }
    }

    fun saveToDownloads(context: Context): String {
        val f = export(context)
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, f.name)
            put(MediaStore.Downloads.MIME_TYPE, "application/zip")
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("沒辦法寫入下載資料夾")
        context.contentResolver.openOutputStream(uri)!!.use { out -> f.inputStream().use { it.copyTo(out) } }
        return f.name
    }

    fun writeTo(context: Context, uri: Uri) {
        val f = export(context)
        context.contentResolver.openOutputStream(uri)!!.use { out -> f.inputStream().use { it.copyTo(out) } }
    }

    private fun undoFile(context: Context) = File(context.filesDir, "pre-import.json")
    fun hasUndo(context: Context) = undoFile(context).exists()

    /** 匯入：先存目前設定（可復原），取代＝先清掉設定再寫入；待送出的帳一律合併（不會重複、不會刪掉手機上的） */
    fun import(context: Context, uri: Uri, merge: Boolean): String {
        val text = context.contentResolver.openInputStream(uri)!!.use { input ->
            ZipInputStream(input).use { z ->
                var e = z.nextEntry
                var found: String? = null
                while (e != null) { if (e.name == "backup.json") { found = z.readBytes().toString(Charsets.UTF_8); break }; e = z.nextEntry }
                found
            }
        } ?: error("這個檔案裡沒有 backup.json，不是計算機的備份")
        val o = JSONObject(text)
        if (o.optString("app") != APP_ID) error("這不是計算機的備份")
        if (o.optInt("schema") > SCHEMA) error("備份檔版本比 APP 新，請先更新 APP")
        undoFile(context).writeText(Graph.settings.export().toString())
        Graph.settings.import(o.getJSONObject("settings"), merge)
        val pending = o.optJSONArray("pending")?.let { a -> (0 until a.length()).map { QueuedDraft.fromJson(a.getJSONObject(it)) } } ?: emptyList()
        val added = Graph.ledger.importPending(pending)
        tw.hoonsor.log.HLog.i("Backup", "匯入備份（${if (merge) "合併" else "取代"}），待送出 +$added")
        return o.optString("exportedAt")
    }

    fun undoImport(context: Context): Boolean {
        val f = undoFile(context)
        if (!f.exists()) return false
        Graph.settings.import(JSONObject(f.readText()), merge = false)
        f.delete()
        return true
    }
}

/** 每日自動備份的來源（hoonsor-kit android-auto-backup）；LAB 版分開資料夾 */
class CalcBackupSource : tw.hoonsor.backup.AutoBackup.Source {
    override fun appName(): String = if (BuildConfig.APPLICATION_ID.endsWith(".lab")) "Calculator-LAB" else "Calculator"
    override fun extension(): String = "zip"
    override fun mimeType(): String = "application/zip"
    override fun write(c: Context, out: java.io.OutputStream) {
        Graph.init(c)
        Backup.writeStable(out)
    }
}
