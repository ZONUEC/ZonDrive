package com.zon.drive.ui

import android.content.Context
import android.content.Intent
import android.location.Location
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zon.drive.Fmt
import com.zon.drive.Geo
import com.zon.drive.Hijri
import com.zon.drive.Kind
import com.zon.drive.Media
import com.zon.drive.Now
import com.zon.drive.Pois
import com.zon.drive.Screen

fun safeStart(c: Context, i: Intent) {
    runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Composable
fun HomeScreen(now: Now, loc: Location?, go: (Screen) -> Unit) {
    val t = LocalZ.current
    val ctx = LocalContext.current
    BoxWithConstraints(Modifier.fillMaxSize().background(t.bg).padding(horizontal = 28.dp, vertical = 22.dp)) {
        val wide = maxWidth > maxHeight
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // الشريط العلوي
            Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically) {
                Txt("${gregorian(now.millis)} · ${Hijri.text()}", 15.sp, t.mute, FontWeight.Normal, Modifier.weight(1f), maxLines = 1)
                val sp = Geo.speedKmh()
                if (sp > 0) Txt("$sp كم/س", 15.sp, t.mute, FontWeight.Normal)
            }
            if (wide) {
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    ClockCard(now, Modifier.weight(1f).fillMaxSize())
                    MediaCard(Modifier.weight(1f).fillMaxSize())
                    RoadCard(now, loc, Modifier.weight(1f).fillMaxSize()) { go(Screen.TRAVEL) }
                }
            } else {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    ClockCard(now, Modifier.fillMaxWidth().height(330.dp))
                    MediaCard(Modifier.fillMaxWidth().height(380.dp))
                    RoadCard(now, loc, Modifier.fillMaxWidth().height(330.dp)) { go(Screen.TRAVEL) }
                }
            }
            Dock(go, ctx)
        }
    }
}

@Composable
private fun ClockCard(now: Now, modifier: Modifier) {
    val t = LocalZ.current
    Panel(modifier, pad = 28.dp) {
        Ltr { Txt(Fmt.clock(now.minuteOfDay), 96.sp, t.ink, FontWeight.ExtraLight, lineHeight = 100.sp, modifier = Modifier.fillMaxWidth()) }
        Txt(Fmt.ampm(now.minuteOfDay), 16.sp, t.mute, FontWeight.Normal)
        Spacer(Modifier.weight(1f))
        Box(Modifier.fillMaxWidth().height(1.dp).background(t.line))
        Spacer(Modifier.height(16.dp))
        Txt("الصلاة الجاية", 14.sp, t.mute, FontWeight.Normal)
        Txt(now.next.name, 34.sp)
        Txt("${Fmt.inTime(now.next.inMinutes)} · ${Fmt.short(now.next.minutes)}", 17.sp, t.accent, FontWeight.Normal)
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            now.prayers.filter { it.isPrayer }.forEach { p ->
                val on = p.name == now.next.name
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Txt(p.name, 12.sp, if (on) t.accent else t.mute, FontWeight.Normal)
                    Ltr { Txt(Fmt.clock(p.minutes), 14.sp, if (on) t.accent else t.ink.copy(alpha = 0.75f), FontWeight.Normal) }
                }
            }
        }
    }
}

