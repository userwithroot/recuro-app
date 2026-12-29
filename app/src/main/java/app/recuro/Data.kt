package app.recuro

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.util.AtomicFile
import java.io.InputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import android.graphics.BitmapFactory
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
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
    val remindMin: Int = 600, // время уведомления, минут от полуночи
    val currency: String = "RUB",
    val active: Boolean = true,
    val remindDayBefore: Boolean = false
)

data class Cur(val code: String, val symbol: String, val name: String, val rubRate: Double)

/** rubRate — приблизительный курс, используется только для сортировки «дороже/дешевле». */
val CURRENCIES = listOf(
    Cur("RUB", "₽", "Российский рубль", 1.0),
    Cur("USD", "\$", "Доллар США", 80.0),
    Cur("EUR", "€", "Евро", 92.0),
    Cur("GBP", "£", "Фунт стерлингов", 105.0),
    Cur("KZT", "₸", "Казахстанский тенге", 0.16),
    Cur("UAH", "₴", "Украинская гривна", 1.9),
    Cur("BYN", "Br", "Белорусский рубль", 27.0),
    Cur("TRY", "₺", "Турецкая лира", 2.0),
    Cur("CNY", "¥", "Китайский юань", 11.0),
    Cur("GEL", "₾", "Грузинский лари", 29.0)
)

fun curOf(code: String): Cur = CURRENCIES.firstOrNull { it.code == code } ?: CURRENCIES[0]
fun approxRub(s: Sub): Double = s.amount * curOf(s.currency).rubRate

enum class AlertSound(val code: String, val label: String, val channelId: String) {
    SYSTEM("system", "Системный звук", "subs_system"),
    PAY("pay", "Девушка", "subs_pay"),
    RECURO_SOUND("recuro_sound", "Альтернатива", "subs_recuro_sound");

    companion object {
        fun fromCode(code: String?): AlertSound =
            entries.firstOrNull { it.code == code } ?: SYSTEM
    }
}

enum class SortMode(val code: String, val label: String) {
    SOON("soon", "Ближайшие"),
    LATE("late", "Позже"),
    EXPENSIVE("expensive", "Дороже"),
    CHEAP("cheap", "Дешевле");

    companion object {
        fun fromCode(code: String?): SortMode = entries.firstOrNull { it.code == code } ?: SOON
    }
}

fun occurrence(s: Sub, k: Long): LocalDate {
    val base = LocalDate.ofEpochDay(s.remindDay)
    return if (s.period == "Y") base.plusYears(k) else base.plusMonths(k)
}

/** Ближайшее событие без перебора всех прошедших месяцев/лет.
 *  Сначала рассчитываем дату платежа, затем вычитаем календарный день (не 24 часа). */
fun nextOccurrence(s: Sub, now: ZonedDateTime, daysBefore: Long = 0): ZonedDateTime {
    require(daysBefore in 0L..1L)
    val base = LocalDate.ofEpochDay(s.remindDay)
    // Для раннего напоминания дата платежа может быть в следующем месяце/году.
    val reference = now.toLocalDate().plusDays(daysBefore)
    val delta = if (s.period == "Y") (reference.year.toLong() - base.year)
        else (reference.year.toLong() - base.year) * 12 + reference.monthValue - base.monthValue
    var k = delta.coerceAtLeast(0)
    fun at(index: Long) = occurrence(s, index).minusDays(daysBefore)
        .atTime(s.remindMin / 60, s.remindMin % 60).atZone(now.zone)
    var result = at(k)
    if (!result.isAfter(now)) result = at(++k)
    return result
}

/** Ближайшая дата напоминания, учитывая местный часовой пояс. */
fun nextDate(s: Sub): LocalDate = nextOccurrence(s, java.time.ZonedDateTime.now()).toLocalDate()

object Store {
    private fun dbFile(c: Context) = File(c.filesDir, "subs.json")
    private fun logosDir(c: Context) = File(c.filesDir, "logos").apply { mkdirs() }
    fun logoFile(c: Context, name: String) = File(logosDir(c), name)

