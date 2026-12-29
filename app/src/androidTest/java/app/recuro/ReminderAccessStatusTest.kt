package app.recuro

import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class ReminderAccessStatusTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val healthy = ReminderAccessStatus(
        notificationsEnabled = true, exactAllowed = true,
        backgroundRestricted = false, batteryOptimizationIgnored = false
    )

    @Test fun warningIsRaisedByAnyActualRestriction() {
        assertFalse(healthy.hasWarning)
        assertFalse(healthy.copy(batteryOptimizationIgnored = true).hasWarning)
        val notifications = healthy.copy(notificationsEnabled = false)
        val exact = healthy.copy(exactAllowed = false)
        val background = healthy.copy(backgroundRestricted = true)
        assertTrue(notifications.hasWarning)
        assertTrue(exact.hasWarning)
        assertTrue(background.hasWarning)
        assertTrue(background.copy(batteryOptimizationIgnored = true).hasWarning)
        val all = ReminderAccessStatus(false, false, true, false)
        assertTrue(all.description.contains("уведомления отключены"))
        assertTrue(all.description.contains("точные напоминания не разрешены"))
        assertTrue(all.description.contains("фоновая работа ограничена"))
    }

    @Test fun optionsPillRespondsWhenPermissionsChange() {
        Prefs.setAgreementAccepted(context, true)
        var access by mutableStateOf(healthy)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    OptionsNavPill(RecuroTokens.Dark, selected = false, access = access, onClick = {})
                }
            }
            val pill = compose.onNodeWithText("Опции")
            pill.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, healthy.description))
            listOf(
                healthy.copy(notificationsEnabled = false),
                healthy.copy(exactAllowed = false),
                healthy.copy(backgroundRestricted = true),
                healthy.copy(batteryOptimizationIgnored = true),
                healthy
            ).forEach { next ->
                compose.runOnIdle { access = next }
                pill.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, next.description))
            }
        }
    }

    @Test fun menuShowsActualSystemStatus() {
        Prefs.setAgreementAccepted(context, true)
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitForIdle()
            val actual = ReminderAccessStatus.read(context)
            compose.onNodeWithText("Опции")
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, actual.description))
                .performClick()
            val background = when {
                actual.backgroundRestricted -> "Ограничена: напоминания могут задерживаться"
                actual.batteryOptimizationIgnored -> "Без ограничений батареи"
                else -> "Оптимизация батареи включена"
            }
            compose.onNodeWithText(background).assertExists()
            compose.onNodeWithText(if (actual.notificationsEnabled) "Активны" else "Отключены в системе").assertExists()
            compose.onNodeWithText("ИНТЕРФЕЙС").assertExists()
            compose.onNodeWithText("Экспорт подписок").assertExists()
            compose.onNodeWithText("Импорт подписок").assertExists()
            compose.onNodeWithText("Звук уведомления").performScrollTo().performClick()
            compose.onNodeWithText("Девушка").assertExists()
            compose.onNodeWithText("Альтернатива").assertExists()
            assertEquals("pay", AlertSound.PAY.code)
            assertEquals("subs_pay", AlertSound.PAY.channelId)
            assertEquals("recuro_sound", AlertSound.RECURO_SOUND.code)
            assertEquals("subs_recuro_sound", AlertSound.RECURO_SOUND.channelId)
        }
    }
}
