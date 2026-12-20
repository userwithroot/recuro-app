package app.recuro

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.graphics.BitmapFactory
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class Sub(
    val id: Int,
    val name: String,
    val amount: Double,
    val remindDay: Long, // LocalDate.toEpochDay()
    val logo: String?,   // имя файла в filesDir/logos
    val period: String = "M", // M — ежемесячно, Y — ежегодно
    val remindMin: Int = 600  // время уведомления, минут от полуночи
)

fun occurrence(s: Sub, k: Long): LocalDate {
    val base = LocalDate.ofEpochDay(s.remindDay)
    return if (s.period == "Y") base.plusYears(k) else base.plusMonths(k)
}

/** Ближайшая дата напоминания, начиная с сегодняшнего дня. */
fun nextDate(s: Sub): LocalDate {
    val now = LocalDate.now()
    val minuteNow = LocalTime.now().let { it.hour * 60 + it.minute }
    var k = 0L
    while (true) {
        val candidate = occurrence(s, k)
        if (candidate > now || (candidate == now && s.remindMin > minuteNow)) return candidate
        k++
    }
}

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
                    o.getLong("day"), o.optString("logo").ifEmpty { null },
                    o.optString("period", "M").ifEmpty { "M" },
                    o.optInt("min", 600)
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
                    .put("logo", it.logo ?: "").put("period", it.period).put("min", it.remindMin)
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

    private val BACKUP_MAGIC = byteArrayOf('R'.code.toByte(), 'C'.code.toByte(), 'R'.code.toByte(), '1'.code.toByte())

    /** Бэкап в фирменном формате Recuro (.recuro): заголовок RCR1 + ZIP с базой, логотипами и настройками. */
    fun export(c: Context, uri: Uri) {
        c.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(BACKUP_MAGIC)
            ZipOutputStream(out).use { z ->
                z.putNextEntry(ZipEntry("subs.json"))
                z.write(dbFile(c).takeIf { it.exists() }?.readBytes() ?: "[]".toByteArray())
                z.closeEntry()
                z.putNextEntry(ZipEntry("settings.json"))
                z.write(Prefs.toJson(c).toByteArray())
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
            val header = ByteArray(4)
            val read = input.read(header)
            val stream = if (read == 4 && header.contentEquals(BACKUP_MAGIC)) {
                input
            } else {
                java.io.SequenceInputStream(java.io.ByteArrayInputStream(header.copyOf(read.coerceAtLeast(0))), input)
            }
            ZipInputStream(stream).use { z ->
                var e = z.nextEntry
                while (e != null) {
                    val n = File(e.name).name
                    if (e.name == "subs.json") dbFile(c).writeBytes(z.readBytes())
                    else if (e.name == "settings.json") Prefs.fromJson(c, String(z.readBytes()))
                    else if (e.name.startsWith("logos/") && n.isNotEmpty()) logoFile(c, n).writeBytes(z.readBytes())
                    e = z.nextEntry
                }
            }
        }
    }
}

object Prefs {
    private fun p(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)
    fun defaultMin(c: Context) = p(c).getInt("defaultMin", 600)
    fun setDefaultMin(c: Context, v: Int) = p(c).edit().putInt("defaultMin", v).apply()

    fun themeMode(c: Context): ThemeMode =
        ThemeMode.fromCode(p(c).getString("themeMode", ThemeMode.DARK.code))
    fun setThemeMode(c: Context, mode: ThemeMode) =
        p(c).edit().putString("themeMode", mode.code).apply()

    fun agreementAccepted(c: Context): Boolean = p(c).getBoolean("agreementAccepted", false)
    fun setAgreementAccepted(c: Context, v: Boolean) = p(c).edit().putBoolean("agreementAccepted", v).apply()

    fun toJson(c: Context) = JSONObject()
        .put("defaultMin", defaultMin(c))
        .put("themeMode", themeMode(c).code)
        .toString()

    fun fromJson(c: Context, s: String) {
        try {
            val o = JSONObject(s)
            if (o.has("defaultMin")) setDefaultMin(c, o.getInt("defaultMin"))
            if (o.has("themeMode")) setThemeMode(c, ThemeMode.fromCode(o.optString("themeMode")))
        } catch (e: Exception) { }
    }
}

fun timeText(min: Int) = String.format("%02d:%02d", min / 60, min % 60)

object Reminder {
    private fun intent(c: Context, s: Sub) = Intent(c, AlarmReceiver::class.java)
        .putExtra("name", s.name).putExtra("amount", s.amount).putExtra("id", s.id)
        .putExtra("day", s.remindDay).putExtra("period", s.period).putExtra("min", s.remindMin)

    private fun pi(c: Context, s: Sub) = PendingIntent.getBroadcast(
        c, s.id, intent(c, s), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /** Планирует ближайшее уведомление. После срабатывания приёмник планирует следующее. */
    fun schedule(c: Context, s: Sub) {
        val now = System.currentTimeMillis()
        var k = 0L
        var t: Long
        while (true) {
            t = occurrence(s, k).atTime(s.remindMin / 60, s.remindMin % 60)
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            if (t > now) break
            k++
        }
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi(c, s))
        else
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi(c, s))
    }

    fun cancel(c: Context, s: Sub) {
        (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pi(c, s))
    }
}
