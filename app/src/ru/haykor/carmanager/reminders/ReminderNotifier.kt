package ru.haykor.carmanager.reminders

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.zacsweers.metro.Inject
import org.jetbrains.compose.resources.getString
import ru.haykor.carmanager.MainActivity
import ru.haykor.carmanager.Res
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.model.ReminderLevel
import ru.haykor.carmanager.core.domain.model.ReminderNotification
import ru.haykor.carmanager.core.domain.model.ReminderNotificationItem
import ru.haykor.carmanager.core.ui.formatNumber
import ru.haykor.carmanager.core.ui.title
import ru.haykor.carmanager.reminders_days_left
import ru.haykor.carmanager.reminders_days_overdue
import ru.haykor.carmanager.reminders_estimated
import ru.haykor.carmanager.reminders_km_left
import ru.haykor.carmanager.reminders_km_overdue
import ru.haykor.carmanager.reminders_notification_item
import ru.haykor.carmanager.reminders_notification_more
import ru.haykor.carmanager.reminders_snooze
import ru.haykor.carmanager.reminders_status_overdue
import ru.haykor.carmanager.reminders_status_soon
import kotlin.math.absoluteValue

@Inject
class ReminderNotifier(private val context: Context, private val channel: ReminderChannel) {

    private val manager = NotificationManagerCompat.from(context)

    suspend fun ensureChannel() = channel.ensureChannel()

    fun areNotificationsEnabled(): Boolean {
        if (!manager.areNotificationsEnabled()) return false
        val existing = manager.getNotificationChannel(ReminderChannel.ID)
        return existing == null || existing.importance != NotificationManager.IMPORTANCE_NONE
    }

    suspend fun post(notification: ReminderNotification) {
        val carId = notification.car.id
        val body = body(notification)
        val builder = NotificationCompat.Builder(context, ReminderChannel.ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(notification.car.title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(contentIntent(carId))
            .addAction(
                android.R.drawable.ic_popup_reminder,
                getString(Res.string.reminders_snooze),
                snoozeIntent(carId)
            )
            .setAutoCancel(true)
        try {
            manager.notify(notificationId(carId), builder.build())
        } catch (_: SecurityException) {
            // The notification permission can be revoked between the check and the post.
        }
    }

    fun cancel(carId: CarId) {
        manager.cancel(notificationId(carId))
    }

    private suspend fun body(notification: ReminderNotification): String {
        val items = notification.items
        val lines = items.take(MAX_ITEMS).map { item ->
            getString(Res.string.reminders_notification_item, item.categoryName, itemDescription(item))
        }.toMutableList()
        val hidden = items.size - MAX_ITEMS
        if (hidden > 0) {
            lines += getString(Res.string.reminders_notification_more, formatNumber(hidden.toLong()))
        }
        return lines.joinToString(ITEM_SEPARATOR)
    }

    private suspend fun itemDescription(item: ReminderNotificationItem): String {
        val parts = mutableListOf(
            getString(
                if (item.level == ReminderLevel.OVERDUE) {
                    Res.string.reminders_status_overdue
                } else {
                    Res.string.reminders_status_soon
                }
            )
        )
        item.remainingKm?.let { remaining ->
            parts += getString(
                if (remaining < 0) Res.string.reminders_km_overdue else Res.string.reminders_km_left,
                formatNumber(remaining.absoluteValue)
            )
        }
        item.remainingDays?.let { remaining ->
            parts += getString(
                if (remaining < 0) Res.string.reminders_days_overdue else Res.string.reminders_days_left,
                formatNumber(remaining.absoluteValue)
            )
        }
        if (item.isMileageEstimated) {
            parts += getString(Res.string.reminders_estimated)
        }
        return parts.joinToString(ITEM_SEPARATOR)
    }

    private fun contentIntent(carId: CarId): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_CAR_ID, carId.value)
        }
        return PendingIntent.getActivity(
            context,
            notificationId(carId),
            intent,
            PENDING_INTENT_FLAGS
        )
    }

    private fun snoozeIntent(carId: CarId): PendingIntent {
        val intent = Intent(context, ReminderActionReceiver::class.java).apply {
            action = ReminderActionReceiver.ACTION_SNOOZE
            putExtra(MainActivity.EXTRA_CAR_ID, carId.value)
        }
        return PendingIntent.getBroadcast(
            context,
            notificationId(carId),
            intent,
            PENDING_INTENT_FLAGS
        )
    }

    private fun notificationId(carId: CarId): Int = carId.value.hashCode()

    private companion object {
        const val MAX_ITEMS = 5
        const val ITEM_SEPARATOR = " · "
        const val PENDING_INTENT_FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    }
}
