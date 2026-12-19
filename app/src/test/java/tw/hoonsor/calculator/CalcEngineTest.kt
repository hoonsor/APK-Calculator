package tw.hoonsor.calculator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tw.hoonsor.calculator.core.CalcEngine
import tw.hoonsor.calculator.core.CalcState
import java.math.BigDecimal

class CalcEngineTest {
    private val M = "−" // −

    private fun ev(e: String): String? = CalcEngine.evaluate(e)?.let { CalcEngine.raw(it) }

    /** 依序按鍵，例 keys("1","+","2","=")。 */
    private fun keys(vararg k: String, start: CalcState = CalcState()): CalcState =
        k.fold(start) { s, key -> CalcEngine.press(s, key) }

    private fun type(seq: String, start: CalcState = CalcState()): CalcState =
        seq.fold(start) { s, c -> CalcEngine.press(s, c.toString()) }

    // ── evaluate ──
    @Test fun 浮點經典_01加02() = assertEquals("0.3", ev("0.1+0.2"))
    @Test fun 乘法_1點005乘100() = assertEquals("100.5", ev("1.005×100"))
    @Test fun 精確值_2點675() = assertEquals("2.675", ev("2.675"))
    @Test fun 格式化_2點675四捨五入到2位() = assertEquals("2.68", CalcEngine.format(BigDecimal("2.675"), 2))
    @Test fun 除以0回null() = assertNull(CalcEngine.evaluate("5÷0"))
    @Test fun 除以0點0也回null() = assertNull(CalcEngine.evaluate("5÷0.0"))
    @Test fun 乘除優先() = assertEquals("14", ev("2+3×4"))
    @Test fun 混合優先序() = assertEquals("3475", ev("3500×1.05${M}200"))
    @Test fun 由左到右除乘() = assertEquals("6", ev("8÷4×3"))
    @Test fun 百分比() = assertEquals("0.5", ev("50%"))
    @Test fun 百分比乘法() = assertEquals("10", ev("200×5%"))
    @Test fun 開頭負數() = assertEquals("${M}2", ev("${M}5+3"))
    @Test fun 運算子後負數() = assertEquals("${M}6", ev("3×${M}2"))
    @Test fun 減負數() = assertEquals("1253", ev("3${M}${M}1250"))
    @Test fun 結尾運算子忽略() = assertEquals("5", ev("5+"))
    @Test fun 結尾運算子加負號忽略() = assertEquals("5", ev("5×${M}"))
    @Test fun 格式錯誤_兩個小數點() = assertNull(CalcEngine.evaluate("1.2.3"))
    @Test fun 格式錯誤_開頭乘號() = assertNull(CalcEngine.evaluate("×5"))
    @Test fun 空算式回null() = assertNull(CalcEngine.evaluate(""))
    @Test fun 除法尾差修正() = assertEquals("1", ev("1÷3×3"))
    @Test fun 除法精度() = assertEquals("0.3333333333333333333333333333333333".take(32), ev("1÷3")!!.take(32))
    @Test fun ASCII減號也可以() = assertEquals("7", ev("10-3"))

    // ── format / raw ──
    @Test fun 千分位與負號() = assertEquals("${M}1,234,567.5", CalcEngine.format(BigDecimal("-1234567.50")))
    @Test fun 格式化去尾0() = assertEquals("3,475", CalcEngine.format(BigDecimal("3475.000")))
    @Test fun raw不用科學記號() = assertEquals("10000000000", CalcEngine.raw(BigDecimal("1E+10")))
    @Test fun raw負數() = assertEquals("${M}0.25", CalcEngine.raw(BigDecimal("-0.250")))

    // ── press ──
    @Test fun 按鍵基本流程() {
        val s = type("12+3=")
        assertEquals("15", s.expr)
        assertTrue(s.justEvaluated)
    }

    @Test fun 等號後按數字重新開始() = assertEquals("7", CalcEngine.press(type("1+1="), "7").expr)

    @Test fun 等號後按運算子接續() = assertEquals("2+", CalcEngine.press(type("1+1="), "+").expr)

    @Test fun 運算子連按替換() = assertEquals("5×", keys("5", "+", "−", "×").expr)

    @Test fun 空算式只能先按負號() {
        assertEquals("", keys("+").expr)
        assertEquals(M, keys("−").expr)
        assertEquals("0", CalcEngine.preview(keys("−")))
    }

    @Test fun 小數點() {
        assertEquals("0.", keys(".").expr)
        assertEquals("1.5", keys("1", ".", "5", ".").expr)
        assertEquals("1+0.", keys("1", "+", ".").expr)
    }

    @Test fun 開頭0被取代() = assertEquals("5", keys("0", "5").expr)

    @Test fun 雙零鍵() {
        assertEquals("100", keys("1", "00").expr)
        assertEquals("0", keys("00").expr)
    }

    @Test fun 百分比鍵() {
        assertEquals("50%", keys("5", "0", "%", "%").expr)
        assertEquals("50%", keys("5", "0", "%", "3").expr) // % 後不能直接接數字
        assertEquals("", keys("%").expr)
    }

    @Test fun 退格() {
        val s = keys("1", "2", "+", "⌫", "⌫")
        assertEquals("1", s.expr)
        assertFalse(s.justEvaluated)
    }

    @Test fun 清除() = assertEquals("", keys("1", "+", "2", "C").expr)

    @Test fun 正負號對整個結果() {
        val s = keys("3", "+", "2", "±")
        assertEquals("${M}5", s.expr)
        assertTrue(s.justEvaluated)
        assertEquals("5", CalcEngine.press(s, "±").expr)
    }

