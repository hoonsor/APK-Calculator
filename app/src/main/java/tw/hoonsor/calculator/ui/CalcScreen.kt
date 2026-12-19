package tw.hoonsor.calculator.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tw.hoonsor.calculator.Graph
import tw.hoonsor.calculator.core.CalcEngine
import tw.hoonsor.calculator.ui.theme.Palette

/** 全螢幕計算機：跟小工具共用同一份狀態（記憶值、算式），長按結果複製 */
@Composable
fun CalcScreen() {
    val s = Graph.settings
    var st by remember { mutableStateOf(s.calc) }
    val clip = LocalClipboardManager.current
    fun press(k: String) { st = CalcEngine.press(st, k); s.calc = st }
    Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(
            Modifier.fillMaxWidth().weight(0.32f).background(Palette.card, RoundedCornerShape(20.dp)).border(1.dp, Palette.line, RoundedCornerShape(20.dp))
                .clickable { clip.setText(AnnotatedString(CalcEngine.preview(st))) }.padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(Modifier.fillMaxWidth()) {
                Text(if (st.memory.signum() != 0) "M " + CalcEngine.format(st.memory) else "", color = Palette.amber, fontSize = 14.sp)
                Text(st.expr, color = Palette.mute, fontSize = 20.sp, textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 8.dp))
            }
            Text(CalcEngine.preview(st), color = Palette.ink, fontSize = 52.sp, fontWeight = FontWeight.Light, textAlign = TextAlign.End,
                maxLines = 1, softWrap = false, modifier = Modifier.fillMaxWidth())
            Text("點一下複製結果", color = Palette.mute.copy(alpha = .6f), fontSize = 11.sp, modifier = Modifier.align(Alignment.End))
        }
        Row(Modifier.fillMaxWidth().height(48.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("MC", "M+", "M−", "MR").forEach { k -> Key(k, Modifier.weight(1f), Palette.key.copy(alpha = .5f), Palette.inkSoft, 17) { press(k) } }
        }
        val rows = listOf(listOf("C", "⌫", "%", "÷"), listOf("7", "8", "9", "×"), listOf("4", "5", "6", "−"), listOf("1", "2", "3", "+"), listOf("±", "0", ".", "="))
        Column(Modifier.weight(0.68f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { r ->
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    r.forEach { k ->
                        val (bg, fg, size) = when {
                            k == "=" -> Triple(Palette.eq, Palette.onStrong, 36)
                            k in listOf("+", "−", "×", "÷") -> Triple(Palette.amberBg, Palette.amber, 36)
                            k in listOf("C", "⌫", "%", "±") -> Triple(Palette.key, Palette.accent, 28)
                            else -> Triple(Palette.key, Palette.ink, 33)
                        }
                        Key(k, Modifier.weight(1f).fillMaxHeight(), bg, fg, size) { press(k) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Key(label: String, modifier: Modifier, bg: Color, fg: Color, size: Int, onClick: () -> Unit) {
    Box(
        modifier.fillMaxHeight().background(bg, RoundedCornerShape(16.dp)).border(1.dp, Palette.line, RoundedCornerShape(16.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = fg, fontSize = size.sp) }
}
