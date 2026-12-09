package com.zon.drive

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

data class Prayer(val name: String, val minutes: Int, val isPrayer: Boolean = true)
data class NextPrayer(val name: String, val minutes: Int, val inMinutes: Int)

/**
 * حساب أوقات الصلاة محلياً بطريقة أم القرى:
 * الفجر 18.5°، والعشاء بعد المغرب بساعة ونص (ساعتين في رمضان)، والعصر على المذهب الجمهور.
 * ما يحتاج إنترنت.
 */
object PrayerCalc {
    private fun dsin(d: Double) = sin(Math.toRadians(d))
    private fun dcos(d: Double) = cos(Math.toRadians(d))
    private fun dtan(d: Double) = tan(Math.toRadians(d))
    private fun darcsin(x: Double) = Math.toDegrees(asin(x))
    private fun darccos(x: Double) = Math.toDegrees(acos(x.coerceIn(-1.0, 1.0)))
    private fun darctan2(y: Double, x: Double) = Math.toDegrees(atan2(y, x))
    private fun darccot(x: Double) = Math.toDegrees(atan(1.0 / x))
    private fun fix(a: Double, b: Double): Double { val r = a - b * floor(a / b); return if (r < 0) r + b else r }
    private fun fixA(a: Double) = fix(a, 360.0)
    private fun fixH(h: Double) = fix(h, 24.0)

    private fun julian(year: Int, month: Int, day: Int): Double {
        var y = year; var m = month
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    fun times(cal: Calendar, lat: Double, lng: Double, ramadan: Boolean): List<Prayer> {
        val tz = TimeZone.getDefault().getOffset(cal.timeInMillis) / 3_600_000.0
        val jDate = julian(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)) - lng / (15 * 24.0)

        fun sunPos(jd: Double): Pair<Double, Double> {
            val d = jd - 2451545.0
            val g = fixA(357.529 + 0.98560028 * d)
            val q = fixA(280.459 + 0.98564736 * d)
            val l = fixA(q + 1.915 * dsin(g) + 0.020 * dsin(2 * g))
            val e = 23.439 - 0.00000036 * d
            val ra = darctan2(dcos(e) * dsin(l), dcos(l)) / 15.0
            val eqt = q / 15.0 - fixH(ra)
            val decl = darcsin(dsin(e) * dsin(l))
            return decl to eqt
        }
        fun midDay(t: Double) = fixH(12 - sunPos(jDate + t).second)
        fun angleTime(angle: Double, t: Double, ccw: Boolean): Double {
            val decl = sunPos(jDate + t).first
            val noon = midDay(t)
            val v = darccos((-dsin(angle) - dsin(decl) * dsin(lat)) / (dcos(decl) * dcos(lat))) / 15.0
            return noon + if (ccw) -v else v
        }
        fun asr(t: Double): Double {
            val decl = sunPos(jDate + t).first
            val angle = -darccot(1 + dtan(abs(lat - decl)))
            return angleTime(angle, t, false)
        }

        val adj = tz - lng / 15.0
        val fajr = angleTime(18.5, 5 / 24.0, true) + adj
        val sunrise = angleTime(0.833, 6 / 24.0, true) + adj
        val dhuhr = midDay(12 / 24.0) + adj
        val asrT = asr(13 / 24.0) + adj
        val maghrib = angleTime(0.833, 18 / 24.0, false) + adj
        val isha = maghrib + if (ramadan) 2.0 else 1.5

        fun m(h: Double) = ((fixH(h) * 60).roundToInt()) % 1440
        return listOf(
            Prayer("الفجر", m(fajr)),
            Prayer("الشروق", m(sunrise), isPrayer = false),
            Prayer("الظهر", m(dhuhr)),
            Prayer("العصر", m(asrT)),
            Prayer("المغرب", m(maghrib)),
            Prayer("العشاء", m(isha)),
        )
    }

    fun next(list: List<Prayer>, nowMin: Int): NextPrayer {
        val p = list.filter { it.isPrayer }
        val n = p.firstOrNull { it.minutes > nowMin }
        return if (n != null) NextPrayer(n.name, n.minutes, n.minutes - nowMin)
        else NextPrayer(p[0].name, p[0].minutes, 1440 - nowMin + p[0].minutes)
    }
}

object Fmt {
    fun clock(min: Int): String {
        val h = (min / 60) % 24
        val h12 = (h % 12).let { if (it == 0) 12 else it }
        return String.format(Locale.US, "%d:%02d", h12, min % 60)
    }
    fun ampm(min: Int) = if ((min / 60) % 24 < 12) "صباحاً" else "مساءً"
    fun short(min: Int) = clock(min) + if ((min / 60) % 24 < 12) " ص" else " م"
    fun inTime(m: Int): String = when {
        m <= 0 -> "حان الوقت"
        m == 1 -> "بعد دقيقة"
        m == 2 -> "بعد دقيقتين"
        m < 11 -> "بعد $m دقايق"
        m < 60 -> "بعد $m دقيقة"
        else -> "بعد ${m / 60} س ${m % 60} د"
    }
    fun km(meters: Float): String =
        if (meters < 1000) "${meters.roundToInt()} م" else String.format(Locale.US, "%.0f كم", meters / 1000f)
}

object Hijri {
    private val months = listOf("محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
        "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة")

    private fun cal(): android.icu.util.IslamicCalendar {
        val c = android.icu.util.IslamicCalendar()
        c.setCalculationType(android.icu.util.IslamicCalendar.CalculationType.ISLAMIC_UMALQURA)
        return c
    }
    fun text(): String = runCatching {
        val c = cal()
        "${c.get(android.icu.util.Calendar.DAY_OF_MONTH)} ${months[c.get(android.icu.util.Calendar.MONTH)]} ${c.get(android.icu.util.Calendar.YEAR)}"
    }.getOrDefault("")
    fun isRamadan(): Boolean = runCatching { cal().get(android.icu.util.Calendar.MONTH) == 8 }.getOrDefault(false)
}
