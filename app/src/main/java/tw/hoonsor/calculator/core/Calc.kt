package tw.hoonsor.calculator.core

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * 計算頁的狀態。
 * - expr：畫面上排的算式字串，運算子用 + − × ÷（− 是 U+2212）。
 * - justEvaluated：剛按過 = 或 ±，下一個數字鍵會重新開始。
 * - memory：M+／M− 累積的記憶值。
 */
data class CalcState(
    val expr: String = "",
    val justEvaluated: Boolean = false,
    val memory: BigDecimal = BigDecimal.ZERO,
)

/**
 * 計算核心（純 Kotlin，全程 BigDecimal，不用浮點數）。
 * 行為對照設計稿 docs/design/Widget.dc.html 的 calcPress。
 */
object CalcEngine {
    const val MINUS = '−' // −
    const val MAX_LEN = 40
    private const val OPS = "+−×÷"

    /** 除法精度。 */
    private val DIV_MC = MathContext(34, RoundingMode.HALF_UP)

    /** 最終結果的有效位數：吃掉 1÷3×3 這類除法尾差（0.999…9 → 1）。 */
    private val RESULT_MC = MathContext(30, RoundingMode.HALF_UP)

    private fun isOp(c: Char) = OPS.indexOf(c) >= 0

    // ───────────────────────── 求值 ─────────────────────────

    /**
     * 計算算式的值。支援 + − × ÷、數字後接 %（÷100）、× ÷ 優先於 + −、
     * 開頭或運算子後面的 − 當負號；結尾多出的運算子忽略。
     * 除以 0、格式錯誤或空算式回 null。
     */
    fun evaluate(expr: String): BigDecimal? {
        val s = expr.trim().replace('-', MINUS)
        if (s.isEmpty()) return null

        // 依序拆成 數值、運算子、數值…
        val nums = ArrayList<BigDecimal>()
        val ops = ArrayList<Char>()
        var i = 0
        val n = s.length
        while (i < n) {
            // 期待運算元：可有一個負號
            var negative = false
            if (s[i] == MINUS) {
                negative = true
                i++
            }
            if (i >= n) {
                // 結尾只剩運算子（或負號）：忽略
                if (ops.isEmpty() && nums.isEmpty()) return null
                break
            }
            val start = i
            var dot = false
            while (i < n && (s[i].isDigit() || s[i] == '.')) {
                if (s[i] == '.') {
                    if (dot) return null
                    dot = true
                }
                i++
            }
            var token = s.substring(start, i)
            if (token.isEmpty() || token == ".") return null
            if (token.endsWith(".")) token = token.dropLast(1)
            var v = try {
                BigDecimal(token)
            } catch (e: NumberFormatException) {
                return null
            }
            if (i < n && s[i] == '%') {
                v = v.movePointLeft(2)
                i++
            }
            if (negative) v = v.negate()
            nums.add(v)

            // 期待運算子或結尾
            if (i >= n) break
            if (!isOp(s[i])) return null
            ops.add(s[i])
            i++
        }
        if (nums.isEmpty()) return null
        // 結尾多出的運算子丟掉
        while (ops.size >= nums.size) ops.removeAt(ops.size - 1)

        // 先算 × ÷
        val terms = ArrayList<BigDecimal>()
        val addOps = ArrayList<Char>()
        terms.add(nums[0])
        for (k in ops.indices) {
            val b = nums[k + 1]
            when (ops[k]) {
                '×' -> terms[terms.size - 1] = terms.last().multiply(b)
                '÷' -> {
                    if (b.signum() == 0) return null
                    terms[terms.size - 1] = terms.last().divide(b, DIV_MC)
                }
                else -> {
                    addOps.add(ops[k])
                    terms.add(b)
                }
            }
        }
        // 再算 + −
        var r = terms[0]
        for (k in addOps.indices) {
            r = if (addOps[k] == '+') r.add(terms[k + 1]) else r.subtract(terms[k + 1])
        }
        return normalize(r.round(RESULT_MC))
    }

    /** 去掉尾 0，但不留負的 scale（3000 不變成 3E+3），讓 equals 與顯示都直覺。 */
    private fun normalize(v: BigDecimal): BigDecimal {
        if (v.signum() == 0) return BigDecimal.ZERO
        val x = v.stripTrailingZeros()
        return if (x.scale() < 0) x.setScale(0) else x
    }

    // ───────────────────────── 按鍵 ─────────────────────────

    /** 算式結尾正在輸入的數字（不含負號與 %）；結尾不是數字時回空字串。 */
    private fun trailingNumber(expr: String): String {
        var i = expr.length
        while (i > 0 && (expr[i - 1].isDigit() || expr[i - 1] == '.')) i--
        return expr.substring(i)
    }

