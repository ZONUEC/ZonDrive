package com.zon.drive

import android.content.Context
import android.location.Location
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class LL(val lat: Double, val lon: Double)
data class Place(val name: String, val address: String, val lat: Double, val lon: Double, val dist: Float = -1f)

enum class Turn { STRAIGHT, LEFT, RIGHT, SLIGHT_LEFT, SLIGHT_RIGHT, SHARP_LEFT, SHARP_RIGHT, UTURN, ROUNDABOUT, ARRIVE, DEPART }

data class Step(val text: String, val road: String, val turn: Turn, val at: Double /* المسافة من بداية المسار بالمتر */)

data class Route(
    val points: List<LL>,
    val cum: DoubleArray,
    val steps: List<Step>,
    val distance: Double,
    val duration: Double,
    val dest: Place,
)

data class Progress(
    val step: Step,
    val next: Step?,
    val toStep: Double,
    val remaining: Double,
    val remainingSec: Double,
    val along: Double,
    val arrived: Boolean,
)

private const val UA = "ZONDrive/0.2 (Android car launcher; github.com/ZONUEC/ZonDrive)"

private fun httpGet(url: String): String {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 12000
    c.readTimeout = 20000
    c.setRequestProperty("User-Agent", UA)
    c.setRequestProperty("Accept-Language", "ar,en")
    return try { c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
}

/** البحث عن أي مكان: محلات، أحياء، شوارع، مدن. نجمع نتائج Photon و Nominatim (بيانات OpenStreetMap). */
object Search {
    suspend fun find(q: String, near: Location?): List<Place> = withContext(Dispatchers.IO) {
        val enc = URLEncoder.encode(q.trim(), "UTF-8")
        coroutineScope {
            val photon = async {
                runCatching {
                    val bias = near?.let { "&lat=${it.latitude}&lon=${it.longitude}" }.orEmpty()
                    val js = JSONObject(httpGet("https://photon.komoot.io/api/?q=$enc&limit=10$bias"))
                    val f = js.getJSONArray("features")
                    (0 until f.length()).map { i ->
                        val o = f.getJSONObject(i)
                        val p = o.getJSONObject("properties")
                        val c = o.getJSONObject("geometry").getJSONArray("coordinates")
                        val name = p.optString("name").ifBlank { p.optString("street") }
                        val addr = listOf(p.optString("street"), p.optString("district"), p.optString("city"), p.optString("country"))
                            .filter { it.isNotBlank() && it != name }.distinct().joinToString("، ")
                        Place(name, addr, c.getDouble(1), c.getDouble(0))
                    }.filter { it.name.isNotBlank() }
                }.getOrDefault(emptyList())
            }
            val nomi = async {
                runCatching {
                    val box = near?.let { "&viewbox=${it.longitude - 0.6},${it.latitude + 0.6},${it.longitude + 0.6},${it.latitude - 0.6}" }.orEmpty()
                    val arr = JSONArray(httpGet("https://nominatim.openstreetmap.org/search?format=jsonv2&limit=10&accept-language=ar&q=$enc$box"))
                    (0 until arr.length()).map { i ->
                        val o = arr.getJSONObject(i)
                        val full = o.optString("display_name")
                        val name = o.optString("name").ifBlank { full.substringBefore("،").substringBefore(",") }
                        val addr = full.removePrefix(name).trimStart(',', '،', ' ')
                        Place(name, addr, o.getString("lat").toDouble(), o.getString("lon").toDouble())
                    }
                }.getOrDefault(emptyList())
            }
            val all = photon.await() + nomi.await()
            val res = FloatArray(1)
            val withDist = all.map { p ->
                if (near == null) p else {
                    Location.distanceBetween(near.latitude, near.longitude, p.lat, p.lon, res)
                    p.copy(dist = res[0])
                }
            }
            // نشيل المكرر (نفس الاسم وقريب من بعض)
            val out = ArrayList<Place>()
            for (p in withDist) {
                if (out.none { it.name == p.name && kotlin.math.abs(it.lat - p.lat) < 0.002 && kotlin.math.abs(it.lon - p.lon) < 0.002 }) out.add(p)
            }
            // الأقرب أول، والبعيد جداً (أكثر من ١٥٠ كم) آخر القائمة
            out.sortedWith(compareBy({ it.dist > 150_000f }, { it.dist }))
        }
    }

    suspend fun reverse(lat: Double, lon: Double): String = withContext(Dispatchers.IO) {
        runCatching {
            val o = JSONObject(httpGet("https://nominatim.openstreetmap.org/reverse?format=jsonv2&accept-language=ar&zoom=17&lat=$lat&lon=$lon"))
            o.optString("name").ifBlank { o.optString("display_name").substringBefore("،").substringBefore(",") }
        }.getOrDefault("").ifBlank { "نقطة على الخريطة" }
    }
}

/** التوجيه خطوة بخطوة بالعربي، من خدمة OSRM (بيانات OpenStreetMap). */
object Nav {
    val route = MutableStateFlow<Route?>(null)
    val progress = MutableStateFlow<Progress?>(null)
    val active = MutableStateFlow(false)
    val busy = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)
    val voiceOn = MutableStateFlow(true)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var lastIdx = 0
    private var offCount = 0
    private var lastReroute = 0L
    private val spoken = HashSet<String>()
    private var tts: TextToSpeech? = null
    private var ttsOk = false

    fun initVoice(ctx: Context) {
        if (tts != null) return
        tts = TextToSpeech(ctx.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val r = tts?.setLanguage(Locale("ar", "SA")) ?: TextToSpeech.LANG_NOT_SUPPORTED
                ttsOk = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
            }
        }
    }

    private fun say(text: String) {
        if (!voiceOn.value || !ttsOk) return
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "zon")
    }

    /** يحسب المسار ويعرضه. إذا start = true تبدأ الملاحة على طول. */
    fun plan(from: Location?, dest: Place, start: Boolean = false) {
        val f = from ?: run { error.value = "ننتظر موقعك من الـ GPS…"; return }
        scope.launch {
            busy.value = true
            error.value = null
            val r = withContext(Dispatchers.IO) { runCatching { fetchRoute(LL(f.latitude, f.longitude), dest) } }
            busy.value = false
            r.onSuccess {
                route.value = it
                lastIdx = 0; offCount = 0; spoken.clear()
                progress.value = compute(it, f)
                if (start) begin()
            }.onFailure { error.value = "ما قدرنا نحسب المسار. تأكد من الإنترنت وحاول مرة ثانية." }
        }
    }

    fun begin() {
        val r = route.value ?: return
        active.value = true
        say("يلا نمشي. ${r.steps.getOrNull(1)?.text ?: ""}")
    }

    fun stop() {
        active.value = false
        route.value = null
        progress.value = null
        error.value = null
        tts?.stop()
    }

    fun onLocation(loc: Location) {
        val r = route.value ?: return
        val p = compute(r, loc) ?: return
        progress.value = p
        if (!active.value) return

        // توجيه صوتي قبل المنعطف بـ ٥٠٠ و ١٠٠ متر
        val key = p.step.at.toInt().toString()
        when {
            p.arrived && spoken.add("arrive") -> { say("وصلت وجهتك"); active.value = false }
            p.toStep in 80.0..160.0 && spoken.add("$key-100") -> say(p.step.text)
            p.toStep in 400.0..600.0 && spoken.add("$key-500") -> say("بعد ${Fmt.dist(p.toStep)}، ${p.step.text}")
        }

        // طلعت عن المسار؟ نعيد الحساب
        if (offCount >= 3 && System.currentTimeMillis() - lastReroute > 15_000) {
            lastReroute = System.currentTimeMillis()
            offCount = 0
            say("نعيد حساب المسار")
            plan(loc, r.dest, start = true)
        }
    }

    private fun fetchRoute(from: LL, dest: Place): Route {
        val url = "https://router.project-osrm.org/route/v1/driving/${from.lon},${from.lat};${dest.lon},${dest.lat}" +
            "?overview=full&geometries=geojson&steps=true"
        val js = JSONObject(httpGet(url))
        val rt = js.getJSONArray("routes").getJSONObject(0)
        val coords = rt.getJSONObject("geometry").getJSONArray("coordinates")
        val pts = (0 until coords.length()).map { val c = coords.getJSONArray(it); LL(c.getDouble(1), c.getDouble(0)) }
        val cum = DoubleArray(pts.size)
        for (i in 1 until pts.size) cum[i] = cum[i - 1] + meters(pts[i - 1], pts[i])

        val steps = ArrayList<Step>()
        val raw = rt.getJSONArray("legs").getJSONObject(0).getJSONArray("steps")
        var searchFrom = 0
        for (i in 0 until raw.length()) {
            val s = raw.getJSONObject(i)
            val m = s.getJSONObject("maneuver")
            val loc = m.getJSONArray("location")
            val at = LL(loc.getDouble(1), loc.getDouble(0))
            // نلقى مكان المنعطف على المسار
            var best = searchFrom; var bestD = Double.MAX_VALUE
            for (k in searchFrom until minOf(pts.size, searchFrom + 4000)) {
                val d = meters(pts[k], at)
                if (d < bestD) { bestD = d; best = k }
                if (bestD < 2 && d > 200) break
            }
            searchFrom = best
            val (text, turn) = Arabic.instruction(
                m.optString("type"), m.optString("modifier"), m.optInt("exit", 0),
                s.optString("name"), s.optString("ref"), s.optString("destinations"), s.optString("exits"),
            )
            steps.add(Step(text, listOf(s.optString("name"), s.optString("ref")).firstOrNull { it.isNotBlank() }.orEmpty(), turn, cum[best]))
        }
        return Route(pts, cum, steps, rt.getDouble("distance"), rt.getDouble("duration"), dest)
    }

    private fun compute(r: Route, loc: Location): Progress? {
        if (r.points.size < 2) return null
        val here = LL(loc.latitude, loc.longitude)
        val from = maxOf(0, lastIdx - 5)
        val to = minOf(r.points.size - 1, lastIdx + 80)
        var bestI = from; var bestT = 0.0; var bestD = Double.MAX_VALUE
        for (i in from until to) {
            val (d, t) = segDist(here, r.points[i], r.points[i + 1])
            if (d < bestD) { bestD = d; bestI = i; bestT = t }
        }
        // إذا بعيد عن النافذة نبحث في المسار كله مرة
        if (bestD > 80) {
            for (i in 0 until r.points.size - 1) {
                val (d, t) = segDist(here, r.points[i], r.points[i + 1])
                if (d < bestD) { bestD = d; bestI = i; bestT = t }
            }
        }
        lastIdx = bestI
        offCount = if (bestD > 60) offCount + 1 else 0
        val along = r.cum[bestI] + bestT * (r.cum[bestI + 1] - r.cum[bestI])
        val idx = r.steps.indexOfFirst { it.at > along + 8 }.let { if (it < 0) r.steps.size - 1 else it }
        val step = r.steps[idx]
        val remaining = (r.distance - along).coerceAtLeast(0.0)
        return Progress(
            step = step,
            next = r.steps.getOrNull(idx + 1),
            toStep = (step.at - along).coerceAtLeast(0.0),
            remaining = remaining,
            remainingSec = if (r.distance > 0) r.duration * remaining / r.distance else 0.0,
            along = along,
            arrived = remaining < 30,
        )
    }

    private fun meters(a: LL, b: LL): Double {
        val x = Math.toRadians(b.lon - a.lon) * cos(Math.toRadians((a.lat + b.lat) / 2))
        val y = Math.toRadians(b.lat - a.lat)
        return sqrt(x * x + y * y) * 6_371_000.0
    }

    /** المسافة من نقطة لقطعة خط، ونسبة موقعها على القطعة. */
    private fun segDist(p: LL, a: LL, b: LL): Pair<Double, Double> {
        val k = cos(Math.toRadians(p.lat))
        val ax = a.lon * k; val ay = a.lat; val bx = b.lon * k; val by = b.lat; val px = p.lon * k; val py = p.lat
        val dx = bx - ax; val dy = by - ay
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0.0) 0.0 else (((px - ax) * dx + (py - ay) * dy) / len2).coerceIn(0.0, 1.0)
        val cx = ax + t * dx; val cy = ay + t * dy
        val d = sqrt((px - cx) * (px - cx) + (py - cy) * (py - cy)) * 111_320.0
        return d to t
    }
}

