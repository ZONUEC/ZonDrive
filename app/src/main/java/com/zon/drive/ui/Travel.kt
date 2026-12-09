package com.zon.drive.ui

import android.content.Context
import android.content.Intent
import android.location.Location
import android.net.Uri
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.zon.drive.Fmt
import com.zon.drive.Geo
import com.zon.drive.Kind
import com.zon.drive.Now
import com.zon.drive.Poi
import com.zon.drive.Pois
import com.zon.drive.Screen
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.TilesOverlay
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import java.io.File
import kotlin.math.roundToInt

/** يفتح الملاحة للمكان في قوقل ماب أو ويز أو أي تطبيق خرائط موجود. */
fun navigateTo(c: Context, p: Poi) {
    val nav = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=${p.lat},${p.lon}"))
    val geo = Intent(Intent.ACTION_VIEW, Uri.parse("geo:${p.lat},${p.lon}?q=${p.lat},${p.lon}(${Uri.encode(p.name)})"))
    val ok = runCatching { c.startActivity(nav.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    if (!ok) safeStart(c, geo)
}

@Composable
fun TravelScreen(now: Now, loc: Location?, go: (Screen) -> Unit) {
    val t = LocalZ.current
    val ctx = LocalContext.current
    val all by Pois.all.collectAsState()
    val loading by Pois.loading.collectAsState()
    val error by Pois.error.collectAsState()
    var filter by remember { mutableStateOf<Kind?>(null) }
    val ahead = Pois.ahead(loc, all)
    val shown = ahead.filter { filter == null || it.kind == filter }.take(30)

    Row(Modifier.fillMaxSize().background(t.bg)) {
        // اللوحة الجانبية (يمين الشاشة)
        Column(
            Modifier.width(380.dp).fillMaxHeight().padding(start = 24.dp, top = 24.dp, bottom = 24.dp, end = 12.dp)
                .clip(RoundedCornerShape(26.dp)).background(t.surface).border(1.dp, t.line, RoundedCornerShape(26.dp))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Txt("قدّامك على الطريق", 14.sp, t.mute, FontWeight.Normal)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("الكل", filter == null) { filter = null }
                Pill("مساجد", filter == Kind.MOSQUE) { filter = Kind.MOSQUE }
                Pill("محطات", filter == Kind.FUEL) { filter = Kind.FUEL }
                Pill("استراحات", filter == Kind.REST) { filter = Kind.REST }
            }
            PrayerBanner(now, ahead, loc)
            FuelWarning(ahead)
            when {
                loc == null -> Txt("شغّل الموقع عشان نعرض لك اللي قدامك", 16.sp, t.mute, FontWeight.Normal)
                shown.isEmpty() && loading -> Txt("ندور على اللي حولك…", 16.sp, t.mute, FontWeight.Normal)
                shown.isEmpty() && error -> Txt("ما قدرنا نجيب الأماكن. تأكد من الإنترنت.", 16.sp, t.mute, FontWeight.Normal)
                shown.isEmpty() -> Txt("ما فيه شي قريب في هالاتجاه", 16.sp, t.mute, FontWeight.Normal)
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(shown) { p -> PoiRow(p) { navigateTo(ctx, p) } }
                }
            }
        }

        // الخريطة
        Box(Modifier.weight(1f).fillMaxHeight().padding(top = 24.dp, bottom = 24.dp, end = 24.dp, start = 12.dp).clip(RoundedCornerShape(26.dp))) {
            DarkMap(loc, shown)
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp)
                    .clip(RoundedCornerShape(22.dp)).background(t.bg.copy(alpha = 0.92f))
                    .border(1.dp, t.line, RoundedCornerShape(22.dp)).padding(horizontal = 22.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Txt(Fmt.short(now.minuteOfDay), 26.sp)
                    Txt("اضغط على أي مكان عشان تروح له بتطبيق الخرائط", 13.sp, t.mute, FontWeight.Normal)
                }
                Box(
                    Modifier.size(62.dp).clip(CircleShape).border(2.dp, Color.White.copy(alpha = 0.14f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Txt("${Geo.speedKmh()}", 22.sp, t.ink, FontWeight.Normal)
                        Txt("كم/س", 10.sp, t.mute, FontWeight.Normal)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Pill("إنهاء", false) { go(Screen.HOME) }
            }
        }
    }
}

@Composable
private fun PrayerBanner(now: Now, ahead: List<Poi>, loc: Location?) {
    val t = LocalZ.current
    if (now.next.inMinutes > 90) return
    val mosque = ahead.firstOrNull { it.kind == Kind.MOSQUE }
    val speed = Geo.speedKmh()
    val detail = when {
        mosque == null -> "ما لقينا مسجد قريب على طريقك للحين"
        speed >= 15 -> {
            val mins = (mosque.dist / 1000f / speed * 60f).roundToInt()
            "أقرب مسجد على طريقك بعد ${Fmt.km(mosque.dist)}، توصله بعد $mins دقيقة تقريباً"
        }
        else -> "أقرب مسجد حولك على بعد ${Fmt.km(mosque.dist)}"
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0x148FA7C9))
            .border(1.dp, Color(0x388FA7C9), RoundedCornerShape(18.dp)).padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Txt("${now.next.name} ${Fmt.inTime(now.next.inMinutes)}", 17.sp, Color(0xFFC3D1E4), FontWeight.Normal)
        if (loc != null) Txt(detail, 14.sp, Color(0xFF8F9CAD), FontWeight.Normal)
    }
}

