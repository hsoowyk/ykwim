package com.ykwim.ui.components

import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ykwim.ui.theme.Yk

/** Squishy pill switch (design v2: brand when on, black with a grey ring when off). */
@Composable
fun Toggle(on: Boolean, onChange: (Boolean) -> Unit) {
    val c = Yk.colors
    val t by animateFloatAsState(if (on) 1f else 0f, spring(0.55f, Spring.StiffnessMedium), label = "toggle")
    val track by animateColorAsState(if (on) c.accent else Color.Black, label = "track")
    val knob by animateColorAsState(if (on) Color.White else Color(0xFF777777), label = "knob")
    val ring by animateColorAsState(if (on) c.accent else Color(0xFF555555), label = "ring")
    Box(Modifier.width(52.dp).height(30.dp).clip(CircleShape).background(track).border(1.5.dp, ring, CircleShape).press(scaleTo = 0.9f) { onChange(!on) }) {
        Box(Modifier.padding(3.dp).offset(x = (22 * t).dp).size(24.dp).clip(CircleShape).background(knob))
    }
}

/** A setting row: title, optional subtitle, and a trailing control. */
@Composable
fun SettingRow(title: String, sub: String? = null, onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    val c = Yk.colors
    Row(
        Modifier.fillMaxWidth().let { if (onClick != null) it.press(scaleTo = 0.98f, onClick = onClick) else it }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Txt(title, size = 15.sp, weight = FontWeight.Bold, maxLines = 2)
            if (sub != null) Txt(sub, size = 12.5.sp, weight = FontWeight.Normal, color = c.text.copy(alpha = 0.72f), maxLines = 3)
        }
        trailing()
    }
}

@Composable
fun SwitchRow(title: String, sub: String?, on: Boolean, onChange: (Boolean) -> Unit) =
    SettingRow(title, sub, onClick = { onChange(!on) }) { Toggle(on, onChange) }

/** Smooth slider with a value bubble on the right. */
@Composable
fun SliderRow(title: String, value: Float, range: ClosedFloatingPointRange<Float>, step: Float, label: (Float) -> String, onChange: (Float) -> Unit) {
    val c = Yk.colors
    var w by remember { mutableFloatStateOf(1f) }
    val cb by rememberUpdatedState(onChange)
    fun at(x: Float): Float {
        val raw = range.start + (x / w).coerceIn(0f, 1f) * (range.endInclusive - range.start)
        return (Math.round(raw / step) * step).coerceIn(range.start, range.endInclusive)
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt(title, size = 15.sp, weight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Txt(label(value), size = 13.sp, weight = FontWeight.Medium, color = c.text.copy(alpha = 0.7f))
        }
        Spacer(Modifier.height(8.dp))
        val frac = (value - range.start) / (range.endInclusive - range.start)
        Canvas(
            Modifier.fillMaxWidth().height(28.dp).onSizeChanged { w = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(Unit) { detectTapGestures { cb(at(it.x)) } }
                .pointerInput(Unit) { detectHorizontalDragGestures { ch, _ -> ch.consume(); cb(at(ch.position.x)) } }
        ) {
            val h = 8.dp.toPx(); val y = size.height / 2 - h / 2
            drawRoundRect(c.accent.copy(alpha = 0.3f), Offset(0f, y), Size(size.width, h), CornerRadius(h))
            drawRoundRect(c.accent, Offset(0f, y), Size(size.width * frac, h), CornerRadius(h))
            drawCircle(Color.White, 10.dp.toPx(), Offset(size.width * frac.coerceIn(0.03f, 0.97f), size.height / 2))
        }
    }
}

/** Segmented choice. */
@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = Yk.colors
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            val bg by animateColorAsState(if (on) c.accent else Color.Transparent, label = "seg")
            Box(
                Modifier.weight(1f).height(36.dp).clip(CircleShape).background(bg).press { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) { Txt(o, size = 13.sp, weight = FontWeight.Bold, color = if (on) c.onAccent else c.text.copy(alpha = 0.8f)) }
        }
    }
}

/** Card that groups settings. */
@Composable
fun SettingCard(title: String, content: @Composable () -> Unit) {
    val c = Yk.colors
    // Design v2: a black card per group, heading in the display face.
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.card).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Txt(title.lowercase(), size = 19.sp, weight = FontWeight.Bold, family = com.ykwim.ui.theme.Display, modifier = Modifier.padding(bottom = 2.dp))
        content()
    }
}

/** Nickname shown to people in a Listen Together room. */
@Composable
fun NameField() {
    val c = Yk.colors
    val name = com.ykwim.data.Prefs.nickname.state.collectAsState().value
    Column(Modifier.padding(vertical = 8.dp)) {
        Txt("Your name in rooms", size = 15.sp, weight = FontWeight.ExtraBold)
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surfaceHigh).padding(horizontal = 14.dp, vertical = 12.dp)) {
            if (name.isEmpty()) Txt("someone", size = 15.sp, color = c.muted)
            androidx.compose.foundation.text.BasicTextField(
                name, { com.ykwim.data.Prefs.nickname.set(it.take(24)) }, singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = com.ykwim.ui.theme.Nunito),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(c.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
