package tw.hoonsor.calculator

import android.app.Application
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import tw.hoonsor.calculator.core.EntryDraft
import tw.hoonsor.calculator.core.Kind
import tw.hoonsor.calculator.core.Person
import tw.hoonsor.calculator.core.Split
import tw.hoonsor.calculator.data.AddResult
import tw.hoonsor.calculator.data.FxRepository
import tw.hoonsor.calculator.data.LedgerRepository
import tw.hoonsor.calculator.data.Settings
import tw.hoonsor.calculator.work.Jobs

/** 單例：ContentProvider 比 Application.onCreate 早建立，所以 AgentProvider、小工具也會呼叫 [init] */
object Graph {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var ready = false
    lateinit var app: Context
        private set
    lateinit var settings: Settings
        private set
    lateinit var fx: FxRepository
        private set
    lateinit var ledger: LedgerRepository
        private set

    @Synchronized
    fun init(context: Context) {
        if (ready) return
        app = context.applicationContext
        initLog(app)
        settings = Settings(app)
        fx = FxRepository(app)
        ledger = LedgerRepository.get(app)
        ready = true
    }

    fun initLog(app: Context) {
        tw.hoonsor.log.HLog.init(app, if (app.packageName.endsWith(".lab")) "Calculator-LAB" else "Calculator")
        tw.hoonsor.backup.AutoBackup.logger = tw.hoonsor.backup.AutoBackup.Logger { msg -> tw.hoonsor.log.HLog.i("Backup", msg) }
    }

    /**
     * 小工具與 APP 共用的「送出一筆記帳」：回傳要顯示的一句話。
     * ✓ 開頭＝已寫進帳本；⏳ 開頭＝先存在手機（沒網路或還沒登入），之後自動補送；其他＝沒送出（草稿保留）。
     */
    suspend fun ledgerAdd(store: String, amount: Int, payer: String, split: String, note: String? = null): String {
        val draft = EntryDraft(item = store, amount = amount, payer = Person.of(payer), split = Split.of(split), note = note)
        // 不在預設按鈕裡的店名（「其他」打的）順便教給帳本的店家詞庫
        val learn = if (store in settings.storeButtons) emptyList() else listOf(store)
        val tail = "${store} $${"%,d".format(amount)}（${draft.payer.label}付・${draft.split.label}）"
        return when (val r = ledger.add(draft, learn)) {
            is AddResult.Sent -> "✓ 已送出：$tail"
            is AddResult.Queued -> { Jobs.flushWhenOnline(app); "⏳ 沒網路，已存手機：$tail" }
            is AddResult.NotLoggedIn -> "⏳ 已存手機，登入帳本後補送：$tail"
            is AddResult.Rejected -> "帳本不收：${r.message}"
        }
    }
}

/**
 * 匯款／還款（43 號帳本的 kind=transfer，格式跟網站一致）：
 * 倬 → 姬＝倬匯入金額，倬預付餘額加全額；姬 → 倬＝姬還款，餘額減全額。
 */
suspend fun Graph.ledgerTransfer(amount: Int, from: Person, note: String? = null): String {
    val draft = EntryDraft(
        item = if (from == Person.ZHUO) "倬匯款給姬" else "姬還款給倬",
        amount = amount, payer = from, split = Split.HALF, kind = Kind.TRANSFER, category = "轉帳", note = note,
    )
    val tail = "${draft.item} $${"%,d".format(amount)}"
    return when (val r = ledger.add(draft, emptyList())) {
        is AddResult.Sent -> "✓ 已送出：$tail"
        is AddResult.Queued -> { Jobs.flushWhenOnline(app); "⏳ 沒網路，已存手機：$tail" }
        is AddResult.NotLoggedIn -> "⏳ 已存手機，登入帳本後補送：$tail"
        is AddResult.Rejected -> "帳本不收：${r.message}"
    }
}

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Graph.initLog(this)
        Graph.init(this)
        Jobs.ensure(this)
        runCatching { tw.hoonsor.backup.AutoBackup.ensureScheduled(this) }
    }
}