    private fun decode(bytes: ByteArray, strict: Boolean = true): List<Sub> {
        val a = JSONArray(bytes.toString(Charsets.UTF_8))
        val ids = mutableSetOf<Int>()
        return (0 until a.length()).map {
            val o = a.getJSONObject(it)
            val sub = Sub(
                o.getInt("id"), o.getString("name"), o.getDouble("amount"),
                o.getLong("day"), o.optString("logo").ifEmpty { null },
                o.optString("period", "M").ifEmpty { "M" },
                o.optInt("min", 600), o.optString("cur", "RUB").ifEmpty { "RUB" },
                o.optBoolean("active", true),
                o.optBoolean("remindDayBefore", false)
            )
            val safeLogo = sub.logo == null || (sub.logo == File(sub.logo).name && sub.logo != "." && sub.logo != "..")
            require(LocalDate.ofEpochDay(sub.remindDay).year in 1..9999)
            if (strict) {
                require(ids.add(sub.id) && sub.amount.isFinite())
                require(sub.remindMin in 0..1439 && safeLogo)
            }
            // Сохраняем совместимость со старыми версиями, в которых были пустые/нулевые записи.
            sub.copy(remindMin = sub.remindMin.coerceIn(0, 1439),
                period = if (sub.period == "Y") "Y" else "M", logo = if (safeLogo) sub.logo else null)
        }
    }

    fun load(c: Context): List<Sub> {
        val f = dbFile(c)
        return try { decode(AtomicFile(f).readFully(), strict = false) } catch (_: Exception) { emptyList() }
    }

    private fun atomicWrite(file: File, bytes: ByteArray) {
        val atomic = AtomicFile(file)
        val stream = atomic.startWrite()
        try { stream.write(bytes); atomic.finishWrite(stream) }
        catch (e: Exception) { atomic.failWrite(stream); throw e }
    }

    fun save(c: Context, list: List<Sub>) {
        val a = JSONArray()
        list.forEach {
            a.put(JSONObject().put("id", it.id).put("name", it.name)
                .put("amount", it.amount).put("day", it.remindDay)
                .put("logo", it.logo ?: "").put("period", it.period).put("min", it.remindMin)
                .put("cur", it.currency).put("active", it.active)
                .put("remindDayBefore", it.remindDayBefore))
        }
        atomicWrite(dbFile(c), a.toString().toByteArray())
    }

    private fun readLimited(input: InputStream, limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            total += n
            if (total > limit) throw IOException("File too large")
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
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

    /** Скачивает изображение по ссылке (только https), уменьшает до ~512px и сохраняет как логотип. */
    fun downloadLogo(c: Context, link: String): String? = try {
        var u = link.trim()
        if (u.startsWith("http://")) u = "https://" + u.removePrefix("http://")
        if (!u.startsWith("https://")) null else {
            val conn = URL(u).openConnection() as HttpURLConnection
            conn.connectTimeout = 10000
            conn.readTimeout = 15000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "Recuro")
            val bytes = try { conn.inputStream.use { readLimited(it, 15_000_000) } } finally { conn.disconnect() }
            if (bytes.isEmpty() || bytes.size > 15_000_000) null else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (bounds.outWidth / sample > 512 || bounds.outHeight / sample > 512) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                if (bmp == null) null else {
                    val name = "logo_${System.currentTimeMillis()}.png"
                    FileOutputStream(logoFile(c, name)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    name
                }
            }
        }
    } catch (e: Exception) { null }

    private val BACKUP_MAGIC = byteArrayOf('R'.code.toByte(), 'C'.code.toByte(), 'R'.code.toByte(), '1'.code.toByte())

