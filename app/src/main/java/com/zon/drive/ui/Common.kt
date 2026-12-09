package com.zon.drive.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zon.drive.THEMES
import com.zon.drive.ZTheme

val LocalZ = staticCompositionLocalOf<ZTheme> { THEMES[1] }

/** أيقونات خطية بنفس أسلوب التصميم (viewBox 24). */
object P {
    const val MAP = "M9 4L3 6v14l6-2 6 2 6-2V4l-6 2-6-2zM9 4v14M15 6v14"
    const val MUSIC = "M9 18V5l12-2v13M9 18a3 3 0 1 1-6 0 3 3 0 0 1 6 0zM21 16a3 3 0 1 1-6 0 3 3 0 0 1 6 0z"
    const val AZKAR = "M12 3a9 9 0 1 0 9 9M12 3v4M12 12l4-4M21 3l-5 5"
    const val APPS = "M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h6v6h-6z"
    const val PHONE = "M22 16.9v3a2 2 0 0 1-2.2 2 19.8 19.8 0 0 1-8.6-3.1 19.5 19.5 0 0 1-6-6A19.8 19.8 0 0 1 2.1 4.2 2 2 0 0 1 4.1 2h3a2 2 0 0 1 2 1.7c.1 1 .4 1.9.7 2.8a2 2 0 0 1-.5 2.1L8 9.8a16 16 0 0 0 6 6l1.3-1.3a2 2 0 0 1 2.1-.4c.9.3 1.8.6 2.8.7a2 2 0 0 1 1.7 2z"
    const val THEME = "M12 3a9 9 0 1 0 0 18c1.1 0 2-.9 2-2 0-1.3-1-1.6-1-2.8 0-1.1.9-2.2 2.2-2.2H18a3 3 0 0 0 3-3c0-4.4-4-8-9-8zM7.5 11a1 1 0 1 0 0-2 1 1 0 0 0 0 2zM11 7.5a1 1 0 1 0 0-2 1 1 0 0 0 0 2zM16 8.5a1 1 0 1 0 0-2 1 1 0 0 0 0 2z"
    const val SETTINGS = "M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM4 12h2M18 12h2M12 4v2M12 18v2M6.3 6.3l1.4 1.4M16.3 16.3l1.4 1.4M6.3 17.7l1.4-1.4M16.3 7.7l1.4-1.4"
    const val BACK = "M9 6l6 6-6 6"
    const val SEARCH = "M11 18a7 7 0 1 0 0-14 7 7 0 0 0 0 14zM20 20l-4-4"
    const val PREV = "M19 20L9 12l10-8zM5 19V5"
    const val NEXT = "M5 4l10 8-10 8zM19 5v14"
    const val PLAY = "M8 5l12 7-12 7z"
    const val PAUSE = "M9 5v14M15 5v14"
    const val BOOK = "M4 19.5A2.5 2.5 0 0 1 6.5 17H20V3H6.5A2.5 2.5 0 0 0 4 5.5zM4 19.5A2.5 2.5 0 0 0 6.5 22H20v-5"
    const val MOSQUE = "M12 3c-3 2.5-5 4.3-5 7h10c0-2.7-2-4.5-5-7zM5 21V10h14v11M10 21v-5a2 2 0 0 1 4 0v5M3 21h18"
    const val FUEL = "M4 21V5a2 2 0 0 1 2-2h6a2 2 0 0 1 2 2v16M3 21h12M4 10h10M14 8l3 3v6a1.5 1.5 0 0 0 3 0V8l-3-3"
    const val REST = "M4 11h14a3 3 0 0 1 0 6h-1M4 11v5a4 4 0 0 0 4 4h5a4 4 0 0 0 4-4v-5M8 3v4M12 3v4"
}

@Composable
fun ZIcon(d: String, tint: Color, size: Dp = 28.dp, stroke: Float = 1.6f, fill: Boolean = false) {
    val path = remember(d) { PathParser().parsePathString(d).toPath() }
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension / 24f
        scale(s, s, pivot = Offset.Zero) {
            if (fill) drawPath(path, tint)
            else drawPath(path, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun Txt(
    text: String,
    size: TextUnit,
    color: Color = LocalZ.current.ink,
    weight: FontWeight = FontWeight.Light,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    lineHeight: TextUnit = TextUnit.Unspecified,
) = Text(
    text, modifier, color = color, fontSize = size, fontWeight = weight, maxLines = maxLines,
    overflow = TextOverflow.Ellipsis, letterSpacing = letterSpacing, lineHeight = lineHeight,
)

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    pad: Dp = 26.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val t = LocalZ.current
    val shape = RoundedCornerShape(26.dp)
    var m = modifier.clip(shape).background(t.surface).border(1.dp, t.line, shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(pad), content = content)
}

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    val t = LocalZ.current
    Box(
        Modifier.clip(RoundedCornerShape(999.dp))
            .background(if (selected) t.accent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.045f))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 11.dp),
    ) { Txt(text, 15.sp, if (selected) t.accent else t.ink.copy(alpha = 0.8f), FontWeight.Normal) }
}

@Composable
fun RoundBtn(d: String, label: String, size: Dp = 56.dp, strong: Boolean = false, onClick: () -> Unit) {
    val t = LocalZ.current
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(if (strong) Color.White.copy(alpha = 0.06f) else Color.Transparent)
            .then(if (strong) Modifier.border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape) else Modifier)
            .clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { ZIcon(d, if (strong) t.ink else t.ink.copy(alpha = 0.7f), size * 0.45f, stroke = 1.8f) }
}

@Composable
fun Header(title: String, sub: String?, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    val t = LocalZ.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Box(
            Modifier.size(54.dp).clip(CircleShape).background(t.surface).border(1.dp, t.line, CircleShape)
                .clickable(onClickLabel = "رجوع", onClick = onBack),
            contentAlignment = Alignment.Center,
        ) { ZIcon(P.BACK, t.ink, 22.dp, 1.8f) }
        Column(Modifier.weight(1f)) {
            Txt(title, 32.sp)
            if (sub != null) Txt(sub, 15.sp, t.mute, FontWeight.Normal)
        }
        trailing()
    }
}

@Composable
fun SwitchRow(label: String, on: Boolean, onToggle: () -> Unit) {
    val t = LocalZ.current
    Row(
        Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onToggle).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Txt(label, 15.sp, t.mute, FontWeight.Normal)
        Box(
            Modifier.size(54.dp, 30.dp).clip(RoundedCornerShape(999.dp))
                .background(if (on) t.accent.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.1f)),
            contentAlignment = if (on) Alignment.CenterStart else Alignment.CenterEnd,
        ) {
            Box(Modifier.padding(4.dp).size(22.dp).clip(CircleShape).background(if (on) t.accent else t.mute))
        }
    }
}
