package com.zon.drive.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.location.Location
import android.view.MotionEvent
import android.view.animation.LinearInterpolator
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.zon.drive.Fmt
import com.zon.drive.Geo
import com.zon.drive.Kind
import com.zon.drive.Nav
import com.zon.drive.Now
import com.zon.drive.Place
import com.zon.drive.Poi
import com.zon.drive.Pois
import com.zon.drive.R
import com.zon.drive.Route
import com.zon.drive.Screen
import com.zon.drive.Search
import com.zon.drive.Turn
import com.zon.drive.dist
import com.zon.drive.duration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polyline
import java.io.File
import java.util.Calendar
import kotlin.math.roundToInt

/** حالة شاشة الخريطة. */
object MapUi {
    val query = MutableStateFlow("")
    val results = MutableStateFlow<List<Place>>(emptyList())
    val searching = MutableStateFlow(false)
    val searched = MutableStateFlow(false)
    val follow = MutableStateFlow(true)
    val filter = MutableStateFlow<Kind?>(null)

    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main)

    /** يبحث مباشرة (نستخدمها لما يجي طلب بحث من برّا). */
    fun runSearch(q: String) {
        query.value = q
        scope.launch {
            searching.value = true
            results.value = Search.find(q, Geo.location.value)
            searching.value = false
            searched.value = true
        }
    }
}

/**
 * خريطة OpenStreetMap بفلتر ليلي: نعكس الألوان ونرجّع درجاتها (الماء أزرق، الحدائق خضراء)
 * ونخففها شوي. الكتابة تطلع فاتحة على أرض غامقة.
 */
private val NIGHT_FILTER = android.graphics.ColorMatrixColorFilter(floatArrayOf(
    0.3244f, -1.0761f, -0.1084f, 0f, 229.3f,
    -0.3206f, -0.4311f, -0.1084f, 0f, 231.3f,
    -0.3206f, -1.0761f, 0.5366f, 0f, 235.3f,
    0f, 0f, 0f, 1f, 0f,
))

fun turnIcon(t: Turn): String = when (t) {
    Turn.LEFT, Turn.SHARP_LEFT -> "M18 20v-8a3 3 0 0 0-3-3H5M9 5L5 9l4 4"
    Turn.RIGHT, Turn.SHARP_RIGHT -> "M6 20v-8a3 3 0 0 1 3-3h10M15 5l4 4-4 4"
    Turn.SLIGHT_LEFT -> "M16 21v-8L7 5M7 11V5h6"
    Turn.SLIGHT_RIGHT -> "M8 21v-8l9-8M17 11V5h-6"
    Turn.UTURN -> "M8 21V9a4 4 0 0 1 8 0v5M12 11l4 4 4-4"
    Turn.ROUNDABOUT -> "M12 22v-6M12 16a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM15 9l4-5M14 4h5v5"
    Turn.ARRIVE -> "M12 21s-7-6.2-7-11a7 7 0 0 1 14 0c0 4.8-7 11-7 11zM12 12.5a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5z"
    else -> "M12 21V4M6 10l6-6 6 6"
}