@Composable
private fun MediaCard(modifier: Modifier) {
    val t = LocalZ.current
    val ctx = LocalContext.current
    val np by Media.now.collectAsState()
    val access by Media.hasAccess.collectAsState()
    Panel(modifier, pad = 28.dp) {
        Txt("يشتغل الحين", 14.sp, t.mute, FontWeight.Normal)
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF141A22), Color(0xFF0B0F14)))),
            contentAlignment = Alignment.Center,
        ) {
            val art = np?.art
            if (art != null) Image(art.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else ZIcon(P.MUSIC, Color(0xFF3A444E), 60.dp, 1.2f)
        }
        Spacer(Modifier.height(14.dp))
        if (!access) {
            Txt("اسمح للبرنامج يعرض اسم الأغنية أو السورة ويتحكم فيها", 15.sp, t.mute, FontWeight.Normal)
            Spacer(Modifier.height(10.dp))
            Pill("السماح", true) { safeStart(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        } else {
            Txt(np?.title?.ifBlank { null } ?: "ما فيه شي يشتغل", 21.sp, t.ink, FontWeight.Normal, maxLines = 1)
            Txt(np?.artist.orEmpty(), 15.sp, t.mute, FontWeight.Normal, maxLines = 1)
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            RoundBtn(P.NEXT, "التالي") { Media.next(ctx) }
            Spacer(Modifier.padding(horizontal = 12.dp))
            RoundBtn(if (np?.playing == true) P.PAUSE else P.PLAY, "تشغيل أو إيقاف", 66.dp, strong = true) { Media.toggle(ctx) }
            Spacer(Modifier.padding(horizontal = 12.dp))
            RoundBtn(P.PREV, "السابق") { Media.prev(ctx) }
        }
    }
}

@Composable
private fun RoadCard(now: Now, loc: Location?, modifier: Modifier, onOpen: () -> Unit) {
    val t = LocalZ.current
    val all by Pois.all.collectAsState()
    val ahead = Pois.ahead(loc, all)
    Panel(modifier, pad = 28.dp, onClick = onOpen) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Txt("قدّامك على الطريق", 14.sp, t.mute, FontWeight.Normal, Modifier.weight(1f))
            Txt("وضع السفر", 14.sp, t.accent, FontWeight.Normal)
        }
        Spacer(Modifier.weight(1f))
        if (loc == null) {
            Txt("شغّل الموقع عشان نعرض لك المساجد والمحطات اللي قدامك", 16.sp, t.mute, FontWeight.Normal)
        } else {
            val pick = listOfNotNull(
                ahead.firstOrNull { it.kind == Kind.MOSQUE },
                ahead.firstOrNull { it.kind == Kind.FUEL },
                ahead.firstOrNull { it.kind == Kind.REST },
            ).sortedBy { it.dist }
            if (pick.isEmpty()) Txt("ندور على اللي حولك…", 16.sp, t.mute, FontWeight.Normal)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                pick.forEach { p ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(alpha = 0.35f))
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Txt(p.kind.label, 17.sp, t.ink, FontWeight.Normal, Modifier.weight(1f), maxLines = 1)
                        Txt(Fmt.km(p.dist), 17.sp, t.mute, FontWeight.Normal)
                    }
                }
            }
        }
    }
}

private data class DockItem(val label: String, val d: String, val action: () -> Unit)

@Composable
private fun Dock(go: (Screen) -> Unit, ctx: Context) {
    val t = LocalZ.current
    val items = listOf(
        DockItem("الخرائط", P.MAP) { go(Screen.TRAVEL) },
        DockItem("الموسيقى", P.MUSIC) {
            safeStart(ctx, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC))
        },
        DockItem("الأذكار", P.AZKAR) { go(Screen.AZKAR) },
        DockItem("التطبيقات", P.APPS) { go(Screen.APPS) },
        DockItem("الهاتف", P.PHONE) { safeStart(ctx, Intent(Intent.ACTION_DIAL)) },
        DockItem("الثيمات", P.THEME) { go(Screen.THEMES) },
        DockItem("الإعدادات", P.SETTINGS) { safeStart(ctx, Intent(Settings.ACTION_SETTINGS)) },
    )
    Row(Modifier.fillMaxWidth().height(92.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items.forEach { item ->
            Column(
                Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(20.dp))
                    .background(Color.White.copy(alpha = 0.03f))
                    .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(20.dp))
                    .clickable(onClick = item.action),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                ZIcon(item.d, t.ink.copy(alpha = 0.75f), 28.dp, 1.5f)
                Spacer(Modifier.height(8.dp))
                Txt(item.label, 14.sp, t.ink.copy(alpha = 0.75f), FontWeight.Normal, maxLines = 1)
            }
        }
    }
}
