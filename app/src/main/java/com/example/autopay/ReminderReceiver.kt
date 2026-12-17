package com.example.autopay

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.NotificationManager
import android.app.NotificationChannel
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.autopay.data.*
import com.example.autopay.ui.DAY
import com.example.autopay.ui.date
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

fun Service.reminderTime(): Long? = when {
    paidAt == 0L -> null
    kind == PaymentType.PARKING -> untilDate - 600000L
    kind == PaymentType.INSURANCE -> untilDate - DAY
    else -> null
}

class ReminderReceiver : BroadcastReceiver() {
    companion object {
        fun schedule(context: Context, items: List<Service>) {
            val alarms = context.getSystemService(AlarmManager::class.java)
            val now = System.currentTimeMillis()
            items.forEach { item ->
                val time = item.reminderTime() ?: return@forEach
                val intent = Intent(context, ReminderReceiver::class.java)
                    .setData(Uri.parse("findapp://reminder/${item.id}"))
                    .putExtra("end", item.untilDate)
                val token = PendingIntent.getBroadcast(context, 0, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                when {
                    time > now -> alarms.set(AlarmManager.RTC_WAKEUP, time, token)
                    item.untilDate > now -> alarms.set(AlarmManager.RTC_WAKEUP, item.untilDate, token)
                    else -> alarms.cancel(token)
                }
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val ledger = AppDatabase.getInstance(context).ledger()
                val user = ledger.account().first() ?: return@launch
                val bills = ledger.services(user.id).first()
                if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
                    schedule(context, bills)
                    return@launch
                }
                val id = intent.data?.lastPathSegment?.toLongOrNull() ?: return@launch
                val bill = bills.find { it.id == id } ?: return@launch
                if (bill.untilDate != intent.getLongExtra("end", 0) || bill.paidAt == 0L) return@launch
                if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) return@launch
                val manager = context.getSystemService(NotificationManager::class.java)
                if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(
                    NotificationChannel("expiry", context.getString(R.string.reminders), NotificationManager.IMPORTANCE_DEFAULT))
                val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE)
                val title = if (bill.kind == PaymentType.PARKING) R.string.parking else R.string.insurance
                manager.notify("expiry", id.toInt(), NotificationCompat.Builder(context, "expiry")
                    .setSmallIcon(R.drawable.ic_car).setContentTitle(context.getString(title))
                    .setContentText(context.getString(R.string.deadline, bill.label, date(bill.untilDate)))
                    .setContentIntent(open).setAutoCancel(true).build())
            } finally {
                result.finish()
            }
        }
    }
}
