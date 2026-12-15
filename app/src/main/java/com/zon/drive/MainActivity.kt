package com.zon.drive

import android.Manifest
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.zon.drive.ui.AppsScreen
import com.zon.drive.ui.AzkarScreen
import com.zon.drive.ui.ClockScreen
import com.zon.drive.ui.HomeScreen
import com.zon.drive.ui.LocalZ
import com.zon.drive.ui.ThemesScreen
import com.zon.drive.ui.TravelScreen
import com.zon.drive.ui.WelcomeScreen
import kotlinx.coroutines.delay
import java.util.Calendar

enum class Screen { WELCOME, HOME, CLOCK, TRAVEL, AZKAR, APPS, THEMES }

/** كل اللي تحتاجه الشاشات عن الوقت والصلاة. */
data class Now(
    val millis: Long,
    val minuteOfDay: Int,
    val prayers: List<Prayer>,
    val next: NextPrayer,
    val day: Boolean,
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // المحتوى يبقى فوق شريط التنقل حق الشاشة، عشان ما ينغطى الشريط السفلي
        WindowCompat.setDecorFitsSystemWindows(window, true)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.statusBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        Launch.handle(intent)
        Nav.initVoice(this)
        setContent { ZonApp() }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        Launch.handle(intent)
    }

    override fun onResume() {
        super.onResume()
        Geo.start(this)
        Media.start(this)
    }
}

@Composable
fun ZonApp() {
    val ctx = LocalContext.current
    var themeId by remember { mutableStateOf(Prefs.themeId) }
    var tint by remember { mutableStateOf(Prefs.tintIcons) }
    var screen by rememberSaveable { mutableStateOf(Screen.WELCOME) }
    var lastTouch by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var duckedAt by remember { mutableIntStateOf(-1) }
    val loc by Geo.location.collectAsState()

    // الساعة تتحدث كل ثانية
    LaunchedEffect(Unit) { while (true) { delay(1000); tick = System.currentTimeMillis() } }

    // طلب صلاحية الموقع أول مرة
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { Geo.start(ctx) }
    LaunchedEffect(Unit) {
        if (!Geo.hasPermission(ctx)) perm.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    // تحديث الأماكن اللي على الطريق، وتقدّم الملاحة
    LaunchedEffect(loc) { loc?.let { Nav.onLocation(it); Pois.refreshIfNeeded(it) } }

    // طلبات من برّا: شاشة معيّنة أو ثيم أو وجهة
    val wantScreen by Launch.screen.collectAsState()
    val wantTheme by Launch.theme.collectAsState()
    val wantDest by Launch.dest.collectAsState()
    LaunchedEffect(wantScreen) { wantScreen?.let { screen = it; lastTouch = System.currentTimeMillis(); Launch.screen.value = null } }
    LaunchedEffect(wantTheme) { wantTheme?.let { themeId = it; Prefs.themeId = it; Launch.theme.value = null } }
    LaunchedEffect(wantDest, loc != null) {
        val d = wantDest ?: return@LaunchedEffect
        val here = loc ?: return@LaunchedEffect
        Nav.plan(here, d.first, start = d.second)
        Launch.dest.value = null
    }

    val cal = Calendar.getInstance().apply { timeInMillis = tick }
    val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    val lat = loc?.latitude ?: Prefs.lat
    val lng = loc?.longitude ?: Prefs.lng
    val dayKey = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
    val prayers = remember(dayKey, (lat * 10).toInt(), (lng * 10).toInt()) {
        PrayerCalc.times(cal, lat, lng, Hijri.isRamadan())
    }
    val next = PrayerCalc.next(prayers, minuteOfDay)
    val isDay = minuteOfDay in prayers[1].minutes until prayers[4].minutes
    val now = Now(tick, minuteOfDay, prayers, next, isDay)
    val theme = themeById(themeId).adjusted(isDay)

    // الأذان: نخفض صوت الأغاني دقيقتين
    LaunchedEffect(minuteOfDay) {
        val hit = prayers.firstOrNull { it.isPrayer && it.minutes == minuteOfDay }
        if (hit != null && duckedAt != minuteOfDay) { duckedAt = minuteOfDay; AdhanDuck.duck(ctx) }
    }

    // شاشة الترحيب ثم الرئيسية
    LaunchedEffect(screen) {
        if (screen == Screen.WELCOME) {
            delay(2800)
            if (screen == Screen.WELCOME) screen = if (theme.clockOnly) Screen.CLOCK else Screen.HOME
        }
    }

    // دقيقة بدون لمس في الرئيسية = وضع الساعة
    LaunchedEffect(Unit) {
        while (true) {
            delay(5000)
            // ثيم «الساعة فقط»: ترجع الساعة بعد ١٥ ثانية. باقي الثيمات: بعد دقيقة.
            val idle = if (themeById(themeId).clockOnly) 15_000 else 60_000
            if (screen == Screen.HOME && !Nav.active.value && System.currentTimeMillis() - lastTouch > idle) screen = Screen.CLOCK
        }
    }

    BackHandler(enabled = screen != Screen.HOME && screen != Screen.WELCOME) { screen = Screen.HOME }

    val go: (Screen) -> Unit = { screen = it }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalZ provides theme) {
        Box(
            Modifier.fillMaxSize().background(theme.bg).pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        lastTouch = System.currentTimeMillis()
                    }
                }
            },
        ) {
            Crossfade(targetState = screen, animationSpec = tween(450), label = "screen") { s ->
                when (s) {
                    Screen.WELCOME -> WelcomeScreen(now)
                    Screen.HOME -> HomeScreen(now, loc, go)
                    Screen.CLOCK -> ClockScreen(now) {
                        lastTouch = System.currentTimeMillis()
                        screen = Screen.HOME
                    }
                    Screen.TRAVEL -> TravelScreen(now, loc, go)
                    Screen.AZKAR -> AzkarScreen(go)
                    Screen.APPS -> AppsScreen(tint, go)
                    Screen.THEMES -> ThemesScreen(
                        currentId = themeId,
                        tint = tint,
                        onPick = { themeId = it; Prefs.themeId = it },
                        onTint = { tint = !tint; Prefs.tintIcons = tint },
                        go = go,
                    )
                }
            }
        }
    }
}
