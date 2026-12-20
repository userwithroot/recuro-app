package app.recuro

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel("subs", "Напоминания о подписках", NotificationManager.IMPORTANCE_HIGH)
        )
        val name = i.getStringExtra("name") ?: "Подписка"
        val amount = i.getDoubleExtra("amount", 0.0)
        val open = android.app.PendingIntent.getActivity(
            c, 0, Intent(c, MainActivity::class.java),
            android.app.PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(c, "subs")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(name)
            .setContentText("Скоро платёж: ${money(amount)}")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        nm.notify(i.getIntExtra("id", 0), n)
        // планируем следующее повторение
        Reminder.schedule(
            c, Sub(
                i.getIntExtra("id", 0), name, amount, i.getLongExtra("day", 0L),
                null, i.getStringExtra("period") ?: "M"
            )
        )
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_BOOT_COMPLETED) Store.load(c).forEach { Reminder.schedule(c, it) }
    }
}

fun money(a: Double): String =
    (if (a % 1.0 == 0.0) a.toLong().toString() else String.format(java.util.Locale.US, "%.2f", a)) + " ₽"