@Composable
fun TravelScreen(now: Now, loc: Location?, go: (Screen) -> Unit) {
    val t = LocalZ.current
    val route by Nav.route.collectAsState()
    val active by Nav.active.collectAsState()
    val all by Pois.all.collectAsState()
    val filter by MapUi.filter.collectAsState()
    val follow by MapUi.follow.collectAsState()
    val ahead = Pois.ahead(loc, all)

    Box(Modifier.fillMaxSize().background(t.bg)) {
        DarkMap(
            loc = loc,
            route = route,
            active = active,
            follow = follow,
            pois = if (route == null) ahead.filter { filter == null || it.kind == filter }.take(25) else emptyList(),
        )

        // اللوحة الجانبية (يمين الشاشة)
        Column(
            Modifier.padding(20.dp).width(390.dp).fillMaxHeight()
                .clip(RoundedCornerShape(26.dp)).background(t.bg.copy(alpha = 0.94f))
                .border(1.dp, t.line, RoundedCornerShape(26.dp)).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when {
                active && route != null -> NavPanel(now)
                route != null -> PreviewPanel(route!!, loc)
                else -> BrowsePanel(now, loc, ahead)
            }
        }

        // أزرار وأرقام فوق الخريطة (يسار الشاشة)
        Column(
            Modifier.align(Alignment.BottomEnd).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!follow) {
                Box(
                    Modifier.size(58.dp).clip(CircleShape).background(t.bg.copy(alpha = 0.92f))
                        .border(1.dp, t.line, CircleShape).clickable { MapUi.follow.value = true },
                    contentAlignment = Alignment.Center,
                ) { ZIcon("M12 2v4M12 18v4M2 12h4M18 12h4M12 16a4 4 0 1 0 0-8 4 4 0 0 0 0 8z", t.accent, 26.dp, 1.8f) }
            }
            Box(
                Modifier.size(74.dp).clip(CircleShape).background(t.bg.copy(alpha = 0.92f))
                    .border(2.dp, Color.White.copy(alpha = 0.14f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Txt("${Geo.speedKmh()}", 26.sp, t.ink, FontWeight.Normal)
                    Txt("كم/س", 11.sp, t.mute, FontWeight.Normal)
                }
            }
            if (!active) Pill("الرئيسية", false) { go(Screen.HOME) }
        }
        Txt(
            "© OpenStreetMap", 10.sp, Color.White.copy(alpha = 0.35f), FontWeight.Normal,
            Modifier.align(Alignment.BottomStart).padding(start = 430.dp, bottom = 6.dp),
        )
    }
}

// ───────────── لوحة التصفح والبحث ─────────────

@Composable
private fun ColumnScope.BrowsePanel(now: Now, loc: Location?, ahead: List<Poi>) {
    val t = LocalZ.current
    val query by MapUi.query.collectAsState()
    val results by MapUi.results.collectAsState()
    val searching by MapUi.searching.collectAsState()
    val searched by MapUi.searched.collectAsState()
    val filter by MapUi.filter.collectAsState()
    val error by Nav.error.collectAsState()
    val busy by Nav.busy.collectAsState()
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current

    val doSearch: () -> Unit = {
        if (query.isNotBlank()) {
            focus.clearFocus()
            scope.launch {
                MapUi.searching.value = true
                MapUi.results.value = Search.find(query, loc)
                MapUi.searching.value = false
                MapUi.searched.value = true
            }
        }
    }

    SearchBox(query, onChange = { MapUi.query.value = it; if (it.isEmpty()) { MapUi.results.value = emptyList(); MapUi.searched.value = false } }, onSearch = doSearch)

    if (error != null) Txt(error!!, 14.sp, t.accent, FontWeight.Normal)
    if (busy) Txt("نحسب المسار…", 15.sp, t.mute, FontWeight.Normal)

    when {
        searching -> Txt("ندوّر…", 16.sp, t.mute, FontWeight.Normal)
        searched && results.isEmpty() -> Txt("ما لقينا شي بهالاسم. جرّب كلمة ثانية.", 16.sp, t.mute, FontWeight.Normal)
        results.isNotEmpty() -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt("${results.size} نتيجة", 14.sp, t.mute, FontWeight.Normal, Modifier.weight(1f))
                Txt("مسح", 14.sp, t.accent, FontWeight.Normal,
                    Modifier.clickable { MapUi.query.value = ""; MapUi.results.value = emptyList(); MapUi.searched.value = false }.padding(6.dp))
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(results) { p -> PlaceRow(p) { Nav.plan(Geo.location.value, p) } }
            }
        }
        else -> {
            Txt("قدّامك على الطريق", 14.sp, t.mute, FontWeight.Normal)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("الكل", filter == null) { MapUi.filter.value = null }
                Pill("مساجد", filter == Kind.MOSQUE) { MapUi.filter.value = Kind.MOSQUE }
                Pill("محطات", filter == Kind.FUEL) { MapUi.filter.value = Kind.FUEL }
                Pill("استراحات", filter == Kind.REST) { MapUi.filter.value = Kind.REST }
            }
            PrayerBanner(now, ahead, loc)
            FuelWarning(ahead)
            val shown = ahead.filter { filter == null || it.kind == filter }.take(30)
            when {
                loc == null -> Txt("ننتظر موقعك من الـ GPS…", 16.sp, t.mute, FontWeight.Normal)
                shown.isEmpty() -> Txt("ما فيه شي قريب في هالاتجاه", 16.sp, t.mute, FontWeight.Normal)
                else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(shown) { p -> PoiRow(p) { Nav.plan(Geo.location.value, Place(p.name, p.kind.label, p.lat, p.lon)) } }
                }
            }
            Txt("ضغطة طويلة على الخريطة تحدد أي نقطة كوجهة", 12.sp, t.mute.copy(alpha = 0.8f), FontWeight.Normal)
        }
    }
}

