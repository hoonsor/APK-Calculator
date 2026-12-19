package tw.hoonsor.calculator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tw.hoonsor.calculator.core.FxCacheCodec
import tw.hoonsor.calculator.core.FxMath
import tw.hoonsor.calculator.core.FxParse
import tw.hoonsor.calculator.core.FxRate
import java.math.BigDecimal

/** 測試資料：2026-12-19 實際打 FinMind 取得（2026-12-09～12-18），存在 test/resources/fx/。 */
class FxTest {
    private fun res(name: String): String =
        requireNotNull(javaClass.getResource("/fx/$name")) { "缺少測試資料 $name" }.readText(Charsets.UTF_8)

    private fun latest(name: String): FxRate = FxParse.parseFinMind(res(name)).single()

    private fun bd(s: String) = BigDecimal(s)

    // ── FxParse ──
    @Test fun 每幣只留最新一筆_JPY() {
        val r = latest("jpy.json")
        assertEquals("JPY", r.currency)
        assertEquals("2026-12-18", r.date)
        assertEquals(bd("0.2035"), r.spotBuy)
        assertEquals(bd("0.2075"), r.spotSell)
        assertEquals(bd("0.1962"), r.cashBuy)
        assertEquals(bd("0.209"), r.cashSell)
    }

    @Test fun KRW即期價為0當null() {
        val r = latest("krw.json")
        assertNull(r.spotBuy)
        assertNull(r.spotSell)
        assertEquals(bd("0.02288"), r.cashBuy)
        assertEquals(bd("0.02678"), r.cashSell)
    }

    @Test fun USD與CNY都有即期價() {
        assertEquals(bd("33.155"), latest("usd.json").spotSell)
        assertEquals(bd("4.909"), latest("cny.json").spotBuy)
    }

    @Test fun 負數缺值null都當null且日期亂序取最新() {
        val json = """{"msg":"success","status":200,"data":[
            {"date":"2026-12-18","currency":"USD","cash_buy":-1,"spot_buy":33.0,"spot_sell":null},
            {"date":"2026-12-10","currency":"USD","cash_buy":1,"cash_sell":1,"spot_buy":1,"spot_sell":1},
            {"date":"2026-12-17","currency":"JPY","spot_buy":"0.2","spot_sell":"abc"}]}"""
        val list = FxParse.parseFinMind(json).associateBy { it.currency }
        val usd = list.getValue("USD")
        assertEquals("2026-12-18", usd.date)
        assertNull(usd.cashBuy)
        assertNull(usd.cashSell)
        assertNull(usd.spotSell)
        assertEquals(0, bd("33").compareTo(usd.spotBuy))
        assertEquals(bd("0.2"), list.getValue("JPY").spotBuy)
        assertNull(list.getValue("JPY").spotSell)
    }

    @Test fun 錯誤回應回空清單() {
        assertTrue(FxParse.parseFinMind("""{"msg":"Your level is free.","status":400}""").isEmpty())
        assertTrue(FxParse.parseFinMind("""{"msg":"success","status":200,"data":[]}""").isEmpty())
        assertTrue(FxParse.parseFinMind("<html>not json</html>").isEmpty())
    }

    // ── FxMath ──
    @Test fun 台幣換日圓用即期賣出取整數() {
        val r = FxMath.convert(bd("10000"), latest("jpy.json"), twdToForeign = true)!!
        assertEquals(bd("48193"), r.value) // 10000 ÷ 0.2075 = 48192.77…
        assertEquals("即期賣出", r.rateLabel)
        assertEquals(bd("0.2075"), r.rate)
    }

    @Test fun 日圓換台幣用即期買入() {
        val r = FxMath.convert(bd("10000"), latest("jpy.json"), twdToForeign = false)!!
        assertEquals(bd("2035.00"), r.value)
        assertEquals("即期買入", r.rateLabel)
    }

    @Test fun 台幣換美元2位小數() {
        val r = FxMath.convert(bd("1000"), latest("usd.json"), true)!!
        assertEquals(bd("30.16"), r.value) // 1000 ÷ 33.155 = 30.1613…
    }

    @Test fun 美元換台幣HALF_UP() {
        val r = FxMath.convert(bd("0.1"), latest("usd.json"), false)!!
        assertEquals(bd("3.31"), r.value) // 0.1 × 33.055 = 3.3055 → 3.31
    }

    @Test fun 韓元沒即期價退回現金賣出() {
        val r = FxMath.convert(bd("10000"), latest("krw.json"), true)!!
        assertEquals("現金賣出", r.rateLabel)
        assertEquals(bd("373413"), r.value) // 10000 ÷ 0.02678 = 373412.99…
    }

    @Test fun 韓元換台幣退回現金買入() {
        val r = FxMath.convert(bd("100000"), latest("krw.json"), false)!!
        assertEquals("現金買入", r.rateLabel)
        assertEquals(bd("2288.00"), r.value)
    }

    @Test fun 都沒有價回null() {
        val empty = FxRate("XYZ", "2026-12-18", null, null, null, null)
        assertNull(FxMath.convert(bd("100"), empty, true))
        assertNull(FxMath.convert(bd("100"), empty, false))
        assertEquals("臺銀 12/18 無匯率", FxMath.headerLabel(empty, true))
    }

    @Test fun 右上角文字() {
        assertEquals("臺銀 12/18 即期賣出 0.2075", FxMath.headerLabel(latest("jpy.json"), true))
        assertEquals("臺銀 12/18 即期買入 33.055", FxMath.headerLabel(latest("usd.json"), false))
        assertEquals("臺銀 12/18 現金賣出 0.02678", FxMath.headerLabel(latest("krw.json"), true))
        val r = FxRate("USD", "2027-01-05", bd("33.000"), bd("33.10"), null, null)
        assertEquals("臺銀 1/5 即期賣出 33.1", FxMath.headerLabel(r, true))
        assertEquals("臺銀 1/5 即期買入 33", FxMath.headerLabel(r, false))
    }

    // ── 快取格式 ──
    @Test fun 快取編碼來回一致() {
        for (f in listOf("jpy.json", "usd.json", "krw.json", "cny.json")) {
            val r = latest(f)
            assertEquals(r, FxCacheCodec.decode(FxCacheCodec.encode(r)))
        }
        assertNull(FxCacheCodec.decode(null))
        assertNull(FxCacheCodec.decode("{壞掉"))
        assertNotNull(FxCacheCodec.decode("""{"currency":"USD","date":"2026-12-18"}"""))
    }
}