    /** Бэкап RCR1 + ZIP с базой, логотипами и настройками. */
    fun export(c: Context, uri: Uri): Boolean {
        val tmp = File(c.cacheDir, "backup_tmp_${System.currentTimeMillis()}.recuro")
        return try {
            FileOutputStream(tmp).use { out ->
                out.write(BACKUP_MAGIC)
                ZipOutputStream(out.buffered()).use { z ->
                    fun entry(name: String, data: ByteArray) {
                        z.putNextEntry(ZipEntry(name)); z.write(data); z.closeEntry()
                    }
                    val subs = dbFile(c).takeIf { it.exists() }?.let { AtomicFile(it).readFully() } ?: "[]".toByteArray()
                    val decoded = decode(subs)
                    entry("subs.json", subs)
                    entry("settings.json", Prefs.toJson(c).toByteArray())
                    // Экспортируем только изображения, используемые подписками.
                    decoded.mapNotNull { it.logo }.distinct().forEach { name ->
                        val f = logoFile(c, name)
                        if (f.isFile) entry("logos/$name", f.readBytes())
                    }
                }
            }
            val dst = runCatching { c.contentResolver.openOutputStream(uri, "rwt") }.getOrNull()
                ?: c.contentResolver.openOutputStream(uri) ?: throw IOException("Can't open backup")
            dst.use { output -> tmp.inputStream().use { it.copyTo(output) }; output.flush() }
            true
        } catch (_: Exception) { false } finally { tmp.delete() }
    }

    /** Читаем и проверяем весь архив до замены существующей базы. Поддерживаем старый ZIP без RCR1. */
    fun restore(c: Context, uri: Uri): Boolean = try {
        val entries = mutableMapOf<String, ByteArray>()
        var total = 0L
        val input = c.contentResolver.openInputStream(uri) ?: throw IOException("Can't open backup")
        input.use { raw ->
            val stream = java.io.PushbackInputStream(raw, 4)
            val header = ByteArray(4)
            var read = 0
            while (read < header.size) {
                val n = stream.read(header, read, header.size - read)
                if (n < 0) break
                read += n
            }
            if (read != 4 || !header.contentEquals(BACKUP_MAGIC)) stream.unread(header, 0, read)
            ZipInputStream(stream).use { z ->
                var e = z.nextEntry
                while (e != null) {
                    val name = e.name
                    if (!e.isDirectory) {
                        val logo = name.removePrefix("logos/")
                        require(name == "subs.json" || name == "settings.json" ||
                            (name.startsWith("logos/") && logo.isNotBlank() && logo == File(logo).name && logo != "." && logo != ".."))
                        require(!entries.containsKey(name) && entries.size < 1000)
                        val data = readLimited(z, 15_000_000)
                        total += data.size
                        require(total <= 64_000_000)
                        entries[name] = data
                    }
                    e = z.nextEntry
                }
            }
        }
        val data = entries["subs.json"] ?: throw IOException("Missing subscriptions")
        decode(data)
        val settings = entries["settings.json"]?.toString(Charsets.UTF_8)
        settings?.let { JSONObject(it) }
        // Восстановление логотипов не изменяет текущую базу до успешной проверки архива.
        entries.filterKeys { it.startsWith("logos/") }.forEach { (name, bytes) ->
            atomicWrite(logoFile(c, name.removePrefix("logos/")), bytes)
        }
        atomicWrite(dbFile(c), data)
        settings?.let { Prefs.fromJson(c, it) }
        true
    } catch (_: Exception) { false }

}

object Prefs {
    private fun p(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)
    fun defaultMin(c: Context) = p(c).getInt("defaultMin", 600).coerceIn(0, 1439)
    fun setDefaultMin(c: Context, v: Int) = p(c).edit().putInt("defaultMin", v).apply()

    fun themeMode(c: Context): ThemeMode =
        ThemeMode.fromCode(p(c).getString("themeMode", ThemeMode.SYSTEM.code))
    fun setThemeMode(c: Context, mode: ThemeMode) =
        p(c).edit().putString("themeMode", mode.code).apply()

    fun sortMode(c: Context): SortMode = SortMode.fromCode(p(c).getString("sortMode", null))
    fun setSortMode(c: Context, m: SortMode) = p(c).edit().putString("sortMode", m.code).apply()

    fun alertSound(c: Context): AlertSound =
        AlertSound.fromCode(p(c).getString("alertSound", AlertSound.SYSTEM.code))
    fun setAlertSound(c: Context, sound: AlertSound) =
        p(c).edit().putString("alertSound", sound.code).apply()

