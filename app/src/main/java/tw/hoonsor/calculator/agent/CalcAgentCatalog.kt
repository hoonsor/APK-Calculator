package tw.hoonsor.calculator.agent

import org.json.JSONArray
import org.json.JSONObject
import tw.hoonsor.agent.HoonsorAgent

/**
 * 動作清單（describe）。純資料，JVM 測試會跟 docs/agent-manifest.json 比對。
 * 協定見語音總控的 docs/AGENT_PROTOCOL.md；本 APP 的行為見 docs/AGENT_API.md。
 */
object CalcAgentCatalog {
    const val APP = "Hoonsor 計算機"
    const val PACKAGE = "tw.hoonsor.calculator"
    const val DESCRIPTION = "計算機（十進位精確運算）、臺灣銀行即期匯率換算（台幣換外幣用即期賣出、外幣換台幣用即期買入），以及查倬姬帳本最近的記帳與倬預付餘額。記帳本身請用倬姬帳本的語音記帳。"

    private fun s(desc: String, enum: List<String>? = null) = JSONObject().put("type", "string")
        .apply { if (enum != null) put("enum", JSONArray(enum)) }.put("description", desc)
    private fun n(desc: String) = JSONObject().put("type", "number").put("description", desc)
    private fun i(desc: String, min: Int, max: Int) = JSONObject().put("type", "integer").put("minimum", min).put("maximum", max).put("description", desc)
    private fun obj(vararg p: Pair<String, JSONObject>, required: List<String> = emptyList()) = JSONObject().put("type", "object")
        .put("properties", JSONObject().apply { p.forEach { (k, v) -> put(k, v) } }).put("required", JSONArray(required))

    private val currency = "幣別代碼：TWD、USD、JPY、KRW、CNY、EUR、HKD、THB、GBP、AUD、SGD 等臺銀有掛牌的幣別"

    val actions: List<JSONObject> = listOf(
        HoonsorAgent.action(
            "calc_evaluate", "計算",
            "算一個算式並唸出結果，用十進位精確運算（金額不會有 0.1＋0.2 的誤差）。expression 用阿拉伯數字與 + - * / % 或 × ÷ −，例如「3500*1.05-200」；口語數字請先轉成阿拉伯數字。",
            "read",
            obj("expression" to s("要算的算式，例如 3500*1.05-200、12000/3、850*0.8"), required = listOf("expression")),
            listOf("幫我算三千五乘以一點零五再減兩百", "一萬兩千除以三是多少", "八百五打八折多少", "兩千三加四百五十加一千二"),
        ),
        HoonsorAgent.action(
            "fx_convert", "匯率換算",
            "用臺灣銀行即期匯率換算金額：台幣換外幣用即期賣出、外幣換台幣用即期買入；臺銀沒有即期價的幣別（如韓元）改用現金價並會說明。from、to 其中一個必須是 TWD。匯率每天更新，沒網路時用上次的並說是哪一天的。",
            "read",
            obj(
                "amount" to n("金額，例如 10000"),
                "from" to s("原本的幣別，預設 TWD；$currency"),
                "to" to s("要換成的幣別，預設 TWD；$currency"),
                required = listOf("amount"),
            ),
            listOf("一萬塊台幣可以換多少日圓", "五萬日圓是多少台幣", "三百美金多少台幣", "兩千人民幣換台幣多少"),
        ),
        HoonsorAgent.action(
            "fx_rate", "查匯率", "唸某個幣別今天的臺灣銀行即期買入與即期賣出匯率（沒有即期價就唸現金價）。", "read",
            obj("currency" to s(currency), required = listOf("currency")),
            listOf("日圓現在匯率多少", "美金今天多少", "韓元匯率"),
        ),
        HoonsorAgent.action(
            "ledger_recent", "最近的記帳", "唸倬姬帳本最近幾筆記帳（日期、店家、金額、誰付、怎麼分），還沒送出的會說「待送出」。要記一筆新的帳請用倬姬帳本的語音記帳。", "read",
            obj("count" to i("要唸幾筆，預設 3", 1, 10)),
            listOf("最近記了什麼帳", "剛剛那筆帳有記到嗎", "唸最近五筆記帳"),
        ),
        HoonsorAgent.action(
            "ledger_balance", "倬預付餘額", "唸倬姬帳本目前的倬預付餘額：正數是倬多付、負數是倬欠姬。", "read", obj(),
            listOf("帳本現在誰欠誰", "我預付了多少", "現在要還姬多少錢"),
        ),
        HoonsorAgent.action(
            "backup_export", "備份計算機設定", "把計算機的設定（店家按鈕、幣別、記憶值、待送出的帳）備份到下載資料夾。", "reversible", obj(),
            listOf("備份計算機", "把計算機設定存一份"),
        ),
        HoonsorAgent.action(
            "backup_import", "匯入計算機備份", "開啟檔案選擇畫面，從備份檔還原計算機設定；會覆蓋目前設定（匯入前先自動備份），一定會先問確定。", "destructive",
            obj("mode" to s("replace＝取代（預設）、merge＝合併", listOf("replace", "merge"))),
            listOf("還原計算機的備份", "匯入計算機設定"),
        ),
        HoonsorAgent.action(
            "log_upload", "上傳 Log", "把計算機的問題排查紀錄（Log）存到備份資料夾，Dropsync 同步後電腦上的 Claude 就能直接讀。", "reversible", obj(),
            listOf("把計算機的 Log 傳上去", "計算機剛剛怪怪的，把紀錄傳給電腦", "上傳計算機的 Log"),
        ),
    )

    fun describe(version: String): JSONObject = HoonsorAgent.describe(APP, PACKAGE, version, DESCRIPTION, actions)
}
