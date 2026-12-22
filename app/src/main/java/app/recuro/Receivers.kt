package app.recuro

import android.app.DownloadManager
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
import java.io.File

object Notifier {
    private fun soundUri(c: Context, resId: Int): Uri =
        Uri.parse("android.resource://${c.packageName}/$resId")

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
                "Напоминания (Оплата!)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                setSound(soundUri(c, R.raw.pay_alert), audioAttrs)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(
                AlertSound.RECURO_SOUND.channelId,
                "Напоминания (recuro Sound)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                setSound(soundUri(c, R.raw.recuro_sound), audioAttrs)
            }
        )
    }

    fun enabled(c: Context) = NotificationManagerCompat.from(c).areNotificationsEnabled()

    fun show(c: Context, id: Int, title: String, text: String, largeIcon: Bitmap? = null) {
        ensureChannel(c)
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
        c.getSystemService(NotificationManager::class.java).notify(id, n)
    }

    fun showPayment(c: Context, sub: Sub) {
        val bmp = sub.logo?.let { name ->
            val f = Store.logoFile(c, name)
            if (f.exists()) BitmapFactory.decodeFile(f.path) else null
        }
        show(
            c = c,
            id = sub.id,
            title = "Оплатите подписку",
            text = "${sub.name} на сумму ${money(sub.amount, sub.currency)}",
            largeIcon = bmp
        )
    }
}

object UpdateDownloader {
    private const val PREFS = "update_dl"
    private const val KEY_ID = "download_id"

    fun enqueue(c: Context, version: Long, url: String): Long {
        val dm = c.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val fileName = "recuro-v$version.apk"
        val req = DownloadManager.Request(Uri.parse(url))
            .setTitle("Recuro $version")
            .setDescription("Загрузка обновления в фоне")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(c, Environment.DIRECTORY_DOWNLOADS, fileName)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(true)
        val id = dm.enqueue(req)
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(KEY_ID, id).apply()
        return id
    }

    fun installIntent(c: Context, uri: Uri): Intent =
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun promptInstall(c: Context, downloadId: Long) {
        val dm = c.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val uri = dm.getUriForDownloadedFile(downloadId) ?: return
        val intent = if (uri.scheme == "file") {
            val file = File(uri.path ?: return)
            val authority = "${c.packageName}.fileprovider"
            installIntent(c, FileProvider.getUriForFile(c, authority, file))
        } else {
            installIntent(c, uri)
        }
        c.startActivity(intent)
    }
}

class DownloadCompleteReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
        val id = i.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
        val savedId = c.getSharedPreferences("update_dl", Context.MODE_PRIVATE).getLong("download_id", -1L)
        if (id != -1L && id == savedId) {
            try {
                UpdateDownloader.promptInstall(c, id)
            } catch (_: Exception) { }
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val id = i.getIntExtra("id", 0)
        val stored = Store.load(c).firstOrNull { it.id == id }
        val sub = stored ?: Sub(
            id,
            i.getStringExtra("name") ?: "Подписка",
            i.getDoubleExtra("amount", 0.0),
            i.getLongExtra("day", 0L),
            null,
            i.getStringExtra("period") ?: "M",
            i.getIntExtra("min", 600),
            i.getStringExtra("cur") ?: "RUB"
        )
        Notifier.showPayment(c, sub)
        Reminder.schedule(c, sub)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_BOOT_COMPLETED || i.action == Intent.ACTION_MY_PACKAGE_REPLACED)
            Store.load(c).filter { it.active }.forEach { Reminder.schedule(c, it) }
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
