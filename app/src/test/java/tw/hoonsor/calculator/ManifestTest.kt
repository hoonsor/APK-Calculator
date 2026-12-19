package tw.hoonsor.calculator

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import tw.hoonsor.calculator.agent.CalcAgentCatalog
import java.io.File

/** docs/agent-manifest.json 必須與 describe 完全一致（版本號、規劃中標記除外）；語音總控 AGENT_PROTOCOL.md 第 6 節 */
class ManifestTest {
    private val file = listOf(File("../docs/agent-manifest.json"), File("docs/agent-manifest.json")).first { it.parentFile?.exists() == true }

    @Test fun manifestMatchesDescribe() {
        val actual = CalcAgentCatalog.describe("x").apply { remove("version") }
        // 設 UPDATE_MANIFEST=1 跑一次測試就會重寫 manifest（改動作後用）
        if (System.getenv("UPDATE_MANIFEST") == "1") file.writeText(CalcAgentCatalog.describe("0.1.0").toString(2), Charsets.UTF_8)
        val expected = JSONObject(file.readText(Charsets.UTF_8)).apply { remove("version"); remove("status") }
        assertTrue("docs/agent-manifest.json 與 CalcAgentCatalog 不一致", expected.similar(actual))
    }

    @Test fun actionNames() {
        val names = CalcAgentCatalog.actions.map { it.getString("name") }
        assertEquals(listOf("calc_evaluate", "fx_convert", "fx_rate", "ledger_recent", "ledger_balance", "backup_export", "backup_import", "log_upload"), names)
        assertEquals("destructive", CalcAgentCatalog.actions.first { it.getString("name") == "backup_import" }.getString("risk"))
    }
}
