package app.recuro

import android.os.Build
import android.content.Intent
import android.provider.Settings
import android.graphics.Rect
import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityNodeInfo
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

/** Runs against a real denied notification permission, prepared by the emulator runner. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class FirstLaunchPermissionTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val ctx = instrumentation.targetContext

    /** Android 9 has no runtime notification permission; exercise its real Settings switch. */
    private fun setLegacyNotifications(enabled: Boolean) {
        val automation = instrumentation.uiAutomation
        val deadline = System.currentTimeMillis() + 15000L
        fun nodes(node: AccessibilityNodeInfo?): List<AccessibilityNodeInfo> =
            if (node == null) emptyList() else listOf(node) +
                (0 until node.childCount).flatMap { index -> nodes(node.getChild(index)) }
        while (System.currentTimeMillis() < deadline) {
            if (ReminderAccessStatus.read(ctx).notificationsEnabled == enabled) return
            val root = automation.rootInActiveWindow
            if (root?.packageName?.toString() == "com.android.settings") {
                val switches = nodes(root).filter {
                    it.isVisibleToUser && it.isCheckable &&
                        (it.className?.toString()?.contains("Switch") == true || it.viewIdResourceName?.endsWith("switch_widget") == true)
                }
                // The app-level switch precedes individual notification channels.
                val top = switches.minByOrNull { node -> Rect().also { node.getBoundsInScreen(it) }.top }
                if (top != null && top.isChecked != enabled) {
                    var clickable: AccessibilityNodeInfo? = top
                    while (clickable != null && !clickable.isClickable) clickable = clickable.parent
                    clickable?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                }
            }
            Thread.sleep(250)
        }
        assertEquals("Android notification Settings switch must change actual app status", enabled, ReminderAccessStatus.read(ctx).notificationsEnabled)
    }

    @Test fun refusalShowsWarningAfterAgreementAndWarningStaysInNavigation() {
        Prefs.setAgreementAccepted(ctx, false)
        Prefs.setPermissionAttempts(ctx, 0)
        Prefs.setPermissionWarningPending(ctx, false)
        Notifier.ensureChannel(ctx)
        if (Build.VERSION.SDK_INT < 33) {
            ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            setLegacyNotifications(false)
            instrumentation.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        }
        assertFalse("Notification permission must actually be denied", ReminderAccessStatus.read(ctx).notificationsEnabled)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            if (Build.VERSION.SDK_INT >= 33) {
                val automation = instrumentation.uiAutomation
                var denied = false
                val end = System.currentTimeMillis() + 15000
                while (!denied && System.currentTimeMillis() < end) {
                    val root = automation.rootInActiveWindow
                    val button = root?.let {
                        it.findAccessibilityNodeInfosByViewId("com.android.permissioncontroller:id/permission_deny_button").firstOrNull()
                        ?: it.findAccessibilityNodeInfosByViewId("com.google.android.permissioncontroller:id/permission_deny_button").firstOrNull()
                        ?: it.findAccessibilityNodeInfosByText("Don't allow").firstOrNull()
                    }
                    if (button != null) denied = button.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    if (!denied) Thread.sleep(200)
                }
                assertTrue("Android notification permission dialog was shown and declined", denied)
            } else {
                compose.onNodeWithText("Разрешите уведомления").assertExists()
                compose.onNodeWithText("Позже").performClick()
            }
            // In these emulator images other required capabilities are enabled.
            compose.waitUntil(10000) { compose.onAllNodesWithText("Принять").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Нужны разрешения").assertDoesNotExist()
            compose.onNodeWithText("Принять").performClick()
            compose.waitUntil(10000) { compose.onAllNodesWithText("Открыть опции").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Нужны разрешения").assertExists()
            compose.onNodeWithText("Открыть опции").performClick()
            compose.onNodeWithTag("screen_title").assertTextEquals("Опции")
            val access = ReminderAccessStatus.read(ctx)
            assertTrue(access.hasWarning)
            compose.onNodeWithTag("options_nav").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, access.description))
            compose.onNodeWithText("Отключены в системе").assertExists()
            scenario.recreate()
            compose.onNodeWithTag("screen_title").assertTextEquals("Опции")
            compose.onNodeWithText("Нужны разрешения").assertDoesNotExist()
            compose.onNodeWithTag("options_nav").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, access.description))
            if (Build.VERSION.SDK_INT < 33) {
                compose.onNodeWithText("Статус уведомлений").performScrollTo().performClick()
                setLegacyNotifications(true)
                instrumentation.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                compose.onNodeWithText("Активны").assertExists()
                val healthy = ReminderAccessStatus.read(ctx)
                assertFalse(healthy.hasWarning)
                compose.onNodeWithTag("options_nav").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, healthy.description))
            }
        }
    }
}
