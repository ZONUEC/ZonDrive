package com.zon.drive

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

/** الموقع والسرعة من الـ GPS مباشرة (بدون خدمات قوقل، عشان أغلب شاشات السيارات ما فيها). */
object Geo {
    val location = MutableStateFlow<Location?>(null)
    private var started = false

    fun hasPermission(c: Context) =
        ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private var lastGpsAt = 0L
    private var lastBearing = 0f

    /**
     * ندمج قراءات الـ GPS والشبكة: الـ GPS هو الأساس، وقراءة الشبكة ما نستخدمها إذا عندنا GPS حديث.
     * وإذا الجهاز ما أعطانا اتجاه أو سرعة (بعض الشاشات كذا) نحسبها من آخر نقطتين.
     */
    private fun accept(loc: Location) {
        val now = System.currentTimeMillis()
        val isGps = loc.provider == LocationManager.GPS_PROVIDER
        if (!isGps && now - lastGpsAt < 10_000) return
        if (isGps) lastGpsAt = now
        val prev = location.value
        if (prev != null) {
            val d = prev.distanceTo(loc)
            val dt = (loc.time - prev.time) / 1000f
            // بعض الأجهزة ترسل سرعة صفر وهي تمشي: إذا المسافة تقول غير كذا نعتمد المحسوبة
            if (dt > 0.2f) {
                val v = d / dt
                if (!loc.hasSpeed() || (loc.speed < 0.5f && v > 2f)) loc.speed = v
            }
            // نفس الشي للاتجاه: صفر ثابت وهي تمشي = نحسبه من آخر نقطتين
            if ((!loc.hasBearing() || (loc.bearing == 0f && loc.speed > 2f)) && d >= 3f) loc.bearing = prev.bearingTo(loc).let { if (it < 0) it + 360f else it }
        }
        // واقف: نثبت آخر اتجاه عشان السيارة ما تلف على نفسها
        if (loc.hasSpeed() && loc.speed < 1.2f) loc.bearing = lastBearing
        else if (loc.hasBearing()) lastBearing = loc.bearing
        location.value = loc
        Prefs.lat = loc.latitude
        Prefs.lng = loc.longitude
    }

    private val listener = object : LocationListener {
        override fun onLocationChanged(loc: Location) = accept(loc)
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    @SuppressLint("MissingPermission")
    fun start(c: Context) {
        if (started || !hasPermission(c)) return
        started = true
        val lm = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        // الـ GPS كل ثانية وبدون حد أدنى للمسافة: هذا اللي يخلي مكانك دقيق والسيارة تمشي بسلاسة
        if (lm.allProviders.contains(LocationManager.GPS_PROVIDER)) runCatching {
            lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let { if (location.value == null) location.value = it }
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener, Looper.getMainLooper())
        }
        if (lm.allProviders.contains(LocationManager.NETWORK_PROVIDER)) runCatching {
            lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)?.let { if (location.value == null) location.value = it }
            lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 5000L, 0f, listener, Looper.getMainLooper())
        }
    }

    /** السرعة كم/س */
    fun speedKmh(): Int = location.value?.let { if (it.hasSpeed()) (it.speed * 3.6f).toInt() else 0 } ?: 0
    fun moving(): Boolean = speedKmh() >= 10
}

enum class Kind(val label: String) { MOSQUE("مسجد"), FUEL("محطة وقود"), REST("استراحة") }

data class Poi(
    val kind: Kind,
    val name: String,
    val lat: Double,
    val lon: Double,
    val dist: Float = 0f,
    val bearing: Float = 0f,
)

/**
 * المساجد والمحطات والاستراحات من OpenStreetMap (Overpass).
 * نجيبها كل ما قطعت ٤ كم أو مرت ٣ دقايق، ونعرض اللي قدامك حسب اتجاه السيارة.
 */
