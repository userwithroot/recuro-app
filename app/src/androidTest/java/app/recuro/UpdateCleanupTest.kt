package app.recuro

import android.content.Context
import android.os.Environment
import androidx.core.content.pm.PackageInfoCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class UpdateCleanupTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun installedApkIsRemovedButFutureApkIsRetained() {
        val prefs = context.getSharedPreferences("update_dl", Context.MODE_PRIVATE)
        val installed = PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0))
        val dir = requireNotNull(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS))
        val old = File(dir, "recuro-v$installed.apk")
        val future = File(dir, "recuro-v${installed + 1}.apk")
        try {
            old.writeBytes(byteArrayOf(1))
            future.writeBytes(byteArrayOf(2))
            prefs.edit().putLong("version", installed).putLong("download_id", -1).commit()
            UpdateDownloader.clearInstalledDownload(context)
            assertFalse(old.exists())
            assertTrue(future.exists())
            assertFalse(prefs.contains("version"))
            prefs.edit().putLong("version", installed + 1).putLong("download_id", -1).commit()
            UpdateDownloader.clearInstalledDownload(context)
            assertTrue(future.exists())
            assertEquals(installed + 1, prefs.getLong("version", -1))
        } finally {
            old.delete(); future.delete()
            prefs.edit().clear().commit()
        }
    }
}
