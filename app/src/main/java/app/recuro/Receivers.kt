package app.recuro

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

object Notifier {
    fun ensureChannel(c: Context) {
        c.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("subs", "Напоминания о подписках", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    fun enabled(c: Context) = NotificationManagerCompat.from(c).areNotificationsEnabled()

    fun show(c: Context, id: Int, title: String, text: String) {
        ensureChannel(c)
        val open = PendingIntent.getActivity(
            c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(c, "subs")
            // белая иконка в строке статуса
            .setSmallIcon(R.drawable.ic_stat_recuro)
            .setColor(0xFF8F75E4.toInt())
            // прежнее цветное лого в списке уведомлений
            .setLargeIcon(BitmapFactory.decodeResource(c.resources, R.drawable.logo_mark))
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        c.getSystemService(NotificationManager::class.java).notify(id, n)
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val sub = Sub(
            i.getIntExtra("id", 0), i.getStringExtra("name") ?: "Подписка",
            i.getDoubleExtra("amount", 0.0), i.getLongExtra("day", 0L), null,
            i.getStringExtra("period") ?: "M", i.getIntExtra("min", 600),
            i.getStringExtra("cur") ?: "RUB"
        )
        Notifier.show(c, sub.id, sub.name, "Платёж по подписке: ${money(sub.amount, sub.currency)}")
        Reminder.schedule(c, sub) // следующее повторение
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_BOOT_COMPLETED || i.action == Intent.ACTION_MY_PACKAGE_REPLACED)
            Store.load(c).forEach { Reminder.schedule(c, it) }
    }
}

fun money(a: Double, cur: String = "RUB"): String =
    (if (a % 1.0 == 0.0) a.toLong().toString() else String.format(java.util.Locale.US, "%.2f", a)) +
        " " + curOf(cur).symbol