@Composable
private fun SearchBox(query: String, onChange: (String) -> Unit, onSearch: () -> Unit) {
    val t = LocalZ.current
    Row(
        Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(999.dp)).background(t.surface)
            .border(1.dp, t.line, RoundedCornerShape(999.dp)).padding(start = 20.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Txt("وين تبي تروح؟", 17.sp, t.mute, FontWeight.Normal)
            BasicTextField(
                query, onChange, singleLine = true,
                textStyle = TextStyle(color = t.ink, fontSize = 17.sp),
                cursorBrush = SolidColor(t.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Box(
            Modifier.size(46.dp).clip(CircleShape).background(t.accent.copy(alpha = 0.16f)).clickable(onClick = onSearch),
            contentAlignment = Alignment.Center,
        ) { ZIcon(P.SEARCH, t.accent, 20.dp, 1.9f) }
    }
}

@Composable
private fun PlaceRow(p: Place, onClick: () -> Unit) {
    val t = LocalZ.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.03f))
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ZIcon(turnIcon(Turn.ARRIVE), t.ink.copy(alpha = 0.7f), 22.dp, 1.5f)
        Column(Modifier.weight(1f)) {
            Txt(p.name, 16.sp, t.ink, FontWeight.Normal, maxLines = 1)
            if (p.address.isNotBlank()) Txt(p.address, 12.sp, t.mute, FontWeight.Normal, maxLines = 1)
        }
        if (p.dist >= 0) Txt(Fmt.km(p.dist), 15.sp, t.accent, FontWeight.Normal)
    }
}

// ───────────── معاينة المسار ─────────────

@Composable
private fun ColumnScope.PreviewPanel(r: Route, loc: Location?) {
    val t = LocalZ.current
    val busy by Nav.busy.collectAsState()
    val arrive = Calendar.getInstance().apply { add(Calendar.SECOND, r.duration.toInt()) }
    val arriveMin = arrive.get(Calendar.HOUR_OF_DAY) * 60 + arrive.get(Calendar.MINUTE)

    Txt("الوجهة", 14.sp, t.mute, FontWeight.Normal)
    Txt(r.dest.name, 28.sp, t.ink, FontWeight.Normal, maxLines = 2)
    if (r.dest.address.isNotBlank()) Txt(r.dest.address, 14.sp, t.mute, FontWeight.Normal, maxLines = 2)
    Spacer(Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        Stat(Fmt.duration(r.duration), "الوقت")
        Stat(Fmt.dist(r.distance), "المسافة")
        Stat(Fmt.short(arriveMin), "الوصول")
    }
    Spacer(Modifier.weight(1f))
    Txt("${r.steps.size} خطوة في المسار", 14.sp, t.mute, FontWeight.Normal)
    Box(
        Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(999.dp)).background(t.accent)
            .clickable(enabled = !busy) { MapUi.follow.value = true; Nav.begin() },
        contentAlignment = Alignment.Center,
    ) { Txt("ابدأ", 22.sp, t.bg, FontWeight.Medium) }
    Box(
        Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(999.dp)).background(t.surface).clickable { Nav.stop() },
        contentAlignment = Alignment.Center,
    ) { Txt("إلغاء", 17.sp, t.ink, FontWeight.Normal) }
}

