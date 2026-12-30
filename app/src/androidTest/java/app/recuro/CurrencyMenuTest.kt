package app.recuro

import android.view.KeyEvent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class CurrencyMenuTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test fun menuPositionsBelowAboveAndInsideSmallWindow() {
        val provider = CurrencyMenuPositionProvider(12)
        val popup = IntSize(180, 240)
        val portrait = IntSize(400, 800)
        assertEquals(IntOffset(100, 156), provider.calculatePosition(
            IntRect(100, 100, 200, 156), portrait, LayoutDirection.Ltr, popup
        ))
        assertEquals(IntOffset(160, 460), provider.calculatePosition(
            IntRect(240, 700, 340, 756), portrait, LayoutDirection.Ltr, popup
        ))
        val landscape = IntSize(800, 280)
        val position = provider.calculatePosition(
            IntRect(700, 120, 795, 176), landscape, LayoutDirection.Rtl, popup
        )
        assertTrue(position.x >= 0 && position.x + popup.width <= landscape.width)
        assertTrue(position.y >= 0 && position.y + popup.height <= landscape.height)
    }

    @Test fun selectingAndDismissingCurrencyKeepsExitAnimation() {
        Prefs.setAgreementAccepted(context, true)
        Store.save(context, listOf(Sub(331, "Currency menu test", 123.0,
            LocalDate.now().plusDays(10).toEpochDay(), null)))
        ActivityScenario.launch(MainActivity::class.java).use {
            // The rounded clickable subscription card must still open its edit page.
            compose.onNodeWithText("Currency menu test").performClick()
            compose.onNodeWithTag("screen_title").assertTextEquals("Правка")

            val euro = compose.onNodeWithText("€  EUR · Евро")
            compose.onNodeWithText("₽ RUB").performScrollTo().performClick()
            euro.assertExists()

            compose.mainClock.autoAdvance = false
            try {
                euro.performClick()
                compose.mainClock.advanceTimeBy(32)
                // The Popup stays composed while it fades and scales out, even after selection.
                euro.assertExists()
                compose.mainClock.advanceTimeBy(250)
                euro.assertDoesNotExist()
            } finally {
                compose.mainClock.autoAdvance = true
            }
            compose.onNodeWithText("€ EUR").assertExists().performClick()
            euro.assertExists()

            compose.mainClock.autoAdvance = false
            try {
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
                compose.mainClock.advanceTimeBy(32)
                euro.assertExists()
                compose.mainClock.advanceTimeBy(250)
                euro.assertDoesNotExist()
            } finally {
                compose.mainClock.autoAdvance = true
            }
            // Back closes the focusable menu, not the subscription screen or the selected currency.
            compose.onNodeWithTag("screen_title").assertTextEquals("Правка")
            compose.onNodeWithText("€ EUR").assertExists()
            compose.onNodeWithText("Сохранить").performScrollTo().performClick()
            compose.waitUntil(5_000) {
                Store.load(context).any { it.id == 331 && it.currency == "EUR" }
            }
        }
    }
}