object Pois {
    val all = MutableStateFlow<List<Poi>>(emptyList())
    val loading = MutableStateFlow(false)
    val error = MutableStateFlow(false)
    private var lastAt: Location? = null
    private var lastTime = 0L
    private const val RADIUS = 30_000

    suspend fun refreshIfNeeded(loc: Location) {
        val prev = lastAt
        val now = System.currentTimeMillis()
        if (prev != null && loc.distanceTo(prev) < 4000 && now - lastTime < 180_000) return
        if (loading.value) return
        lastAt = loc; lastTime = now
        loading.value = true
        val res = withContext(Dispatchers.IO) { runCatching { fetch(loc.latitude, loc.longitude) } }
        loading.value = false
        res.onSuccess { all.value = it; error.value = false }.onFailure { error.value = true }
    }

    private fun fetch(lat: Double, lon: Double): List<Poi> {
        val a = "(around:$RADIUS,$lat,$lon)"
        val q = """
            [out:json][timeout:25];
            (
              node["amenity"="place_of_worship"]["religion"="muslim"]$a;
              way["amenity"="place_of_worship"]["religion"="muslim"]$a;
              node["amenity"="fuel"]$a;
              way["amenity"="fuel"]$a;
              node["highway"~"rest_area|services"]$a;
              way["highway"~"rest_area|services"]$a;
            );
            out center 300;
        """.trimIndent()
        // أكثر من خادم: إذا واحد مشغول أو بطيء نجرب اللي بعده
        val servers = listOf(
            "https://overpass-api.de/api/interpreter",
            "https://overpass.kumi.systems/api/interpreter",
            "https://overpass.private.coffee/api/interpreter",
        )
        var body: String? = null
        for (server in servers) {
            body = runCatching {
                val conn = URL(server).openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.connectTimeout = 12000
                conn.readTimeout = 25000
                conn.setRequestProperty("User-Agent", "ZONDrive/0.2 (Android car launcher)")
                conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                conn.outputStream.use { it.write(("data=" + URLEncoder.encode(q, "UTF-8")).toByteArray()) }
                val txt = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                if (!txt.trimStart().startsWith("{")) error("not json")
                txt
            }.getOrNull()
            if (body != null) break
        }
        if (body == null) error("overpass unavailable")

        val els = JSONObject(body).getJSONArray("elements")
        val out = ArrayList<Poi>()
        for (i in 0 until els.length()) {
            val e = els.getJSONObject(i)
            val tags = e.optJSONObject("tags") ?: continue
            val plat: Double; val plon: Double
            if (e.has("lat")) { plat = e.getDouble("lat"); plon = e.getDouble("lon") }
            else { val c = e.optJSONObject("center") ?: continue; plat = c.getDouble("lat"); plon = c.getDouble("lon") }
            val kind = when {
                tags.optString("amenity") == "fuel" -> Kind.FUEL
                tags.optString("amenity") == "place_of_worship" -> Kind.MOSQUE
                else -> Kind.REST
            }
            val name = tags.optString("name:ar").ifBlank { tags.optString("name") }.ifBlank { tags.optString("brand") }.ifBlank { kind.label }
            out.add(Poi(kind, name, plat, plon))
        }
        return out
    }

    /** اللي قدامك: إذا السيارة تمشي نعرض اللي في اتجاهها بس، وإذا واقفة نعرض الأقرب حولك. */
    fun ahead(loc: Location?, list: List<Poi>): List<Poi> {
        if (loc == null) return emptyList()
        val res = FloatArray(2)
        val withDist = list.map {
            Location.distanceBetween(loc.latitude, loc.longitude, it.lat, it.lon, res)
            it.copy(dist = res[0], bearing = res[1])
        }
        val moving = loc.hasBearing() && loc.hasSpeed() && loc.speed * 3.6f >= 15f
        val filtered = if (moving) withDist.filter {
            val diff = abs(((it.bearing - loc.bearing + 540f) % 360f) - 180f)
            diff <= 60f || it.dist < 400f
        } else withDist
        return filtered.sortedBy { it.dist }
    }
}