    fun agreementAccepted(c: Context): Boolean = p(c).getBoolean("agreementAccepted", false)
    fun setAgreementAccepted(c: Context, v: Boolean) = p(c).edit().putBoolean("agreementAccepted", v).apply()
    fun permissionAttempts(c: Context): Int = p(c).getInt("permissionAttempts", 0)
    fun setPermissionAttempts(c: Context, attempts: Int) = p(c).edit().putInt("permissionAttempts", attempts).apply()
    fun permissionWarningPending(c: Context): Boolean = p(c).getBoolean("permissionWarningPending", false)
    fun setPermissionWarningPending(c: Context, pending: Boolean) = p(c).edit().putBoolean("permissionWarningPending", pending).apply()


    fun toJson(c: Context) = JSONObject()
        .put("defaultMin", defaultMin(c))
        .put("themeMode", themeMode(c).code)
        .put("sortMode", sortMode(c).code)
        .put("alertSound", alertSound(c).code)
        .toString()

    fun fromJson(c: Context, s: String) {
        try {
            val o = JSONObject(s)
            if (o.has("defaultMin")) setDefaultMin(c, o.optInt("defaultMin", 600).coerceIn(0, 1439))
            if (o.has("themeMode")) setThemeMode(c, ThemeMode.fromCode(o.optString("themeMode")))
            if (o.has("sortMode")) setSortMode(c, SortMode.fromCode(o.optString("sortMode")))
            if (o.has("alertSound")) setAlertSound(c, AlertSound.fromCode(o.optString("alertSound")))
        } catch (e: Exception) { }
    }
}

fun timeText(min: Int) = String.format("%02d:%02d", min / 60, min % 60)

