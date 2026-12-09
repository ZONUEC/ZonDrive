package com.zon.drive

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.graphics.Color

/** ثيم ليلي هادي. ما فيه ألوان فاقعة. */
data class ZTheme(
    val id: String,
    val name: String,
    val desc: String,
    val bg: Color,
    val ink: Color,
    val accent: Color,
    val clockOnly: Boolean = false,
    val mute: Color = Color(0xFF7D8790),
) {
    val surface: Color get() = Color.White.copy(alpha = 0.045f)
    val line: Color get() = Color.White.copy(alpha = 0.07f)

    /** بالنهار نرفع الوضوح شوي عشان الشمس، وبالليل نخففه. */
    fun adjusted(day: Boolean): ZTheme =
        if (day) copy(mute = Color(0xFF98A2AB))
        else copy(ink = ink.copy(alpha = 0.84f), mute = Color(0xFF7D8790))
}

val THEMES = listOf(
    ZTheme("riyadh", "ليل الرياض", "كحلي عميق ولمسة زرقاء باردة",
        Color(0xFF070B14), Color(0xFFDBE2EA), Color(0xFF8FA7C9)),
    ZTheme("sand", "رمل", "بني ليلي دافي وذهبي مطفي",
        Color(0xFF0F0C09), Color(0xFFE6DDD0), Color(0xFFC9A86A)),
    ZTheme("black", "أسود فخم", "أسود كامل وفضي هادي",
        Color(0xFF000000), Color(0xFFD0D4D8), Color(0xFFB9BFC6)),
    ZTheme("clock", "الساعة فقط", "شاشة سوداء والساعة في النص",
        Color(0xFF000000), Color(0xFFC9CFD5), Color(0xFF8A949D), clockOnly = true),
)

fun themeById(id: String): ZTheme = THEMES.firstOrNull { it.id == id } ?: THEMES[1]

object Prefs {
    private lateinit var sp: SharedPreferences
    fun init(c: Context) {
        if (!::sp.isInitialized) sp = c.applicationContext.getSharedPreferences("zon", Context.MODE_PRIVATE)
    }

    var themeId: String
        get() = sp.getString("theme", "sand") ?: "sand"
        set(v) = sp.edit().putString("theme", v).apply()

    var tintIcons: Boolean
        get() = sp.getBoolean("tint", true)
        set(v) = sp.edit().putBoolean("tint", v).apply()

    /** آخر موقع معروف. الافتراضي الرياض لين يشتغل الـ GPS. */
    var lat: Double
        get() = sp.getFloat("lat", 24.7136f).toDouble()
        set(v) = sp.edit().putFloat("lat", v.toFloat()).apply()
    var lng: Double
        get() = sp.getFloat("lng", 46.6753f).toDouble()
        set(v) = sp.edit().putFloat("lng", v.toFloat()).apply()
}
