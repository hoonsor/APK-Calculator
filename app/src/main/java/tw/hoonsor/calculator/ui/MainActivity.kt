package tw.hoonsor.calculator.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tw.hoonsor.calculator.Graph
import tw.hoonsor.calculator.ui.theme.Palette
import tw.hoonsor.calculator.widget.CalcWidget

/**
 * APP 主畫面：計算／帳本／設定三個分頁（小工具裝不下的功能都在這裡）。
 * 小工具與語音動作用 EXTRA_SECTION 指定打開哪裡。
 */
class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_SECTION = "section"
        const val EXTRA_ENTRY_ID = "entryId"
        const val EXTRA_LOCAL_ID = "localId"
        const val EXTRA_IMPORT_MODE = "importMode"
        const val SECTION_LEDGER = "ledger"
        const val SECTION_NEW_ENTRY = "new_entry"
        const val SECTION_CURRENCIES = "currencies"
        const val SECTION_IMPORT = "import"
    }

    /** 外部要求（小工具點的、語音的），畫面讀了就清掉 */
    data class Request(val section: String?, val entryId: Long?, val localId: String?, val importMode: String?)
    private var request by mutableStateOf<Request?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        Graph.init(this)
        request = parse(intent)
        setContent { Root() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        request = parse(intent)
    }

    override fun onPause() {
        super.onPause()
        CalcWidget.renderAll(this) // 設定改了，小工具跟著更新
    }

    private fun parse(i: Intent?): Request? {
        val s = i?.getStringExtra(EXTRA_SECTION) ?: return null
        return Request(s, i.getLongExtra(EXTRA_ENTRY_ID, -1).takeIf { it > 0 }, i.getStringExtra(EXTRA_LOCAL_ID), i.getStringExtra(EXTRA_IMPORT_MODE))
    }

    @Composable
    private fun Root() {
        var tab by androidx.compose.runtime.remember { mutableStateOf(0) }
        val req = request
        if (req != null) {
            tab = when (req.section) {
                SECTION_LEDGER, SECTION_NEW_ENTRY -> 1
                SECTION_CURRENCIES, SECTION_IMPORT -> 2
                else -> tab
            }
        }
        Column(Modifier.fillMaxSize().background(Palette.bg).statusBarsPadding().navigationBarsPadding()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (tab) {
                    0 -> CalcScreen()
                    1 -> LedgerScreen(req?.takeIf { it.section == SECTION_LEDGER || it.section == SECTION_NEW_ENTRY }) { request = null }
                    else -> SettingsScreen(req?.takeIf { it.section == SECTION_CURRENCIES || it.section == SECTION_IMPORT }) { request = null }
                }
            }
            Row(Modifier.fillMaxWidth().background(Palette.panel).padding(vertical = 6.dp)) {
                listOf("計算", "帳本", "設定").forEachIndexed { i, label ->
                    Box(
                        Modifier.weight(1f).clickable { tab = i; request = null }.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, color = if (tab == i) Palette.accent else Palette.mute, fontSize = 15.sp,
                            fontWeight = if (tab == i) FontWeight.Medium else FontWeight.Normal)
                    }
                }
            }
        }
    }
}
