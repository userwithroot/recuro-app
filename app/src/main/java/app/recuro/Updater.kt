package app.recuro

import android.content.Context
import androidx.core.content.pm.PackageInfoCompat
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Update(val version: Long, val url: String)

object Updater {
    /** Репозиторий на GitHub в формате «владелец/имя». */
    const val REPO = "userwithroot/recuro-app"

    /** Возвращает новую версию или null, если её нет. Ошибка сети передаётся вызывающему коду. */
    fun check(c: Context): Update? {
        if (REPO.startsWith("OWNER")) return null
        val conn = URL("https://api.github.com/repos/$REPO/releases/latest")
                .openConnection() as HttpURLConnection
        return try {
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val latest = o.getString("tag_name").trim().removePrefix("v").toLong()
            val current = PackageInfoCompat.getLongVersionCode(
                c.packageManager.getPackageInfo(c.packageName, 0)
            )
            if (latest <= current) null else {
                val assets = o.optJSONArray("assets")
                val apk = (0 until (assets?.length() ?: 0)).map { assets!!.getJSONObject(it) }
                    .firstOrNull { it.optString("name") == "recuro-app.apk" }
                    ?: error("Release APK not found")
                val url = apk.getString("browser_download_url")
                require(url.startsWith("https://github.com/$REPO/releases/download/"))
                Update(latest, url)
            }
        } finally { conn.disconnect() }
    }
}
