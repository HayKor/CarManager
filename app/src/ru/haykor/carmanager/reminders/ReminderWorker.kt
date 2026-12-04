package ru.haykor.carmanager.reminders

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import ru.haykor.carmanager.appGraph

class ReminderWorker(appContext: Context, workerParams: WorkerParameters) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = if (applicationContext.appGraph.reminderRunner.run()) {
        Result.success()
    } else {
        Result.retry()
    }
}