@Composable
private fun FuelWarning(ahead: List<Poi>) {
    val t = LocalZ.current
    if (!Geo.moving()) return
    val fuel = ahead.filter { it.kind == Kind.FUEL }
    if (fuel.size > 1) return
    val msg = if (fuel.isEmpty()) "ما فيه محطات قدامك في حدود ٤٠ كم" else "هذي آخر محطة قدامك في حدود ٤٠ كم، عبّ منها"
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(t.accent.copy(alpha = 0.1f))
            .border(1.dp, t.accent.copy(alpha = 0.3f), RoundedCornerShape(18.dp)).padding(horizontal = 18.dp, vertical = 14.dp),
    ) { Txt(msg, 15.sp, t.accent, FontWeight.Normal) }
}

@Composable
private fun PoiRow(p: Poi, onClick: () -> Unit) {
    val t = LocalZ.current
    val icon = when (p.kind) { Kind.MOSQUE -> P.MOSQUE; Kind.FUEL -> P.FUEL; Kind.REST -> P.REST }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.03f))
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ZIcon(icon, t.ink.copy(alpha = 0.7f), 24.dp, 1.5f)
        Column(Modifier.weight(1f)) {
            Txt(p.name, 16.sp, t.ink, FontWeight.Normal, maxLines = 1)
            Txt(p.kind.label, 12.sp, t.mute, FontWeight.Normal)
        }
        Txt(Fmt.km(p.dist), 16.sp, t.accent, FontWeight.Normal)
    }
}

/** خريطة OpenStreetMap بألوان معكوسة عشان تطلع ليلية. */
@Composable
private fun DarkMap(loc: Location?, pois: List<Poi>) {
    val ctx = LocalContext.current
    val map = remember {
        Configuration.getInstance().apply {
            userAgentValue = ctx.packageName
            osmdroidBasePath = File(ctx.filesDir, "osmdroid")
            osmdroidTileCache = File(ctx.cacheDir, "osmdroid-tiles")
        }
        MapView(ctx).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            overlayManager.tilesOverlay.setColorFilter(TilesOverlay.INVERT_COLORS)
            controller.setZoom(13.0)
            controller.setCenter(GeoPoint(loc?.latitude ?: 24.7136, loc?.longitude ?: 46.6753))
            val me = MyLocationNewOverlay(GpsMyLocationProvider(ctx), this)
            me.enableMyLocation()
            me.enableFollowLocation()
            overlays.add(me)
        }
    }
    DisposableEffect(Unit) {
        map.onResume()
        onDispose { map.onPause(); map.onDetach() }
    }
    AndroidView(factory = { map }, modifier = Modifier.fillMaxSize()) { mv ->
        mv.overlays.removeAll { it is Marker }
        pois.take(20).forEach { p ->
            mv.overlays.add(Marker(mv).apply {
                position = GeoPoint(p.lat, p.lon)
                title = p.name
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            })
        }
        mv.invalidate()
    }
}