object Arabic {
    private fun ordinal(n: Int) = when (n) {
        1 -> "الأول"; 2 -> "الثاني"; 3 -> "الثالث"; 4 -> "الرابع"; 5 -> "الخامس"; 6 -> "السادس"; else -> "رقم $n"
    }

    private fun turnOf(mod: String) = when (mod) {
        "left" -> Turn.LEFT; "right" -> Turn.RIGHT
        "slight left" -> Turn.SLIGHT_LEFT; "slight right" -> Turn.SLIGHT_RIGHT
        "sharp left" -> Turn.SHARP_LEFT; "sharp right" -> Turn.SHARP_RIGHT
        "uturn" -> Turn.UTURN
        else -> Turn.STRAIGHT
    }

    private fun phrase(t: Turn) = when (t) {
        Turn.LEFT -> "انعطف يسار"; Turn.RIGHT -> "انعطف يمين"
        Turn.SLIGHT_LEFT -> "خذ يسار خفيف"; Turn.SLIGHT_RIGHT -> "خذ يمين خفيف"
        Turn.SHARP_LEFT -> "انعطف يسار حاد"; Turn.SHARP_RIGHT -> "انعطف يمين حاد"
        Turn.UTURN -> "ارجع يوتيرن"
        else -> "كمّل على طول"
    }

