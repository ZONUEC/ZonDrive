package com.zon.drive.ui

import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.zon.drive.Geo
import com.zon.drive.THEMES
import com.zon.drive.Screen
import com.zon.drive.ZTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ───────────── الأذكار والأدعية ─────────────

private data class Zikr(val name: String, val hint: String, val target: Int, val text: String)

private val AZKAR = listOf(
    Zikr("دعاء الركوب", "أول ما تركب", 1,
        "بسمِ الله، الحمدُ لله، سُبحانَ الذي سخَّرَ لنا هذا وما كُنّا له مُقرِنين، وإنّا إلى ربِّنا لَمُنقَلِبون"),
    Zikr("دعاء السفر", "إذا طلعت من المدينة", 1,
        "اللهُ أكبر، اللهُ أكبر، اللهُ أكبر، سُبحانَ الذي سخَّرَ لنا هذا وما كُنّا له مُقرِنين، وإنّا إلى ربِّنا لَمُنقَلِبون، " +
            "اللهمَّ إنّا نسألُك في سفرِنا هذا البِرَّ والتقوى، ومن العملِ ما ترضى، اللهمَّ هوِّن علينا سفرَنا هذا واطوِ عنّا بُعدَه، " +
            "اللهمَّ أنتَ الصاحبُ في السفر، والخليفةُ في الأهل"),
    Zikr("أذكار الصباح", "بعد الفجر", 1,
        "أصبَحْنا وأصبَحَ المُلكُ لله، والحمدُ لله، لا إلهَ إلا اللهُ وحدَه لا شريكَ له، لهُ المُلكُ ولهُ الحمدُ وهو على كلِّ شيءٍ قدير"),
    Zikr("أذكار المساء", "بعد العصر", 1,
        "أمسَيْنا وأمسى المُلكُ لله، والحمدُ لله، لا إلهَ إلا اللهُ وحدَه لا شريكَ له، لهُ المُلكُ ولهُ الحمدُ وهو على كلِّ شيءٍ قدير"),
    Zikr("تسبيح", "١٠٠ مرة", 100, "سُبحانَ اللهِ وبحمدِه"),
    Zikr("استغفار", "١٠٠ مرة", 100, "أستغفرُ اللهَ وأتوبُ إليه"),
)

