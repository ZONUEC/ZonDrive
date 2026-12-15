package com.zon.drive

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.zon.drive.ui.MapUi
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * فتح شاشة معيّنة من برّا (اختصارات، أو للتصوير والعرض):
 *   adb shell am start -n com.zon.drive/.MainActivity --es zon_screen TRAVEL --es zon_search "مطار"
 *   ... --ed zon_dest_lat 24.95 --ed zon_dest_lon 46.70 --es zon_dest_name "المطار" --ez zon_start true
 */
object Launch {
    val screen = MutableStateFlow<Screen?>(null)
    val theme = MutableStateFlow<String?>(null)
    val dest = MutableStateFlow<Pair<Place, Boolean>?>(null)

    fun handle(i: Intent?) {
        i ?: return
        i.getStringExtra("zon_theme")?.let { theme.value = it }
        i.getStringExtra("zon_search")?.let { if (i.getBooleanExtra("zon_search_go", false)) MapUi.runSearch(it) else MapUi.query.value = it }
        if (i.hasExtra("zon_dest_lat")) {
            val p = Place(
                i.getStringExtra("zon_dest_name") ?: "الوجهة", "",
                i.getDoubleExtra("zon_dest_lat", 0.0), i.getDoubleExtra("zon_dest_lon", 0.0),
            )
            dest.value = p to i.getBooleanExtra("zon_start", false)
        }
        i.getStringExtra("zon_screen")?.let { s -> runCatching { Screen.valueOf(s) }.getOrNull()?.let { screen.value = it } }
    }
}

/**
 * أول ما تشتغل الشاشة: نفتح البرنامج.
 * الطريقة الأساسية إنه يكون "الواجهة الرئيسية" (Home)، وهذا احتياط للشاشات اللي تفتح واجهتها الخاصة.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        runCatching {
            c.startActivity(Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