@Composable
private fun Stat(value: String, label: String) {
    val t = LocalZ.current
    Column {
        Txt(value, 22.sp, t.ink, FontWeight.Normal)
        Txt(label, 13.sp, t.mute, FontWeight.Normal)
    }
}

// ───────────── أثناء الملاحة ─────────────

@Composable
private fun ColumnScope.NavPanel(now: Now) {
    val t = LocalZ.current
    val p by Nav.progress.collectAsState()
    val voice by Nav.voiceOn.collectAsState()
    val pr = p ?: run { Txt("نجهز المسار…", 16.sp, t.mute, FontWeight.Normal); return }
    val arriveMin = (now.minuteOfDay + (pr.remainingSec / 60).roundToInt()) % 1440

    // المنعطف الجاي
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(t.accent.copy(alpha = 0.12f))
            .border(1.dp, t.accent.copy(alpha = 0.35f), RoundedCornerShape(22.dp)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ZIcon(turnIcon(pr.step.turn), t.accent, 64.dp, 2.2f)
            Txt(if (pr.arrived) "وصلت" else Fmt.dist(pr.toStep), 40.sp, t.ink, FontWeight.Normal)
        }
        Txt(pr.step.text, 21.sp, t.ink, FontWeight.Normal, maxLines = 3, lineHeight = 30.sp)
    }
    pr.next?.let { n ->
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.03f)).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Txt("بعدها", 13.sp, t.mute, FontWeight.Normal)
            ZIcon(turnIcon(n.turn), t.ink.copy(alpha = 0.7f), 24.dp, 1.8f)
            Txt(n.text, 15.sp, t.ink.copy(alpha = 0.85f), FontWeight.Normal, Modifier.weight(1f), maxLines = 1)
        }
    }
    Spacer(Modifier.weight(1f))
    Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        Stat(Fmt.short(arriveMin), "الوصول")
        Stat(Fmt.duration(pr.remainingSec), "باقي")
        Stat(Fmt.dist(pr.remaining), "المسافة")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.weight(1f).height(58.dp).clip(RoundedCornerShape(999.dp)).background(Color(0x33E07A6B)).clickable { Nav.stop() },
            contentAlignment = Alignment.Center,
        ) { Txt("إنهاء الملاحة", 17.sp, Color(0xFFF0B4AA), FontWeight.Normal) }
        Box(
            Modifier.size(58.dp).clip(CircleShape).background(t.surface).clickable { Nav.voiceOn.value = !voice },
            contentAlignment = Alignment.Center,
        ) {
            ZIcon(
                if (voice) "M11 5L6 9H2v6h4l5 4zM15.5 8.5a5 5 0 0 1 0 7M19 5a10 10 0 0 1 0 14" else "M11 5L6 9H2v6h4l5 4zM22 9l-6 6M16 9l6 6",
                if (voice) t.ink else t.mute, 24.dp, 1.7f,
            )
        }
    }
}

// ───────────── التنبيهات ─────────────