    @Test fun 記憶鍵流程() {
        var s = type("3500×1.05${M}200")
        s = CalcEngine.press(s, "M+")
        assertEquals(BigDecimal("3475"), s.memory)
        s = CalcEngine.press(s, "C")
        s = type("475", s)
        s = CalcEngine.press(s, "M−")
        assertEquals(BigDecimal("3000"), s.memory)
        s = keys("C", "2", "×", "MR", start = s)
        assertEquals("2×3000", s.expr)
        assertEquals("6,000", CalcEngine.preview(s))
        s = CalcEngine.press(s, "MC")
        assertEquals(BigDecimal.ZERO, s.memory)
    }

    @Test fun M加之後輸入數字重新開始() {
        // 倬回報：按 M+ 後再輸入數字會接在後面
        var s = type("5")
        s = CalcEngine.press(s, "M+")
        s = type("8", s)
        assertEquals("8", s.expr)
        s = CalcEngine.press(s, "M+")
        assertEquals(BigDecimal("13"), s.memory)
    }

    @Test fun M加先算完算式並顯示結果() {
        var s = type("6+7")
        s = CalcEngine.press(s, "M+")
        assertEquals("13", s.expr)
        assertTrue(s.justEvaluated)
        assertEquals("13+8", type("+8", s).expr) // 按運算子接著算
        assertEquals("8", type("8", s).expr)      // 按數字重新開始
    }

    @Test fun M減之後輸入數字重新開始() {
        var s = CalcEngine.press(type("20"), "M−")
        s = type("3", s)
        assertEquals("3", s.expr)
        assertEquals(BigDecimal("-20"), s.memory)
    }

    @Test fun MR之後輸入數字取代() {
        var s = CalcState(expr = "10+", memory = BigDecimal("7"))
        s = CalcEngine.press(s, "MR")
        assertEquals("10+7", s.expr)
        s = type("5", s)
        assertEquals("10+5", s.expr)
        s = type("2", s)
        assertEquals("10+52", s.expr) // 第二個數字才接在後面
    }

    @Test fun MR負記憶之後輸入數字取代含負號() {
        var s = CalcEngine.press(CalcState(expr = "3×", memory = BigDecimal("-2")), "MR")
        s = type("4", s)
        assertEquals("3×4", s.expr)
    }

    @Test fun 空算式按M加不記錄() {
        val s = CalcEngine.press(CalcState(), "M+")
        assertTrue(s.memLog.isEmpty())
    }

    @Test fun 記憶紀錄() {
        var s = CalcEngine.press(type("6+7"), "M+")
        s = CalcEngine.press(type("8", s), "M+")
        s = CalcEngine.press(type("2×3", s), "M−")
        assertEquals(3, s.memLog.size)
        assertEquals("M+ 13（6+7）", CalcEngine.memLine(s.memLog[0]))
        assertEquals("M+ 8", CalcEngine.memLine(s.memLog[1]))
        assertEquals("M${M} 6（2×3）", CalcEngine.memLine(s.memLog[2]))
        assertEquals(BigDecimal("15"), s.memLog[2].total)
        assertEquals(BigDecimal("15"), s.memory)
        // 存檔再讀回一樣
        assertEquals(s.memLog, CalcEngine.decodeMemLog(CalcEngine.encodeMemLog(s.memLog)))
        s = CalcEngine.press(s, "MC")
        assertTrue(s.memLog.isEmpty())
        assertEquals(BigDecimal.ZERO, s.memory)
    }

    @Test fun 記憶紀錄最多50筆() {
        var s = CalcState()
        repeat(60) { s = CalcEngine.press(type("1", s), "M+") }
        assertEquals(CalcEngine.MEM_LOG_MAX, s.memLog.size)
        assertEquals(BigDecimal("60"), s.memory)
    }

    @Test fun 記憶紀錄讀到壞資料略過() {
        assertTrue(CalcEngine.decodeMemLog(null).isEmpty())
        assertEquals(1, CalcEngine.decodeMemLog("x\t1\t\t1\n+\t2\t\t2\n+\tabc\t\t3").size)
    }

    @Test fun MR取代最後一個數字() {
        val s = CalcState(expr = "10+25", memory = BigDecimal("7"))
        assertEquals("10+7", CalcEngine.press(s, "MR").expr)
    }

    @Test fun MR負記憶接在運算子後() {
        val s = CalcEngine.press(CalcState(expr = "3×", memory = BigDecimal("-2")), "MR")
        assertEquals("3×${M}2", s.expr)
        assertEquals("${M}6", CalcEngine.preview(s))
    }

    @Test fun 等號後MR取代() {
        val s = CalcEngine.press(CalcState(expr = "99", justEvaluated = true, memory = BigDecimal("1.5")), "MR")
        assertEquals("1.5", s.expr)
    }

    @Test fun 錯誤算式等號不變() {
        val s = type("5÷0=")
        assertEquals("5÷0", s.expr)
        assertEquals("錯誤", CalcEngine.preview(s))
    }

    @Test fun 錯誤算式M加不改記憶() {
        val s = CalcEngine.press(CalcState(expr = "5÷0", memory = BigDecimal("8")), "M+")
        assertEquals(BigDecimal("8"), s.memory)
    }

    @Test fun 超長算式限制40字() {
        val s = type("1".repeat(60))
        assertEquals(CalcEngine.MAX_LEN, s.expr.length)
    }

    @Test fun 預覽空算式為0() = assertEquals("0", CalcEngine.preview(CalcState()))

    @Test fun 預覽結尾運算子() = assertEquals("1,200", CalcEngine.preview(type("1200×")))

    @Test fun 浮點經典按鍵版() = assertEquals("0.3", type("0.1+0.2=").expr)
}
