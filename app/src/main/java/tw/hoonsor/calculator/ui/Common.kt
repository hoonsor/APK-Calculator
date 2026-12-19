package tw.hoonsor.calculator.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tw.hoonsor.calculator.ui.theme.Palette

/** 共用元件（docs/DESIGN.md 第 4 節）：卡片、按鈕（一定有邊框）、膠囊、開關、輸入框 */
@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().background(Palette.card, RoundedCornerShape(18.dp)).border(1.dp, Palette.line, RoundedCornerShape(18.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = content,
    )
}

@Composable
fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(title, color = Palette.amber, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp, top = 10.dp))
    Card(content = content)
}

@Composable
fun Body(s: String, color: Color = Palette.ink, size: Int = 14) = Text(s, color = color, fontSize = size.sp, lineHeight = (size * 1.55).sp)

@Composable
fun Btn(text: String, modifier: Modifier = Modifier, primary: Boolean = false, danger: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val line = when { danger -> Palette.danger; primary -> Palette.accent; else -> Palette.mute }
    Box(
        modifier.background(if (primary) Palette.accentBg else Color.Transparent, RoundedCornerShape(12.dp))
            .border(1.dp, line.copy(alpha = if (enabled) .6f else .2f), RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (!enabled) Palette.mute else if (danger) Palette.danger else Palette.ink, fontSize = 13.5.sp) }
}

@Composable
fun Chip(text: String, on: Boolean = false, onColor: Color = Palette.accent, onClick: () -> Unit) {
    Box(
        Modifier.background(if (on) onColor.copy(alpha = .28f) else Color.Transparent, CircleShape)
            .border(1.dp, if (on) onColor.copy(alpha = .7f) else Palette.mute.copy(alpha = .35f), CircleShape)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
    ) { Text(text, color = if (on) Palette.ink else Palette.inkSoft, fontSize = 13.sp) }
}

@Composable
fun ToggleRow(title: String, sub: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Palette.ink, fontSize = 14.sp)
            if (sub != null) Text(sub, color = Palette.mute, fontSize = 12.sp, lineHeight = 17.sp)
        }
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Palette.accentBg, checkedThumbColor = Palette.accent, checkedBorderColor = Palette.accent))
    }
}

@Composable
fun Field(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, number: Boolean = false) {
    Box(
        modifier.fillMaxWidth().border(1.dp, Palette.mute.copy(alpha = .45f), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        if (value.isEmpty()) Text(hint, color = Palette.mute, fontSize = 14.sp)
        BasicTextField(
            value, onChange, singleLine = true, textStyle = TextStyle(color = Palette.ink, fontSize = 15.sp), cursorBrush = SolidColor(Palette.accent),
            keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
