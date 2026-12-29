package app.recuro

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import org.json.JSONObject
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Duration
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

    @Test fun earlyRemindersUsePaymentDatesAndLocalTime() {
        val zone = ZoneId.of("Europe/Moscow")
        val monthly = Sub(40, "Early", 42.0, LocalDate.of(2024, 1, 31).toEpochDay(), null, remindDayBefore = true)
        val feb = ZonedDateTime.of(2024, 2, 1, 0, 0, 0, 0, zone)
        assertEquals(LocalDate.of(2024, 2, 28), nextOccurrence(monthly, feb, 1).toLocalDate())
        assertEquals(LocalDate.of(2024, 2, 29), nextOccurrence(monthly, feb).toLocalDate())
        assertEquals(LocalDate.of(2024, 3, 30), nextOccurrence(monthly,
            ZonedDateTime.of(2024, 2, 28, 10, 0, 0, 0, zone), 1).toLocalDate())
        val annual = monthly.copy(period = "Y", remindDay = LocalDate.of(2024, 2, 29).toEpochDay())
        val year = ZonedDateTime.of(2025, 1, 1, 0, 0, 0, 0, zone)
        assertEquals(LocalDate.of(2025, 2, 27), nextOccurrence(annual, year, 1).toLocalDate())
        assertEquals(LocalDate.of(2025, 2, 28), nextOccurrence(annual, year).toLocalDate())
        val january = annual.copy(remindDay = LocalDate.of(2025, 1, 1).toEpochDay())
        assertEquals(LocalDate.of(2024, 12, 31), nextOccurrence(january,
            ZonedDateTime.of(2024, 12, 31, 8, 0, 0, 0, zone), 1).toLocalDate())
        val berlin = ZoneId.of("Europe/Berlin")
        for ((day, hours) in listOf(LocalDate.of(2024, 3, 31) to 23L, LocalDate.of(2024, 10, 27) to 25L)) {
            val sub = monthly.copy(remindDay = day.toEpochDay())
            val before = day.minusDays(2).atStartOfDay(berlin)
            val early = nextOccurrence(sub, before, 1)
            val payment = nextOccurrence(sub, before)
            assertEquals(10, early.hour)
            assertEquals(10, payment.hour)
            assertEquals(day.minusDays(1), early.toLocalDate())
            assertEquals(hours, Duration.between(early, payment).toHours())
        }
    }

    @Test fun earlyAndPaymentNotificationsHaveIndependentState() {
        val nm = context.getSystemService(NotificationManager::class.java)
        val prefs = context.getSharedPreferences("reminder_schedule", Context.MODE_PRIVATE)
        val due = LocalDate.now().plusDays(40).atTime(10, 0).atZone(ZoneId.systemDefault())
        val early = due.minusDays(1)
        val sample = Sub(814, "Same subscription reminder", 50.0, due.toLocalDate().toEpochDay(), null,
            remindDayBefore = true)
        fun ms(at: ZonedDateTime) = at.toInstant().toEpochMilli()
        fun plan() = JSONObject(prefs.getString("plans", "{}")!!).getJSONObject(sample.id.toString())
        fun waitFor(predicate: () -> Boolean) {
            val deadline = SystemClock.elapsedRealtime() + 3000
            while (!predicate() && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(50)
            assertTrue("Notification state did not settle", predicate())
        }
        fun title(tag: String) = nm.activeNotifications.firstOrNull { it.id == sample.id && it.tag == tag }
            ?.notification?.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        Prefs.setAlertSound(context, AlertSound.SYSTEM)
        assertTrue(Notifier.enabled(context))
        Notifier.cancelPayment(context, sample.id)
        // Same legacy plan shape as v43: enabling the checkbox must preserve payment date.
        val oldPlan = JSONObject().put("signature", "${sample.remindDay}:${sample.remindMin}:${sample.period}:${due.zone}")
            .put("at", ms(due)).put("delivered", 0).put("missed", 0)
        prefs.edit().putString("plans", JSONObject().put(sample.id.toString(), oldPlan).toString()).commit()
        try {
            Store.save(context, listOf(sample))
            Reminder.reconcile(context, early.minusMinutes(1))
            assertEquals(ms(due), plan().getLong("at"))
            assertEquals(ms(early), plan().getJSONObject("early").getLong("at"))
            Reminder.reconcile(context, early)
            waitFor { title("payment_early") == "Завтра оплата подписки" }
            assertNull(title("payment"))
            assertEquals(ms(early), plan().getJSONObject("early").getLong("delivered"))
            assertEquals(0L, plan().getLong("delivered"))
            Notifier.cancelEarlyPayment(context, sample.id)
            waitFor { title("payment_early") == null }
            // Toggle off/on should not lose main plan or repost early event.
            Store.save(context, listOf(sample.copy(remindDayBefore = false)))
            Reminder.reconcile(context, early.plusMinutes(1))
            assertEquals(ms(due), plan().getLong("at"))
            assertEquals(0L, plan().getJSONObject("early").getLong("at"))
            Store.save(context, listOf(sample))
            Reminder.reconcile(context, early.plusMinutes(2))
            assertEquals(ms(early), plan().getJSONObject("early").getLong("delivered"))
            assertEquals(ms(due), plan().getLong("at"))
            assertNull(title("payment_early"))
            Reminder.reconcile(context, due)
            waitFor { title("payment") == "Оплатите подписку" }
            assertEquals(ms(due), plan().getLong("delivered"))
            assertEquals(ms(early), plan().getJSONObject("early").getLong("delivered"))
            // Roll clocks back and forward. Delivered dates do not reappear.
            Notifier.cancelPayment(context, sample.id)
            waitFor { title("payment") == null }
            Reminder.reconcile(context, early.minusMinutes(5))
            Reminder.reconcile(context, due.plusMinutes(5))
            assertEquals(ms(due), plan().getLong("delivered"))
            assertNull(title("payment"))
            assertNull(title("payment_early"))
            // Time-zone change preserves delivered calendar days, even if the new local time is earlier.
            val anotherZone = if (due.zone == ZoneId.of("Europe/Moscow")) ZoneId.of("Europe/Berlin") else ZoneId.of("Europe/Moscow")
            val localDue = due.withZoneSameLocal(anotherZone)
            Reminder.reconcile(context, localDue.minusMinutes(1))
            assertEquals(ms(localDue), plan().getLong("delivered"))
            Reminder.reconcile(context, localDue.plusMinutes(1))
            assertEquals(ms(localDue), plan().getLong("delivered"))
            assertNull(title("payment"))
            // Editing a date discards obsolete events; do not deliver a stale early reminder on payment day.
            val editedDue = due.plusDays(5)
            val edited = sample.copy(remindDay = editedDue.toLocalDate().toEpochDay())
            Store.save(context, listOf(edited))
            Reminder.forget(context, sample)
            Reminder.reconcile(context, editedDue.minusDays(1).minusMinutes(1))
            assertEquals(ms(editedDue), plan().getLong("at"))
            Reminder.reconcile(context, editedDue)
            waitFor { title("payment") == "Оплатите подписку" }
            assertNull(title("payment_early"))
            // Deactivate then delete the row, no outstanding plan can remain.
            Store.save(context, listOf(edited.copy(active = false)))
            Reminder.reconcile(context, editedDue.plusMinutes(10))
            assertFalse(JSONObject(prefs.getString("plans", "{}")!!).has(sample.id.toString()))
            Store.save(context, emptyList())
            Reminder.forget(context, sample)
            Reminder.reconcile(context)
            assertEquals(0, JSONObject(prefs.getString("plans", "{}")!!).length())
        } finally {
            Store.save(context, emptyList())
            Reminder.forget(context, sample)
            Reminder.reconcile(context)
        }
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
        assertFalse(sub.remindDayBefore)
        assertEquals(600, sub.remindMin)
        assertEquals(0.0, sub.amount, 0.0)
    }

    @Test fun backupRoundTripAndInvalidArchive() {
        val sample = Sub(10, "Backup", 42.5, LocalDate.of(2026, 12, 31).toEpochDay(), "sample.png", currency = "EUR", active = false, remindDayBefore = true)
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
        val early = a.copy(id = 274, name = "recuro-doze-EARLY",
            remindDay = due.toLocalDate().plusDays(1).toEpochDay(), remindDayBefore = true)
        val notEnabled = early.copy(id = 275, name = "recuro-doze-NOEARLY", remindDayBefore = false)
        val inactiveEarly = early.copy(id = 276, name = "recuro-doze-INACTIVEEARLY", active = false)
        Store.save(context, listOf(a, b, inactive, early, notEnabled, inactiveEarly))
        Notifier.ensureChannel(context)
        assertTrue("Exact alarms required for Doze test", Reminder.exactAllowed(context))
        assertTrue("Notifications enabled for Doze test", Notifier.enabled(context))
        Reminder.reconcile(context)
    }
}
