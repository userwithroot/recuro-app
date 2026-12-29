package app.recuro

import android.app.DownloadManager
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import java.io.File

object Notifier {
    private fun soundUri(c: Context, resId: Int): Uri =
        Uri.parse("android.resource://${c.packageName}/raw/${c.resources.getResourceEntryName(resId)}")

    fun ensureChannel(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        nm.createNotificationChannel(
            NotificationChannel(
                AlertSound.SYSTEM.channelId,
                "Напоминания (системный звук)",
                NotificationManager.IMPORTANCE_HIGH
            )
        )
        nm.createNotificationChannel(
            NotificationChannel(
                AlertSound.PAY.channelId,
                "Напоминания (${AlertSound.PAY.label})",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                setSound(soundUri(c, R.raw.pay_alert), audioAttrs)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(
                AlertSound.RECURO_SOUND.channelId,
                "Напоминания (${AlertSound.RECURO_SOUND.label})",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                setSound(soundUri(c, R.raw.recuro_sound), audioAttrs)
            }
        )
    }

    fun enabled(c: Context): Boolean {
        ensureChannel(c)
        val nm = c.getSystemService(NotificationManager::class.java)
        return NotificationManagerCompat.from(c).areNotificationsEnabled() &&
            nm.getNotificationChannel(Prefs.alertSound(c).channelId)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun cancelEarlyPayment(c: Context, id: Int) = c.getSystemService(NotificationManager::class.java).cancel("payment_early", id)

    fun cancelPayment(c: Context, id: Int) {
        c.getSystemService(NotificationManager::class.java).cancel("payment", id)
        cancelEarlyPayment(c, id)
    }

    fun show(c: Context, id: Int, title: String, text: String, largeIcon: Bitmap? = null, tag: String = "general"): Boolean {
        if (!enabled(c)) return false
        val channelId = Prefs.alertSound(c).channelId
        val open = PendingIntent.getActivity(
            c, id, Intent(c, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val icon = largeIcon ?: BitmapFactory.decodeResource(c.resources, R.drawable.logo_mark)
        val n = NotificationCompat.Builder(c, channelId)
            .setSmallIcon(R.drawable.ic_stat_recuro)
            .setColor(0xFF8F75E4.toInt())
            .setLargeIcon(icon)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        return try { c.getSystemService(NotificationManager::class.java).notify(tag, id, n); true } catch (_: SecurityException) { false }
    }

    fun showPayment(c: Context, sub: Sub, early: Boolean = false): Boolean {
        if (!enabled(c)) return false
        val bmp = sub.logo?.let { name ->
            val f = Store.logoFile(c, name)
            if (f.exists()) BitmapFactory.decodeFile(f.path) else null
        }
        val shown = show(
            c = c,
            id = sub.id,
            title = if (early) "Завтра оплата подписки" else "Оплатите подписку",
            text = "${sub.name} на сумму ${money(sub.amount, sub.currency)}",
            largeIcon = bmp,
            tag = if (early) "payment_early" else "payment"
        )
        // Показанное накануне уведомление «Завтра» больше не актуально в день платежа.
        if (shown && !early) cancelEarlyPayment(c, sub.id)
        return shown
    }
}

object UpdateDownloader {
    private const val PREFS = "update_dl"
    private const val KEY_ID = "download_id"
    private const val KEY_VERSION = "version"
    private const val CHANNEL = "recuro_updates"
    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun manager(c: Context) = c.getSystemService(DownloadManager::class.java)

    private fun status(c: Context, id: Long): Int? {
        if (id == -1L) return null
        return manager(c).query(DownloadManager.Query().setFilterById(id)).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) else null
        }
    }

    fun enqueue(c: Context, version: Long, url: String): Long {
        val dm = manager(c)
        val previous = prefs(c).getLong(KEY_ID, -1)
        val previousVersion = prefs(c).getLong(KEY_VERSION, -1)
        if (previousVersion == version && status(c, previous) in setOf(DownloadManager.STATUS_PENDING,
                DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PAUSED, DownloadManager.STATUS_SUCCESSFUL)) {
            if (status(c, previous) == DownloadManager.STATUS_SUCCESSFUL) promptInstall(c, previous)
            return previous
        }
        if (previous != -1L) dm.remove(previous)
        val fileName = "recuro-v$version.apk"
        val req = DownloadManager.Request(Uri.parse(url))
            .setTitle("Recuro $version")
            .setDescription("Загрузка обновления в фоне")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(c, Environment.DIRECTORY_DOWNLOADS, fileName)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(true)
        val id = dm.enqueue(req)
        prefs(c).edit().putLong(KEY_ID, id).putLong(KEY_VERSION, version).apply()
        return id
    }

    private fun installer(c: Context, downloadId: Long): Intent? {
        if (status(c, downloadId) != DownloadManager.STATUS_SUCCESSFUL) return null
        val uri = manager(c).getUriForDownloadedFile(downloadId) ?: return null
        val content = if (uri.scheme == "file") {
            FileProvider.getUriForFile(c, "${c.packageName}.fileprovider", File(uri.path ?: return null))
        } else uri
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(content, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun promptInstall(c: Context, downloadId: Long) {
        installer(c, downloadId)?.let { c.startActivity(it) }
    }

    /** APK уже установлен: удаляем только файл и запись собственного загрузчика этой версии. */
    fun clearInstalledDownload(c: Context) {
        val p = prefs(c)
        val version = p.getLong(KEY_VERSION, -1)
        val installed = PackageInfoCompat.getLongVersionCode(c.packageManager.getPackageInfo(c.packageName, 0))
        if (version <= 0L || version > installed) return
        val id = p.getLong(KEY_ID, -1)
        if (id != -1L) manager(c).remove(id)
        c.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.let { dir ->
            val file = File(dir, "recuro-v$version.apk")
            if (file.exists() && !file.delete()) return
        }
        p.edit().remove(KEY_ID).remove(KEY_VERSION).apply()
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.cancel("update", 9002)
        nm.cancel("general", 9001)
    }

    fun completedId(c: Context): Long? {
        val id = prefs(c).getLong(KEY_ID, -1)
        val version = prefs(c).getLong(KEY_VERSION, -1)
        val installed = PackageInfoCompat.getLongVersionCode(c.packageManager.getPackageInfo(c.packageName, 0))
        return if (version > installed && status(c, id) == DownloadManager.STATUS_SUCCESSFUL) id else null
    }

    /** Пользователь может начать установку через уведомление, если ОС блокирует фоновый startActivity. */
    fun notifyReady(c: Context, downloadId: Long) {
        val install = installer(c, downloadId) ?: return
        if (!NotificationManagerCompat.from(c).areNotificationsEnabled()) return
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Обновления Recuro", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(c, 9002, install, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_stat_recuro)
            .setContentTitle("Обновление Recuro загружено").setContentText("Нажмите, чтобы установить")
            .setContentIntent(open).setAutoCancel(true).build()
        try { nm.notify("update", 9002, n) } catch (_: SecurityException) { }
    }
}

class DownloadCompleteReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
        val id = i.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
        val savedId = c.getSharedPreferences("update_dl", Context.MODE_PRIVATE).getLong("download_id", -1L)
        if (id != -1L && id == savedId) {
            try {
                UpdateDownloader.notifyReady(c, id)
                UpdateDownloader.promptInstall(c, id)
            } catch (_: Exception) { }
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        // Источник истины — текущее хранилище, не устаревшие extras из старых алармов.
        Reminder.reconcile(c)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action in setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
                Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
                AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED))
            Reminder.reconcile(c)
    }
}

fun money(a: Double, cur: String = "RUB"): String {
    val symbols = java.text.DecimalFormatSymbols(java.util.Locale.US).apply {
        groupingSeparator = ' '
        decimalSeparator = '.'
    }
    val fmt = if (a % 1.0 == 0.0) {
        java.text.DecimalFormat("#,##0", symbols)
    } else {
        java.text.DecimalFormat("#,##0.00", symbols)
    }
    return fmt.format(a) + " " + curOf(cur).symbol
}
