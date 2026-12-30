package app.recuro

import android.graphics.Bitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class DesignSystemTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val ctx = instrumentation.targetContext

    private fun capture(name: String) {
        compose.waitForIdle()
        // Compose idleness excludes the OS compositor and secondary popup/dialog windows.
        instrumentation.waitForIdleSync()
        Thread.sleep(420)
        compose.waitForIdle()
        instrumentation.waitForIdleSync()
        val dir = File(ctx.getExternalFilesDir(null), "design-preview").apply { mkdirs() }
        val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: error("Screenshot failed")
        File(dir, "$name.png").outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        bitmap.recycle()
    }

    @Test fun sortChangesVisibleOrderAndBackReturnsToList() {
        Prefs.setAgreementAccepted(ctx, true)
        Prefs.setThemeMode(ctx, ThemeMode.DARK)
        Prefs.setSortMode(ctx, SortMode.SOON)
        val tomorrow = LocalDate.now().plusDays(1).toEpochDay()
        Store.save(ctx, listOf(Sub(501, "Ближайшая", 50.0, tomorrow, null),
            Sub(502, "Дорогая", 900.0, tomorrow + 4, null)))
        ActivityScenario.launch(MainActivity::class.java).use {
            fun y(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().positionInRoot.y
            assertTrue(y("Ближайшая") < y("Дорогая"))
            compose.onNodeWithTag("sort_menu_button").performClick()
            compose.onNodeWithText(SortMode.EXPENSIVE.label).performClick()
            compose.waitForIdle()
            assertTrue("The price sort must rearrange the visible subscriptions", y("Дорогая") < y("Ближайшая"))
            assertEquals(SortMode.EXPENSIVE, Prefs.sortMode(ctx))
            capture("19-price-sorted")
            compose.onNodeWithText("Дорогая").performClick()
            compose.onNodeWithTag("screen_title").assertTextEquals("Правка")
            compose.onNodeWithTag("edit_back").performClick()
            compose.onNodeWithTag("screen_title").assertTextEquals("Мои подписки")
            compose.onNodeWithText("Дорогая").assertIsDisplayed()
            assertEquals(2, Store.load(ctx).size)
        }
    }

    @Test fun screensAndDialogsUseConsistentInteractiveComponents() {
        Prefs.setAgreementAccepted(ctx, true)
        Prefs.setThemeMode(ctx, ThemeMode.DARK)
        Prefs.setSortMode(ctx, SortMode.SOON)
        val startDate = LocalDate.now().plusDays(12)
        val changedDate = if (startDate.dayOfMonth == startDate.lengthOfMonth()) startDate.minusDays(1) else startDate.plusDays(1)
        Store.save(ctx, listOf(Sub(411, "Музыка", 199.0, startDate.toEpochDay(), null),
            Sub(412, "Видео", 299.0, LocalDate.now().plusDays(20).toEpochDay(), null, active = false)))
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithText("Музыка").assertExists()
            compose.onNodeWithTag("screen_title").assertTextEquals("Мои подписки")
            compose.onNodeWithText("Активные").assertIsDisplayed()
            compose.onNodeWithText("/ месяц").assertIsDisplayed()
            compose.onNodeWithText("СРЕДНИЕ РАСХОДЫ В МЕСЯЦ").assertDoesNotExist()
            capture("01-dark-list")
            compose.onNodeWithTag("sort_menu_button").performClick()
            compose.onNodeWithText(SortMode.EXPENSIVE.label).assertExists()
            capture("02-sort-menu")
            compose.onNodeWithText(SortMode.EXPENSIVE.label).performClick()
            assertEquals(SortMode.EXPENSIVE, Prefs.sortMode(ctx))
            compose.onNodeWithText("Музыка").performClick()
            compose.onNodeWithTag("screen_title").assertTextEquals("Правка")
            capture("03-edit-form")
            compose.onNodeWithTag("service_logo").performScrollTo().performClick()
            compose.onNodeWithText("Выбрать из галереи").assertExists()
            capture("04-logo-menu")
            compose.onNodeWithText("Вставить по ссылке").performClick()
            compose.onNodeWithText("Логотип по ссылке").assertExists()
            capture("05-logo-link")
            compose.onNodeWithText("Отмена").performClick()
            compose.onNodeWithTag("date_button").performScrollTo().performClick()
            compose.onNodeWithText("Дата оплаты").assertExists()
            listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach { day -> compose.onNodeWithText(day).assertIsDisplayed() }
            capture("06-date-picker")
            compose.onNodeWithTag("date_cell_${changedDate.toEpochDay()}").performScrollTo().performClick()
            compose.onNodeWithText("Готово").performClick()
            compose.onNodeWithTag("time_button").performScrollTo().performClick()
            compose.onNodeWithText("Время напоминания").assertExists()
            capture("07-time-picker")
            compose.onNodeWithText("Готово").performClick()
            val early = compose.onNodeWithTag("payment_early_reminder")
            early.performScrollTo().assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
                .assertIsOff().performClick().assertIsOn()
            compose.onNodeWithText("Напоминать заранее").assertExists()
            compose.onNodeWithText("Доставлять и в дату, и за сутки до даты").assertExists()
            capture("08-switches")
            compose.onNodeWithText("Сохранить").performScrollTo().performClick()
            compose.waitUntil(5_000) { Store.load(ctx).any { it.id == 411 && it.remindDayBefore && it.remindDay == changedDate.toEpochDay() } }
            compose.onNodeWithTag("options_nav").performClick()
            compose.onNodeWithText("Время по умолчанию").assertDoesNotExist()
            compose.onNodeWithTag("screen_title").assertTextEquals("Опции")
            compose.onNodeWithText("Тестовое уведомление").assertExists()
            compose.onNodeWithText("Проверить доставку и звук").assertExists()
            capture("09-dark-options")
            compose.onNodeWithText("Тема приложения").performScrollTo().performClick()
            compose.onNodeWithText("Светлая").assertExists()
            capture("10-theme-dialog")
            compose.onNodeWithText("Светлая").performClick()
            compose.waitUntil(5_000) { Prefs.themeMode(ctx) == ThemeMode.LIGHT }
            capture("11-light-options")
            compose.onNodeWithText("Звук уведомления").performScrollTo().performClick()
            compose.onNodeWithText("Альтернатива").assertExists()
            capture("12-sound-dialog")
            compose.onNodeWithText("Закрыть").performClick()
            compose.onNodeWithText("Политика конфиденциальности").performScrollTo().performClick()
            compose.onNodeWithTag("recuro_dialog").assertExists()
            capture("13-privacy-dialog")
            compose.onNodeWithText("Закрыть").performClick()
            compose.onNodeWithText("Список").performClick()
            capture("14-light-list")
            compose.onNodeWithText("Музыка").performClick()
            capture("15-light-form")
            compose.onNodeWithText("₽ RUB").performScrollTo().performClick()
            compose.onNodeWithText("€  EUR · Евро").assertExists()
            capture("16-light-currency")
            compose.onNodeWithText("€  EUR · Евро").performClick()
            compose.onNodeWithTag("date_button").performScrollTo().performClick()
            capture("17-light-date")
            compose.onNodeWithText("Отмена").performClick()
            compose.onNodeWithTag("edit_back").assertIsDisplayed().performClick()
            compose.onNodeWithTag("screen_title").assertTextEquals("Мои подписки")
            compose.onNodeWithText("Добавить").performClick()
            compose.onNodeWithTag("screen_title").assertTextEquals("Новая подписка")
            compose.onNodeWithTag("edit_back").assertDoesNotExist()
            capture("18-new-form")
        }
        Prefs.setThemeMode(ctx, ThemeMode.DARK)
    }
}
