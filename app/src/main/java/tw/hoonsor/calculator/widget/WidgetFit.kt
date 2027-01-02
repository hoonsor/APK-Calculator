package tw.hoonsor.calculator.widget

import kotlin.math.max
import kotlin.math.min

/**
 * 依小工具實際大小（dp）算每個按鍵放得下的字級。小工具可以拉大縮小，固定字級一定會在某個尺寸被切掉。
 * 數字對應 tools/gen_widget_layout.py 的版面，改版面時要一起改；WidgetFitTest 會用真正的排版檢查。
 */
class WidgetFit(w: Int, h: Int, fxChipRows: Int = 1) {
    /** 按鍵寬：扣掉左右內距與分頁欄 72，四欄，左右間距 6 */
    val keyW = (w - 72) / 4f - 6

    /** 各頁按鍵高：扣掉上下內距 24 與按鍵以外的固定高度，再平分 */
    private val calcH = (h - 24 - 86 - 41 - 5) / 5f - 6
    private val fxH = (h - 24 - 110 - 5 - 37 * fxChipRows - 5) / 4f - 6
    private val ledgerH = (h - 24 - 50 - 5 - 111 - 3) / 4f - 6

    fun calc(label: String) = size(label, if (label in MEM) 30f else calcH)
    fun fx(label: String) = size(label, fxH)
    fun ledger(label: String) = size(label, ledgerH)

    private fun size(label: String, keyH: Float) = fit(listOf(label), keyH, MAX[label] ?: 33f)

    private fun fit(lines: List<String>, keyH: Float, cap: Float): Float {
        val lineH = if (lines.any { l -> l.any(::isCjk) }) CJK_LINE else LATIN_LINE
        val em = lines.maxOf { l -> l.sumOf { c -> if (isCjk(c)) 1.0 else if (c == 'M') 0.95 else 0.7 } }.toFloat()
        // 多行的字四周多留 2dp，才不會貼著按鍵邊
        val pad = if (lines.size > 1) 4f else 0f
        return max(MIN, min(cap, min((keyH - pad) / (lineH * lines.size), (keyW - 4 - pad) / em)))
    }

    /** 「帶入計算機結果」：全名放得下就用全名（挑字最大的斷行），太小才縮寫成「帶入結果」 */
    val take: Pair<String, Float> = run {
        fun best(options: List<String>) = options.map { it to fit(it.split("\n"), fxH, 14f) }.maxBy { it.second }
        best(listOf("帶入計算機\n結果", "帶入\n計算機\n結果")).takeIf { it.second >= 10f } ?: best(listOf("帶入\n結果", "帶入結果"))
    }

    /** 匯率頁幣別鈕（五個一排，左右間距 5） */
    val chip = min(12f, ((w - 72) / 5f - 5 - 2) / 3.1f)

    private companion object {
        const val MIN = 7f
        /** 行高／字級，比 Roboto（1.17）、思源黑體（1.45）略大，留給各廠牌字型 */
        const val LATIN_LINE = 1.2f
        const val CJK_LINE = 1.5f
        val MEM = setOf("MC", "M+", "M−", "MR")
        val MAX = mapOf(
            "+" to 36f, "−" to 36f, "×" to 36f, "÷" to 36f, "=" to 36f, "C" to 28f, "%" to 28f, "±" to 28f,
            "MC" to 17f, "M+" to 17f, "M−" to 17f, "MR" to 17f, "送出" to 20f, "詳細" to 19f,
        )
        fun isCjk(c: Char) = c.code >= 0x2E80
    }
}