@Composable
private fun PrayerBanner(now: Now, ahead: List<Poi>, loc: Location?) {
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
            .border(1.dp, Color(0x388FA7C9), RoundedCornerShape(18.dp)).padding(horizontal = 18.dp, vertical = 12.dp),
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
    val msg = if (fuel.isEmpty()) "ما فيه محطات قدامك في حدود ٣٠ كم" else "هذي آخر محطة قدامك في حدود ٣٠ كم، عبّ منها"
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(t.accent.copy(alpha = 0.1f))
            .border(1.dp, t.accent.copy(alpha = 0.3f), RoundedCornerShape(18.dp)).padding(horizontal = 18.dp, vertical = 12.dp),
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

// ───────────── الخريطة ─────────────

/** السيارة على الخريطة. تتحرك بسلاسة بين قراءات الـ GPS بدل ما تنط. */
private class CarOverlay(ctx: Context) : Overlay() {
    private val bmp: Bitmap = ContextCompat.getDrawable(ctx, R.drawable.car)!!.toBitmap(
        (40 * ctx.resources.displayMetrics.density).toInt(), (64 * ctx.resources.displayMetrics.density).toInt(),
    )
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    var lat = Double.NaN; var lon = Double.NaN; var bearing = 0f
    private var anim: ValueAnimator? = null

    fun moveTo(map: MapView, toLat: Double, toLon: Double, toBearing: Float, follow: Boolean, headingUp: Boolean) {
        if (lat.isNaN()) { lat = toLat; lon = toLon; bearing = toBearing }
        val fLat = lat; val fLon = lon; val fB = bearing
        var dB = (toBearing - fB) % 360f
        if (dB > 180f) dB -= 360f
        if (dB < -180f) dB += 360f
        anim?.cancel()
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 950
            interpolator = LinearInterpolator()
            addUpdateListener { a ->
                val f = a.animatedValue as Float
                lat = fLat + (toLat - fLat) * f
                lon = fLon + (toLon - fLon) * f
                bearing = (fB + dB * f + 360f) % 360f
                if (follow) {
                    map.controller.setCenter(GeoPoint(lat, lon))
                    map.mapOrientation = if (headingUp) -bearing else 0f
                }
                map.invalidate()
            }
            start()
        }
    }

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow || lat.isNaN()) return
        val pt = mapView.projection.toPixels(GeoPoint(lat, lon), null)
        canvas.save()
        canvas.rotate(bearing, pt.x.toFloat(), pt.y.toFloat())
        canvas.drawBitmap(bmp, pt.x - bmp.width / 2f, pt.y - bmp.height / 2f, paint)
        canvas.restore()
    }
}

private fun dot(color: Int, sizePx: Int, ring: Int): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.OVAL
    setColor(color)
    setStroke(ring, 0xFF06080B.toInt())
    setSize(sizePx, sizePx)
}