    private fun withLimit(old: CalcState, newExpr: String): CalcState =
        if (newExpr.length > MAX_LEN) old.copy(justEvaluated = false) else old.copy(expr = newExpr, justEvaluated = false)

    /** 目前算式的值；空算式當 0；算不出來回 null。 */
    private fun currentValue(expr: String): BigDecimal? =
        if (expr.isEmpty() || expr == MINUS.toString()) BigDecimal.ZERO else evaluate(expr)

    fun press(s: CalcState, key: String): CalcState {
        val expr = s.expr
        val last = expr.lastOrNull()
        return when {
            key == "00" || (key.length == 1 && key[0].isDigit()) -> {
                if (s.justEvaluated) return s.copy(expr = if (key == "00") "0" else key, justEvaluated = false)
                if (last == '%') return s // % 後面不能直接接數字
                val cur = trailingNumber(expr)
                val newExpr = if (cur == "0") {
                    // 開頭的 0 直接換掉，避免 007
                    expr.dropLast(1) + if (key == "00") "0" else key
                } else if (cur.isEmpty() && key == "00") {
                    expr + "0"
                } else {
                    expr + key
                }
                withLimit(s, newExpr)
            }
            key == "." -> {
                val base = if (s.justEvaluated) "" else expr
                if (base.lastOrNull() == '%') return s
                val cur = trailingNumber(base)
                if (cur.contains('.')) return s.copy(justEvaluated = false)
                withLimit(s, base + if (cur.isEmpty()) "0." else ".")
            }
            key.length == 1 && isOp(key[0]) -> {
                val k = key[0]
                var e = expr
                if (last != null && isOp(last)) e = e.dropLast(1)
                if (e.isNotEmpty() || k == MINUS) e += k
                withLimit(s, e)
            }
            key == "%" -> {
                if (last != null && last.isDigit()) withLimit(s, expr + "%") else s
            }
            key == "⌫" -> s.copy(expr = expr.dropLast(1), justEvaluated = false)
            key == "C" -> s.copy(expr = "", justEvaluated = false)
            key == "±" -> {
                if (expr.isEmpty()) return s
                val v = currentValue(expr) ?: return s
                s.copy(expr = raw(v.negate()), justEvaluated = true)
            }
            key == "=" -> {
                if (expr.isEmpty()) return s
                val v = currentValue(expr) ?: return s
                s.copy(expr = raw(v), justEvaluated = true)
            }
            key == "MC" -> s.copy(memory = BigDecimal.ZERO)
            key == "M+" -> {
                val v = currentValue(expr) ?: return s
                s.copy(memory = normalize(s.memory.add(v)))
            }
            key == "M−" || key == "M-" -> {
                val v = currentValue(expr) ?: return s
                s.copy(memory = normalize(s.memory.subtract(v)))
            }
            key == "MR" -> {
                val mr = raw(s.memory)
                val newExpr = when {
                    s.justEvaluated || expr.isEmpty() -> mr
                    last != null && isOp(last) -> expr + mr
                    else -> {
                        var i = expr.length
                        while (i > 0 && (expr[i - 1].isDigit() || expr[i - 1] == '.' || expr[i - 1] == '%')) i--
                        expr.substring(0, i) + mr
                    }
                }
                s.copy(expr = newExpr, justEvaluated = false)
            }
            else -> s
        }
    }

    // ───────────────────────── 顯示 ─────────────────────────

    /** 下排即時結果：空算式 "0"，算不出來 "錯誤"。 */
    fun preview(s: CalcState): String {
        val e = s.expr
        if (e.isEmpty() || e == MINUS.toString()) return "0"
        val v = evaluate(e) ?: return "錯誤"
        return format(v)
    }

    /** 千分位、最多 maxFrac 位小數（四捨五入）、去掉多餘 0、負號用 −。 */
    fun format(v: BigDecimal, maxFrac: Int = 10): String {
        var x = v.setScale(maxFrac, RoundingMode.HALF_UP).stripTrailingZeros()
        if (x.signum() == 0) return "0"
        val negative = x.signum() < 0
        x = x.abs()
        val plain = x.toPlainString()
        val dot = plain.indexOf('.')
        val intPart = if (dot >= 0) plain.substring(0, dot) else plain
        val fracPart = if (dot >= 0) plain.substring(dot) else ""
        val sb = StringBuilder()
        for ((idx, c) in intPart.withIndex()) {
            if (idx > 0 && (intPart.length - idx) % 3 == 0) sb.append(',')
            sb.append(c)
        }
        return (if (negative) MINUS.toString() else "") + sb + fracPart
    }

    /** 轉回可放回算式的字串：負號 −、無千分位、不用科學記號。 */
    fun raw(v: BigDecimal): String {
        val x = normalize(v)
        val plain = x.abs().toPlainString()
        return if (x.signum() < 0) "$MINUS$plain" else plain
    }
}
