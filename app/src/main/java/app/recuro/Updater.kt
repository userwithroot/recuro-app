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
    const val RELEASE_DATE = "декабрь 2026"

    /** Возвращает данные о новой версии или null, если обновлений нет / нет сети. */
    fun check(c: Context): Update? {
        if (REPO.startsWith("OWNER")) return null
        return try {
            val conn = URL("https://api.github.com/repos/$REPO/releases/latest")
                .openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val latest = o.getString("tag_name").trim().removePrefix("v").toLongOrNull()
            val current = PackageInfoCompat.getLongVersionCode(
                c.packageManager.getPackageInfo(c.packageName, 0)
            )
            if (latest == null || latest <= current) null else {
                val assets = o.optJSONArray("assets")
                val url = if (assets != null && assets.length() > 0)
                    assets.getJSONObject(0).getString("browser_download_url")
                else o.getString("html_url")
                Update(latest, url)
            }
        } catch (e: Exception) { null }
    }
}
