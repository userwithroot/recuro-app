package app.recuro

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class CoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun monthlyAndYearlyDates() {
        val zone = ZoneId.of("Europe/Moscow")
        val january = Sub(1, "Monthly", 100.0, LocalDate.of(2024, 1, 31).toEpochDay(), null, remindMin = 600)
        assertEquals(LocalDate.of(2024, 2, 29), nextOccurrence(january, ZonedDateTime.of(2024, 2, 1, 8, 0, 0, 0, zone)).toLocalDate())
        assertEquals(LocalDate.of(2024, 3, 31), nextOccurrence(january, ZonedDateTime.of(2024, 2, 29, 10, 0, 0, 0, zone)).toLocalDate())
        val annual = january.copy(period = "Y", remindDay = LocalDate.of(2024, 2, 29).toEpochDay())
        assertEquals(LocalDate.of(2025, 2, 28), nextOccurrence(annual, ZonedDateTime.of(2025, 1, 1, 0, 0, 0, 0, zone)).toLocalDate())
        assertEquals(LocalDate.of(2028, 2, 29), nextOccurrence(annual, ZonedDateTime.of(2028, 1, 1, 0, 0, 0, 0, zone)).toLocalDate())
        val future = january.copy(remindDay = LocalDate.of(2030, 12, 31).toEpochDay())
        assertEquals(LocalDate.of(2030, 12, 31), nextOccurrence(future, ZonedDateTime.of(2028, 1, 1, 0, 0, 0, 0, zone)).toLocalDate())
    }

    @Test fun legacyZipAndDefaultFields() {
        val file = File(context.cacheDir, "legacy.zip")
        val data = """[{"id":99,"name":"Legacy","amount":0.0,"day":${LocalDate.of(2026, 12, 31).toEpochDay()}}]"""
        ZipOutputStream(file.outputStream()).use { z ->
            z.putNextEntry(ZipEntry("subs.json")); z.write(data.toByteArray()); z.closeEntry()
        }
        assertTrue(Store.restore(context, Uri.fromFile(file)))
        val sub = Store.load(context).single()
        assertEquals("Legacy", sub.name)
        assertEquals("RUB", sub.currency)
        assertEquals("M", sub.period)
        assertTrue(sub.active)
        assertEquals(600, sub.remindMin)
        assertEquals(0.0, sub.amount, 0.0)
    }

    @Test fun backupRoundTripAndInvalidArchive() {
        val sample = Sub(10, "Backup", 42.5, LocalDate.of(2026, 12, 31).toEpochDay(), "sample.png", currency = "EUR", active = false)
        Store.logoFile(context, "sample.png").writeBytes(byteArrayOf(1, 2, 3))
        Store.save(context, listOf(sample))
        Prefs.setDefaultMin(context, 720)
        Prefs.setSortMode(context, SortMode.EXPENSIVE)
        val backup = File(context.cacheDir, "roundtrip.recuro")
        assertTrue(Store.export(context, Uri.fromFile(backup)))
        Store.save(context, emptyList())
        Store.logoFile(context, "sample.png").delete()
        Prefs.setDefaultMin(context, 600)
        Prefs.setSortMode(context, SortMode.SOON)
        assertTrue(Store.restore(context, Uri.fromFile(backup)))
        assertEquals(listOf(sample), Store.load(context))
        assertArrayEquals(byteArrayOf(1, 2, 3), Store.logoFile(context, "sample.png").readBytes())
        assertEquals(720, Prefs.defaultMin(context))
        assertEquals(SortMode.EXPENSIVE, Prefs.sortMode(context))
        val broken = File(context.cacheDir, "broken.recuro")
        ZipOutputStream(broken.outputStream()).use { z ->
            z.putNextEntry(ZipEntry("subs.json")); z.write("[]".toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("settings.json")); z.write("invalid JSON".toByteArray()); z.closeEntry()
        }
        assertFalse(Store.restore(context, Uri.fromFile(broken)))
        assertEquals(listOf(sample), Store.load(context))
        assertEquals(720, Prefs.defaultMin(context))
    }
}

@RunWith(AndroidJUnit4::class)
class BackgroundAlarmTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun prepareDozeReminders() {
        val due = ZonedDateTime.now().plusMinutes(2).withSecond(0).withNano(0)
        val a = Sub(271, "recuro-doze-A", 100.0, due.toLocalDate().toEpochDay(), null, remindMin = due.hour * 60 + due.minute)
        val b = a.copy(id = 272, name = "recuro-doze-B")
        val inactive = a.copy(id = 273, name = "recuro-doze-INACTIVE", active = false)
        Prefs.setAlertSound(context, AlertSound.SYSTEM)
        Store.save(context, listOf(a, b, inactive))
        Notifier.ensureChannel(context)
        assertTrue("Exact alarms required for Doze test", Reminder.exactAllowed(context))
        assertTrue("Notifications enabled for Doze test", Notifier.enabled(context))
        Reminder.reconcile(context)
    }
}