@SuppressLint("ClickableViewAccessibility")
@Composable
private fun DarkMap(loc: Location?, route: Route?, active: Boolean, follow: Boolean, pois: List<Poi>) {
    val ctx = LocalContext.current
    val t = LocalZ.current
    val scope = rememberCoroutineScope()
    val density = ctx.resources.displayMetrics.density

    val parts = remember {
        Configuration.getInstance().apply {
            userAgentValue = "ZONDrive/0.2 (${ctx.packageName})"
            osmdroidBasePath = File(ctx.filesDir, "osmdroid")
            osmdroidTileCache = File(ctx.cacheDir, "osmdroid-tiles")
        }
        val map = MapView(ctx).apply {
            setTileSource(org.osmdroid.tileprovider.tilesource.TileSourceFactory.MAPNIK)
            overlayManager.tilesOverlay.setColorFilter(NIGHT_FILTER)
            overlayManager.tilesOverlay.loadingBackgroundColor = 0xFF17191C.toInt()
            overlayManager.tilesOverlay.loadingLineColor = 0xFF17191C.toInt()
            setMultiTouchControls(true)
            isTilesScaledToDpi = true
            zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 4.0
            maxZoomLevel = 19.0
            controller.setZoom(15.0)
            controller.setCenter(GeoPoint(loc?.latitude ?: 24.7136, loc?.longitude ?: 46.6753))
            setOnTouchListener { _, ev ->
                if (ev.action == MotionEvent.ACTION_MOVE) MapUi.follow.value = false
                false
            }
        }
        val casing = Polyline(map).apply {
            outlinePaint.color = 0xFF06080B.toInt(); outlinePaint.strokeWidth = 20f * density / 2f
            outlinePaint.strokeCap = Paint.Cap.ROUND; outlinePaint.strokeJoin = Paint.Join.ROUND
            isEnabled = false
        }
        val line = Polyline(map).apply {
            outlinePaint.strokeWidth = 12f * density / 2f
            outlinePaint.strokeCap = Paint.Cap.ROUND; outlinePaint.strokeJoin = Paint.Join.ROUND
            isEnabled = false
        }
        val dest = Marker(map).apply {
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            icon = dot(0xFFE6C88F.toInt(), (26 * density).toInt(), (4 * density).toInt())
            setInfoWindow(null)
            isEnabled = false
        }
        val events = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean = false
            override fun longPressHelper(p: GeoPoint?): Boolean {
                if (p == null || Nav.active.value) return false
                scope.launch {
                    val name = Search.reverse(p.latitude, p.longitude)
                    Nav.plan(Geo.location.value, Place(name, "", p.latitude, p.longitude))
                }
                return true
            }
        })
        val car = CarOverlay(ctx)
        map.overlays.add(events)
        map.overlays.add(casing)
        map.overlays.add(line)
        map.overlays.add(dest)
        map.overlays.add(car)
        MapParts(map, casing, line, dest, car)
    }
    val map = parts.map

    DisposableEffect(Unit) {
        map.onResume()
        onDispose { map.onPause(); map.onDetach() }
    }

    // المسار
    LaunchedEffect(route, t.accent) {
        parts.line.outlinePaint.color = t.accent.toArgb()
        if (route == null) {
            parts.casing.isEnabled = false; parts.line.isEnabled = false; parts.dest.isEnabled = false
        } else {
            val pts = route.points.map { GeoPoint(it.lat, it.lon) }
            parts.casing.setPoints(pts); parts.line.setPoints(pts)
            parts.casing.isEnabled = true; parts.line.isEnabled = true
            parts.dest.position = GeoPoint(route.dest.lat, route.dest.lon); parts.dest.isEnabled = true
            if (!Nav.active.value) {
                MapUi.follow.value = false
                map.mapOrientation = 0f
                map.post { runCatching { map.zoomToBoundingBox(BoundingBox.fromGeoPoints(pts), true, (90 * density).toInt()) } }
            }
        }
        map.invalidate()
    }

    // بداية الملاحة: تقريب ووضع "اتجاهك لفوق"
    LaunchedEffect(active) {
        if (active) { MapUi.follow.value = true; map.controller.animateTo(map.mapCenter, 17.0, 800L) }
        else map.mapOrientation = 0f
    }

    // رجوع للمتابعة
    LaunchedEffect(follow) {
        if (follow && !parts.car.lat.isNaN()) {
            map.controller.animateTo(GeoPoint(parts.car.lat, parts.car.lon))
        }
    }

    // السيارة
    LaunchedEffect(loc) {
        loc ?: return@LaunchedEffect
        parts.car.moveTo(map, loc.latitude, loc.longitude, loc.bearing, follow = MapUi.follow.value, headingUp = Nav.active.value)
    }

    AndroidView(factory = { map }, modifier = Modifier.fillMaxSize()) { mv ->
        // أماكن قدامك كنقاط صغيرة
        mv.overlays.removeAll { it is Marker && it !== parts.dest }
        pois.forEach { p ->
            val c = when (p.kind) { Kind.MOSQUE -> 0xFF8FA7C9; Kind.FUEL -> 0xFFB9BFC6; Kind.REST -> 0xFF6FB8A6 }.toInt()
            mv.overlays.add(mv.overlays.size - 1, Marker(mv).apply {
                position = GeoPoint(p.lat, p.lon)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                icon = dot(c, (14 * density).toInt(), (2 * density).toInt())
                title = p.name
                setOnMarkerClickListener { _, _ -> Nav.plan(Geo.location.value, Place(p.name, p.kind.label, p.lat, p.lon)); true }
            })
        }
        mv.invalidate()
    }
}

private class MapParts(val map: MapView, val casing: Polyline, val line: Polyline, val dest: Marker, val car: CarOverlay)
