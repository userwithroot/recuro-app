package app.recuro

import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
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
class PermissionOnboardingTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val healthy = ReminderAccessStatus(true, true, false, false)

    @Test fun onlyMissingPermissionsAreOfferedOnceAndAgreementStopsOnboarding() {
        val allMissing = ReminderAccessStatus(false, false, true, false)
        assertNull(nextPermissionStep(false, 0, healthy))
        assertNull(nextPermissionStep(false, 0, healthy.copy(batteryOptimizationIgnored = true)))
        assertEquals(PermissionStep.NOTIFICATIONS, nextPermissionStep(false, 0, allMissing))
        assertEquals(PermissionStep.EXACT, nextPermissionStep(false, 1, allMissing))
        assertEquals(PermissionStep.BACKGROUND, nextPermissionStep(false, 3, allMissing))
        assertNull(nextPermissionStep(false, 7, allMissing))
        assertNull(nextPermissionStep(true, 0, allMissing))
        assertEquals(PermissionStep.BACKGROUND, nextPermissionStep(false, 1, allMissing.copy(exactAllowed = true)))
        assertNull(nextPermissionStep(false, 1, healthy.copy(notificationsEnabled = false)))
    }

    @Test fun pendingWarningResolvesWithPermissionsOrOptionsChoice() {
        Prefs.setAgreementAccepted(context, true)
        Prefs.setPermissionWarningPending(context, false)
        val access = mutableStateOf(healthy.copy(notificationsEnabled = false))
        val visible = mutableStateOf(false)
        var openedOptions = false
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> activity.setContent {
                PermissionWarningDialog(RecuroTokens.Dark, access.value, visible.value,
                    onDismiss = { visible.value = false }, onOpenOptions = { openedOptions = true; visible.value = false })
            } }
            compose.onNodeWithText("Нужны разрешения").assertDoesNotExist()
            compose.runOnIdle { visible.value = true }
            compose.onNodeWithText("Нужны разрешения").assertExists()
            compose.onNodeWithText("уведомления отключены", substring = true).assertExists()
            compose.runOnIdle { access.value = healthy }
            compose.waitUntil(5000) { compose.onAllNodesWithText("Нужны разрешения").fetchSemanticsNodes().isEmpty() }
            compose.runOnIdle { access.value = healthy.copy(exactAllowed = false) }
            compose.waitUntil(5_000) { compose.onAllNodesWithText("Открыть опции").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Открыть опции").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("Нужны разрешения").fetchSemanticsNodes().isEmpty() }
            assertTrue(openedOptions)
        }
    }
}
