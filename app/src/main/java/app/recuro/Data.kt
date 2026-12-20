package app.recuro

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class Sub(
    val id: Int,
    val name: String,
    val amount: Double,
    val remindDay: Long, // LocalDate.toEpochDay()
    val logo: String?    // имя файла в filesDir/logos
)

object Store {
    private fun dbFile(c: Context) = File(c.filesDir, "subs.json")
    private fun logosDir(c: Context) = File(c.filesDir, "logos").apply { mkdirs() }
    fun logoFile(c: Context, name: String) = File(logosDir(c), name)

    fun load(c: Context): List<Sub> {
        val f = dbFile(c)
        if (!f.exists()) return emptyList()
        return try {
            val a = JSONArray(f.readText())
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                Sub(
                    o.getInt("id"), o.getString("name"), o.getDouble("amount"),
                    o.getLong("day"), o.optString("logo").ifEmpty { null }
                )
            }
        } catch (e: Exception) { emptyList() }
    }

    fun save(c: Context, list: List<Sub>) {
        val a = JSONArray()
        list.forEach {
            a.put(
                JSONObject().put("id", it.id).put("name", it.name)
                    .put("amount", it.amount).put("day", it.remindDay)
                    .put("logo", it.logo ?: "")
            )
        }
        dbFile(c).writeText(a.toString())
    }

    /** Копирует картинку из галереи в память приложения (уменьшая до ~512px). */
    fun saveLogo(c: Context, uri: Uri): String? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var s = 1
        while (bounds.outWidth / s > 512 || bounds.outHeight / s > 512) s *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = s }
        val bmp = c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        if (bmp == null) null else {
            val name = "logo_${System.currentTimeMillis()}.png"
            FileOutputStream(logoFile(c, name)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            name
        }
    } catch (e: Exception) { null }

    /** Бэкап: один zip-файл с базой и всеми логотипами. */
    fun export(c: Context, uri: Uri) {
        c.contentResolver.openOutputStream(uri)?.use { out ->
            ZipOutputStream(out).use { z ->
                z.putNextEntry(ZipEntry("subs.json"))
                z.write(dbFile(c).takeIf { it.exists() }?.readBytes() ?: "[]".toByteArray())
                z.closeEntry()
                logosDir(c).listFiles()?.forEach {
                    z.putNextEntry(ZipEntry("logos/${it.name}"))
                    z.write(it.readBytes())
                    z.closeEntry()
                }
            }
        }
    }

    fun restore(c: Context, uri: Uri) {
        c.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { z ->
                var e = z.nextEntry
                while (e != null) {
                    val n = File(e.name).name
                    if (e.name == "subs.json") dbFile(c).writeBytes(z.readBytes())
                    else if (e.name.startsWith("logos/") && n.isNotEmpty()) logoFile(c, n).writeBytes(z.readBytes())
                    e = z.nextEntry
                }
            }
        }
    }
}

object Reminder {
    private fun intent(c: Context, s: Sub) = Intent(c, AlarmReceiver::class.java)
        .putExtra("name", s.name).putExtra("amount", s.amount).putExtra("id", s.id)

    private fun pi(c: Context, s: Sub) = PendingIntent.getBroadcast(
        c, s.id, intent(c, s), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /** Уведомление приходит в 10:00 выбранного дня. */
    fun schedule(c: Context, s: Sub) {
        val t = LocalDate.ofEpochDay(s.remindDay).atTime(10, 0)
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (t <= System.currentTimeMillis()) return
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi(c, s))
    }

    fun cancel(c: Context, s: Sub) {
        (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pi(c, s))
    }
}
