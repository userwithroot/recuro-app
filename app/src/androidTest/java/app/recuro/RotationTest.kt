package app.recuro

import android.app.UiAutomation
import android.content.res.Configuration
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class RotationTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val ctx = instrumentation.targetContext

    @Test fun tabsAndDraftsRemainAfterRotation() {
        Prefs.setAgreementAccepted(ctx, true)
        Store.save(ctx, listOf(Sub(101, "Rotation subscription", 42.0,
            LocalDate.now().plusDays(10).toEpochDay(), null)))
        val automation = instrumentation.uiAutomation
        assertTrue(automation.setRotation(UiAutomation.ROTATION_FREEZE_0))
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                fun rotate(rotation: Int, orientation: Int) {
                    assertTrue(automation.setRotation(rotation))
                    compose.waitUntil(15_000) {
                        var actual = 0
                        scenario.onActivity { actual = it.resources.configuration.orientation }
                        actual == orientation
                    }
                    compose.waitForIdle()
                }
                fun landscape() = rotate(UiAutomation.ROTATION_FREEZE_90, Configuration.ORIENTATION_LANDSCAPE)
                fun portrait() = rotate(UiAutomation.ROTATION_FREEZE_0, Configuration.ORIENTATION_PORTRAIT)

                portrait()
                compose.onNodeWithTag("options_nav").performClick()
                compose.onNodeWithText("Тема приложения").assertExists()
                landscape()
                compose.onNodeWithText("Тема приложения").assertExists()
                portrait()
                compose.onNodeWithText("Фоновая работа").assertExists()
                compose.onNodeWithText("На Samsung", substring = true).assertDoesNotExist()

                compose.onNodeWithText("Добавить").performClick()
                compose.onNodeWithText("Новая подписка").assertExists()
                compose.onNode(hasSetTextAction() and hasText("Название")).performTextInput("Unsaved draft")
                compose.onNode(hasSetTextAction() and hasText("Стоимость")).performTextInput("123")
                val earlyLabel = "Напоминать заранее"
                compose.onNodeWithText("Дата и время").assertDoesNotExist()
                compose.onNodeWithText("Период оплаты").assertDoesNotExist()
                compose.onNodeWithText("Логотип сервиса").assertExists()
                compose.onNodeWithText("Каждый месяц").assertExists()
                compose.onNodeWithText("Каждый год").assertExists()
                val earlyY = compose.onNodeWithTag("payment_early_reminder", useUnmergedTree = true).fetchSemanticsNode().positionInRoot.y
                val periodY = compose.onNodeWithTag("payment_period", useUnmergedTree = true).fetchSemanticsNode().positionInRoot.y
                val dateY = compose.onNodeWithTag("payment_date_time", useUnmergedTree = true).fetchSemanticsNode().positionInRoot.y
                assertTrue(dateY < periodY && periodY < earlyY)
                compose.onNodeWithText(earlyLabel).performScrollTo().assertIsOff().performClick().assertIsOn()
                landscape()
                compose.onNodeWithText("Новая подписка").assertExists()
                compose.onNodeWithText(earlyLabel).assertIsOn()
                compose.onNode(hasSetTextAction() and hasText("Название")).assertTextContains("Unsaved draft")
                compose.onNode(hasSetTextAction() and hasText("Стоимость")).assertTextContains("123")
                portrait()
                compose.onNodeWithText("Сохранить").performScrollTo().performClick()
                compose.waitUntil(5_000) { Store.load(ctx).any { it.name == "Unsaved draft" && it.remindDayBefore } }
                compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Rotation subscription"))
                compose.onNodeWithText("Rotation subscription").performClick()
                compose.onNodeWithTag("screen_title").assertTextEquals("Правка")
                compose.onNode(hasSetTextAction() and hasText("Название")).performTextReplacement("Edited draft")
                compose.onNodeWithText(earlyLabel).performScrollTo().assertIsOff().performClick().assertIsOn()
                landscape()
                compose.onNodeWithTag("screen_title").assertTextEquals("Правка")
                compose.onNodeWithText(earlyLabel).assertIsOn()
                compose.onNode(hasSetTextAction() and hasText("Название")).assertTextContains("Edited draft")
                portrait()
                compose.onNodeWithTag("screen_title").assertTextEquals("Правка")
                compose.onNodeWithText("Сохранить").performScrollTo().performClick()
                compose.waitUntil(5_000) { Store.load(ctx).any { it.id == 101 && it.name == "Edited draft" && it.remindDayBefore } }
            }
        } finally {
            automation.setRotation(UiAutomation.ROTATION_UNFREEZE)
        }
    }
}
