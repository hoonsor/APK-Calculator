package tw.hoonsor.calculator.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tw.hoonsor.calculator.Graph
import tw.hoonsor.calculator.ui.theme.Palette
import tw.hoonsor.calculator.widget.CalcWidget

/** 小工具「其他」：打店名的小視窗。確定後設成記帳草稿的店家，回到桌面 */
class InputActivity : ComponentActivity() {
    @OptIn(ExperimentalLayoutApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Graph.init(this)
        val s = Graph.settings
        // 最近打過的店名（不在按鈕裡的），點一下就填入
        val recent = Graph.ledger.cachedRecent().map { it.item }.filter { it !in s.storeButtons }.distinct().take(6)
        setContent {
            val start = s.draftOther
            var v by remember { mutableStateOf(TextFieldValue(start, TextRange(start.length))) }
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            fun done() {
                val name = v.text.trim().take(20)
                s.draftOther = name
                s.draftStore = name
                s.setToast(null)
                CalcWidget.renderAllPartial(this@InputActivity)
                finish()
            }
            Column(
                Modifier.width(320.dp).background(Palette.panel, RoundedCornerShape(20.dp)).border(1.dp, Palette.line, RoundedCornerShape(20.dp)).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("其他店家", color = Palette.amber, fontSize = 14.sp)
                BasicTextField(
                    v, { v = it }, singleLine = true, cursorBrush = SolidColor(Palette.accent),
                    textStyle = TextStyle(color = Palette.ink, fontSize = 20.sp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { done() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).border(1.dp, Palette.accent.copy(alpha = .5f), RoundedCornerShape(12.dp)).padding(12.dp),
                )
                if (recent.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    recent.forEach { r -> Chip(r) { v = TextFieldValue(r, TextRange(r.length)) } }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn("清除") { v = TextFieldValue("") }
                    Btn("取消") { finish() }
                    Btn("確定", primary = true) { done() }
                }
            }
        }
    }
}
