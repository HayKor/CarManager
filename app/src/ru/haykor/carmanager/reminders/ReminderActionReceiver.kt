package ru.haykor.carmanager.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.WorkManager
import ru.haykor.carmanager.MainActivity
import ru.haykor.carmanager.core.domain.CarId

class ReminderActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_SNOOZE) return
        val carId = intent.getStringExtra(MainActivity.EXTRA_CAR_ID) ?: return
        WorkManager.getInstance(context).enqueue(SnoozeWorker.request(CarId(carId)))
    }

    companion object {
        const val ACTION_SNOOZE = "ru.haykor.carmanager.action.SNOOZE_REMINDER"
    }
}
