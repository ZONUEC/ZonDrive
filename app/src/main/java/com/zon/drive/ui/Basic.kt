package com.zon.drive.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zon.drive.Fmt
import com.zon.drive.Hijri
import com.zon.drive.Now
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun gregorian(millis: Long): String =
    SimpleDateFormat("EEEE d MMMM", Locale("ar", "SA")).format(Date(millis))

fun greeting(minuteOfDay: Int): String = when (minuteOfDay / 60) {
    in 4..11 -> "صباح الخير"
    else -> "مساء الخير"
}

/** الأرقام دايم من اليسار لليمين حتى داخل واجهة عربية. */
@Composable
fun Ltr(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, content = content)

@Composable
fun ZonMark(size: androidx.compose.ui.unit.Dp) {
    val t = LocalZ.current
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        val w = s / 100f
        drawCircle(Color.White.copy(alpha = 0.08f), radius = 46 * w, style = Stroke(1.2f * w))
        drawArc(t.accent, -90f, 90f, false, topLeft = Offset(4 * w, 4 * w), size = Size(92 * w, 92 * w),
            style = Stroke(1.8f * w, cap = StrokeCap.Round))
        val ink = t.ink
        drawLine(ink, Offset(38 * w, 72 * w), Offset(50 * w, 26 * w), 1.5f * w, StrokeCap.Round)
        drawLine(ink, Offset(50 * w, 26 * w), Offset(62 * w, 72 * w), 1.5f * w, StrokeCap.Round)
        for ((a, b) in listOf(58f to 64f, 44f to 50f, 32f to 36f))
            drawLine(t.accent, Offset(50 * w, a * w), Offset(50 * w, b * w), 1.5f * w, StrokeCap.Round)
    }
}

@Composable
fun WelcomeScreen(now: Now) {
    val t = LocalZ.current
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(2500)) }
    Box(Modifier.fillMaxSize().background(t.bg)) {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            ZonMark(150.dp)
            Spacer(Modifier.height(18.dp))
            Ltr { Txt("ZON DRIVE", 15.sp, t.mute, FontWeight.Normal, letterSpacing = 7.sp) }
            Spacer(Modifier.height(30.dp))
            Txt(greeting(now.minuteOfDay), 56.sp, t.ink, FontWeight.ExtraLight)
            Spacer(Modifier.height(30.dp))
            Box(Modifier.width(220.dp).height(2.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.06f))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(progress.value).background(t.accent.copy(alpha = 0.7f)))
            }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 48.dp, vertical = 32.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Txt(gregorian(now.millis), 15.sp, t.mute, FontWeight.Normal)
            Txt(Fmt.short(now.minuteOfDay), 15.sp, t.mute, FontWeight.Normal)
        }
    }
}

@Composable
fun ClockScreen(now: Now, onTap: () -> Unit) {
    val t = LocalZ.current
    Column(
        Modifier.fillMaxSize().background(Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onTap),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Ltr { Txt(Fmt.clock(now.minuteOfDay), 210.sp, t.ink.copy(alpha = 0.82f), FontWeight.ExtraLight, lineHeight = 210.sp) }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Txt(gregorian(now.millis), 20.sp, t.mute)
            Box(Modifier.size(4.dp).clip(CircleShape).background(Color(0xFF3A424A)))
            Txt("${now.next.name} ${Fmt.inTime(now.next.inMinutes)}", 20.sp, t.accent)
        }
        val h = Hijri.text()
        if (h.isNotEmpty()) { Spacer(Modifier.height(6.dp)); Txt(h, 16.sp, t.mute.copy(alpha = 0.8f)) }
    }
}
