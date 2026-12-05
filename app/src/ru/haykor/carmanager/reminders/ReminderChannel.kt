package ru.haykor.carmanager.reminders

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationManagerCompat
import dev.zacsweers.metro.Inject
import org.jetbrains.compose.resources.getString
import ru.haykor.carmanager.Res
import ru.haykor.carmanager.feature.reminders.REMINDER_CHANNEL_ID
import ru.haykor.carmanager.reminders_notification_channel_description
import ru.haykor.carmanager.reminders_notification_channel_name

@Inject
class ReminderChannel(private val context: Context) {

    private val manager = NotificationManagerCompat.from(context)

    suspend fun ensureChannel() {
        if (manager.getNotificationChannel(ID) != null) return
        val channel = NotificationChannel(
            ID,
            getString(Res.string.reminders_notification_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = getString(Res.string.reminders_notification_channel_description)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val ID = REMINDER_CHANNEL_ID
    }
}