    private fun side(t: Turn) = when (t) {
        Turn.LEFT, Turn.SLIGHT_LEFT, Turn.SHARP_LEFT -> "يسار"
        Turn.RIGHT, Turn.SLIGHT_RIGHT, Turn.SHARP_RIGHT -> "يمين"
        else -> "على طول"
    }

    fun instruction(type: String, mod: String, exit: Int, name: String, ref: String, dests: String, exits: String): Pair<String, Turn> {
        val road = listOf(name, ref).firstOrNull { it.isNotBlank() }.orEmpty()
        val onto = if (road.isNotBlank()) " إلى $road" else ""
        val toward = if (dests.isNotBlank()) " باتجاه ${dests.substringBefore(":").trim()}" else ""
        val t = turnOf(mod)
        return when (type) {
            "depart" -> ("انطلق" + if (road.isNotBlank()) " على $road" else "") to Turn.DEPART
            "arrive" -> "وصلت وجهتك" to Turn.ARRIVE
            "roundabout", "rotary", "roundabout turn", "exit roundabout", "exit rotary" ->
                (if (exit > 0) "في الدوّار خذ المخرج ${ordinal(exit)}$onto" else "في الدوّار$onto") to Turn.ROUNDABOUT
            "off ramp" -> {
                val base = if (exits.isNotBlank()) "اطلع من مخرج $exits" else "اطلع من المخرج"
                val s = side(t)
                ("$base على ${if (s == "على طول") "يمينك" else s + "ك"}$toward") to (if (s == "يسار") Turn.SLIGHT_LEFT else Turn.SLIGHT_RIGHT)
            }
            "on ramp" -> ("ادخل ${if (road.isNotBlank()) road else "الطريق"}$toward") to t
            "fork" -> ("عند التفرع خذ ${side(t)}$onto$toward") to t
            "merge" -> ("اندمج$onto") to t
            "end of road" -> ("في نهاية الطريق ${phrase(t)}$onto") to t
            "continue", "new name" ->
                (if (t == Turn.STRAIGHT) "كمّل على ${if (road.isNotBlank()) road else "نفس الطريق"}" else "${phrase(t)}$onto") to t
            else -> "${phrase(t)}$onto" to t
        }
    }
}

fun Fmt.dist(m: Double): String = when {
    m < 50 -> "الحين"
    m < 1000 -> "${((m / 10).roundToInt() * 10)} م"
    m < 10_000 -> String.format(Locale.US, "%.1f كم", m / 1000)
    else -> "${(m / 1000).roundToInt()} كم"
}

fun Fmt.duration(sec: Double): String {
    val m = (sec / 60).roundToInt()
    return if (m < 60) "$m د" else "${m / 60} س ${m % 60} د"
}