@Composable
fun AzkarScreen(go: (Screen) -> Unit) {
    val t = LocalZ.current
    var sel by remember { mutableIntStateOf(0) }
    var count by remember { mutableIntStateOf(0) }
    val cur = AZKAR[sel]
    Column(Modifier.fillMaxSize().background(t.bg).padding(horizontal = 48.dp, vertical = 32.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        Header("الأذكار والأدعية", "اختر الذكر، واضغط العدّاد مع كل مرة", { go(Screen.HOME) })
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(Modifier.width(320.dp).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AZKAR.forEachIndexed { i, z ->
                    val on = i == sel
                    Row(
                        Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(18.dp))
                            .background(if (on) t.accent.copy(alpha = 0.1f) else Color.White.copy(alpha = 0.025f))
                            .border(if (on) 1.5.dp else 1.dp, if (on) t.accent.copy(alpha = 0.55f) else t.line, RoundedCornerShape(18.dp))
                            .clickable { sel = i; count = 0 }.padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Txt(z.name, 18.sp, t.ink, FontWeight.Normal, Modifier.weight(1f))
                        Txt(z.hint, 14.sp, t.mute, FontWeight.Normal)
                    }
                }
            }
            Panel(Modifier.weight(1f).fillMaxHeight(), pad = 36.dp) {
                Txt(cur.name, 15.sp, t.accent, FontWeight.Normal)
                Spacer(Modifier.height(16.dp))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    Text(cur.text, color = t.ink, fontSize = 30.sp, lineHeight = 54.sp, fontFamily = FontFamily.Serif)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    Box(
                        Modifier.size(96.dp).clip(CircleShape).background(t.accent.copy(alpha = 0.08f))
                            .border(1.dp, t.accent.copy(alpha = 0.4f), CircleShape).clickable { count++ },
                        contentAlignment = Alignment.Center,
                    ) { Txt("$count", 32.sp) }
                    Column {
                        Txt(if (count >= cur.target) "تمّ، الله يتقبّل" else "من ${cur.target}", 18.sp, t.ink, FontWeight.Normal)
                        Txt("تصفير العدّاد", 14.sp, t.mute, FontWeight.Normal, Modifier.clickable { count = 0 }.padding(vertical = 6.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Text(text: String, color: Color, fontSize: androidx.compose.ui.unit.TextUnit, lineHeight: androidx.compose.ui.unit.TextUnit, fontFamily: FontFamily) =
    androidx.compose.material3.Text(text, color = color, fontSize = fontSize, lineHeight = lineHeight, fontFamily = fontFamily)

// ───────────── التطبيقات ─────────────

private data class AppEntry(val label: String, val pkg: String, val icon: ImageBitmap)

/** تطبيقات الفيديو: ما تفتح والسيارة تمشي. */
private val VIDEO_APPS = setOf(
    "com.google.android.youtube", "com.netflix.mediaclient", "net.mbc.shahid", "com.amazon.avod.thirdpartyclient",
    "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.google.android.apps.youtube.kids",
    "com.osn.go", "com.disney.disneyplus", "com.starzplay.app",
)

/** أيقونات رمادية بلون الثيم: تخلي كل التطبيقات متناسقة مع الواجهة الليلية. */
private fun tintFilter(c: Color): ColorFilter {
    val mx = maxOf(c.red, c.green, c.blue, 0.01f)
    val r = c.red / mx; val g = c.green / mx; val b = c.blue / mx
    val k = 0.9f
    return ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
        r * 0.299f * k, r * 0.587f * k, r * 0.114f * k, 0f, 0f,
        g * 0.299f * k, g * 0.587f * k, g * 0.114f * k, 0f, 0f,
        b * 0.299f * k, b * 0.587f * k, b * 0.114f * k, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )))
}

@Composable
fun AppsScreen(tint: Boolean, go: (Screen) -> Unit) {
    val t = LocalZ.current
    val ctx = LocalContext.current
    var apps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) {
            val pm = ctx.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
                .filter { it.activityInfo.packageName != ctx.packageName }
                .distinctBy { it.activityInfo.packageName }
                .mapNotNull { ri ->
                    runCatching {
                        AppEntry(ri.loadLabel(pm).toString(), ri.activityInfo.packageName,
                            ri.loadIcon(pm).toBitmap(144, 144).asImageBitmap())
                    }.getOrNull()
                }
                .sortedBy { it.label.lowercase() }
        }
    }
    val filter = remember(tint, t.accent) { if (tint) tintFilter(t.accent) else null }
    val shown = apps.filter { query.isBlank() || it.label.contains(query, ignoreCase = true) }

    Column(Modifier.fillMaxSize().background(t.bg).padding(horizontal = 48.dp, vertical = 28.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
        Header("التطبيقات", "تطبيقات الفيديو تشتغل بس والسيارة واقفة", { go(Screen.HOME) }) {
            Row(
                Modifier.width(300.dp).height(54.dp).clip(RoundedCornerShape(999.dp)).background(t.surface)
                    .border(1.dp, t.line, RoundedCornerShape(999.dp)).padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ZIcon(P.SEARCH, t.mute, 18.dp, 1.8f)
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Txt("ابحث عن تطبيق", 15.sp, t.mute, FontWeight.Normal)
                    BasicTextField(
                        query, { query = it }, singleLine = true,
                        textStyle = TextStyle(color = t.ink, fontSize = 15.sp),
                        cursorBrush = SolidColor(t.accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        if (apps.isEmpty()) Txt("نجهز تطبيقاتك…", 16.sp, t.mute, FontWeight.Normal)
        LazyVerticalGrid(GridCells.Adaptive(140.dp), Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(shown, key = { it.pkg }) { a ->
                Column(
                    Modifier.clip(RoundedCornerShape(22.dp)).clickable {
                        if (a.pkg in VIDEO_APPS && Geo.moving()) {
                            Toast.makeText(ctx, "الفيديو يشتغل بس والسيارة واقفة", Toast.LENGTH_SHORT).show()
                        } else {
                            ctx.packageManager.getLaunchIntentForPackage(a.pkg)?.let { safeStart(ctx, it) }
                        }
                    }.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(88.dp).clip(RoundedCornerShape(26.dp)).background(Color.White.copy(alpha = 0.04f))
                            .border(1.dp, t.line, RoundedCornerShape(26.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(a.icon, a.label, Modifier.size(60.dp), colorFilter = filter, alpha = if (tint) 0.92f else 1f)
                    }
                    Spacer(Modifier.height(10.dp))
                    Txt(a.label, 15.sp, t.ink.copy(alpha = 0.8f), FontWeight.Normal, maxLines = 1)
                }
            }
        }
    }
}

// ───────────── الثيمات ─────────────

@Composable
fun ThemesScreen(currentId: String, tint: Boolean, onPick: (String) -> Unit, onTint: () -> Unit, go: (Screen) -> Unit) {
    val t = LocalZ.current
    Column(Modifier.fillMaxSize().background(t.bg).padding(horizontal = 48.dp, vertical = 32.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
        Header("اختر ثيمك", "كلها ليلية وهادية. الوضوح يزيد شوي بالنهار ويخف بعد المغرب تلقائياً.", { go(Screen.HOME) }) {
            SwitchRow("أيقونات بلون الثيم", tint, onTint)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            THEMES.forEach { th -> ThemeCard(th, th.id == currentId, Modifier.weight(1f)) { onPick(th.id) } }
        }
    }
}

@Composable
private fun ThemeCard(th: ZTheme, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val t = LocalZ.current
    Column(
        modifier.clip(RoundedCornerShape(24.dp))
            .background(if (on) Color.White.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.02f))
            .border(if (on) 1.5.dp else 1.dp, if (on) th.accent else t.line, RoundedCornerShape(24.dp))
            .clickable(onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(16.dp)).background(th.bg)
                .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(16.dp)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Ltr { Txt("6:38", 58.sp, th.ink, FontWeight.ExtraLight) }
            Txt("العشاء بعد ٥ د", 13.sp, th.accent, FontWeight.Normal)
            if (!th.clockOnly) {
                Spacer(Modifier.height(24.dp))
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(4) { Box(Modifier.weight(1f).height(26.dp).clip(RoundedCornerShape(8.dp)).background(th.accent.copy(alpha = 0.1f))) }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt(th.name, 20.sp, t.ink, FontWeight.Normal, Modifier.weight(1f))
            Box(Modifier.size(14.dp).clip(CircleShape).background(th.accent))
        }
        Txt(th.desc, 14.sp, t.mute, FontWeight.Normal)
    }
}