/** Один системный будильник на все подписки: совпадающие платежи не расходуют отдельные квоты Doze. */
object Reminder {
    private const val ACTION = "app.recuro.PAYMENT_REMINDER"
    private const val PREFS = "reminder_schedule"
    private const val GRACE_MS = 48L * 60 * 60 * 1000
    private fun am(c: Context) = c.getSystemService(AlarmManager::class.java)
    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun pending(c: Context): PendingIntent = PendingIntent.getBroadcast(
        c, 0, Intent(c, AlarmReceiver::class.java).setAction(ACTION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    fun exactAllowed(c: Context): Boolean = Build.VERSION.SDK_INT < 31 || am(c).canScheduleExactAlarms()
    private fun signature(s: Sub, zone: ZoneId) = "${s.remindDay}:${s.remindMin}:${s.period}:$zone"

    /** Удаляем ранее созданные индивидуальные alarms при переходе на общий планировщик. */
    private fun cancelLegacy(c: Context, s: Sub) {
        val old = PendingIntent.getBroadcast(c, s.id, Intent(c, AlarmReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
        if (old != null) { am(c).cancel(old); old.cancel() }
    }

    /** При смене часового пояса переносим тот же календарный день, а не мгновение. */
    private fun reproject(ms: Long, s: Sub, oldZone: ZoneId, zone: ZoneId): Long {
        if (ms == 0L || oldZone == zone) return ms
        return Instant.ofEpochMilli(ms).atZone(oldZone).toLocalDate()
            .atTime(s.remindMin / 60, s.remindMin % 60).atZone(zone).toInstant().toEpochMilli()
    }

    /** Независимое состояние для основной даты и раннего напоминания. */
    private fun plan(c: Context, s: Sub, now: ZonedDateTime, previous: JSONObject?, oldZone: ZoneId,
                     early: Boolean, enabled: Boolean): JSONObject {
        val nowMs = now.toInstant().toEpochMilli()
        fun read(key: String) = reproject(previous?.optLong(key, 0) ?: 0, s, oldZone, now.zone)
        val planned = read("at")
        var delivered = read("delivered")
        var missed = read("missed")
        if (!enabled) {
            // Снятие галочки не должно сбрасывать основное напоминание или повторять уже показанное.
            return JSONObject().put("at", 0).put("delivered", delivered).put("missed", 0)
        }
        if (planned > delivered && planned <= nowMs) missed = maxOf(missed, planned)
        if (missed > 0) {
            val expiredEarly = early && Instant.ofEpochMilli(missed).atZone(now.zone).toLocalDate().isBefore(now.toLocalDate())
            // Раннее уведомление не нужно в день платежа (или после него).
            if (expiredEarly || nowMs - missed > GRACE_MS || missed <= delivered) missed = 0
            else if (missed <= nowMs && runCatching { Notifier.showPayment(c, s, early) }.getOrDefault(false)) {
                delivered = missed
                missed = 0
            }
        }
        // При переводе часов назад уже показанное событие не должно повторяться.
        val after = if (delivered > nowMs) Instant.ofEpochMilli(delivered).atZone(now.zone) else now
        val next = nextOccurrence(s, after, if (early) 1L else 0L).toInstant().toEpochMilli()
        return JSONObject().put("at", next).put("delivered", delivered).put("missed", missed)
    }

    /** Восстанавливаем план после запуска, перезагрузки, смены времени и обновления приложения. */
    @Synchronized
    fun reconcile(c: Context, now: ZonedDateTime = ZonedDateTime.now()) {
        val subs = Store.load(c)
        val p = prefs(c)
        val old = try { JSONObject(p.getString("plans", "{}") ?: "{}") } catch (_: Exception) { JSONObject() }
        val plans = JSONObject()
        var earliest = Long.MAX_VALUE
        subs.forEach { s ->
            cancelLegacy(c, s)
            if (!s.active) {
                Notifier.cancelPayment(c, s.id)
                return@forEach
            }
            val sig = signature(s, now.zone)
            val previous = old.optJSONObject(s.id.toString())
            // Формат основной записи прежний: сохраняем план/историю из v43; добавляем вложенный early.
            val oldParts = previous?.optString("signature")?.split(":", limit = 4)
            val sameSchedule = oldParts != null && oldParts.size == 4 && oldParts.take(3).joinToString(":") == "${s.remindDay}:${s.remindMin}:${s.period}"
            val oldZone = if (sameSchedule) runCatching { ZoneId.of(oldParts!![3]) }.getOrNull() else null
            val matching = previous?.takeIf { oldZone != null }
            val payment = plan(c, s, now, matching, oldZone ?: now.zone, early = false, enabled = true)
            val early = plan(c, s, now, matching?.optJSONObject("early"), oldZone ?: now.zone,
                early = true, enabled = s.remindDayBefore)
            if (!s.remindDayBefore) Notifier.cancelEarlyPayment(c, s.id)
            plans.put(s.id.toString(), payment.put("signature", sig).put("early", early))
            earliest = minOf(earliest, payment.getLong("at"))
            if (s.remindDayBefore) earliest = minOf(earliest, early.getLong("at"))
        }
        // Если запись исчезла (например, после восстановления), не оставляем её уведомления.
        val currentIds = subs.mapTo(mutableSetOf()) { it.id.toString() }
        old.keys().forEach { id -> if (id !in currentIds) id.toIntOrNull()?.let { Notifier.cancelPayment(c, it) } }
        // Сохраняем план до установки: запись переживает выгрузку процесса и перезагрузку.
        p.edit().putString("plans", plans.toString()).commit()
        val alarm = pending(c)
        if (earliest == Long.MAX_VALUE) { am(c).cancel(alarm); alarm.cancel(); return }
        try {
            if (exactAllowed(c)) {
                am(c).setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, earliest, alarm)
                return
            }
        } catch (_: SecurityException) { /* Разрешение могло измениться во время планирования. */ }
        am(c).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, earliest, alarm)
    }

    @Synchronized
    fun forget(c: Context, s: Sub) {
        cancelLegacy(c, s)
        val p = prefs(c)
        val old = try { JSONObject(p.getString("plans", "{}") ?: "{}") } catch (_: Exception) { JSONObject() }
        old.remove(s.id.toString())
        p.edit().putString("plans", old.toString()).commit()
        Notifier.cancelPayment(c, s.id)
    }
}
