package ru.haykor.carmanager.reminders

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import ru.haykor.carmanager.MainActivity
import ru.haykor.carmanager.appGraph
import ru.haykor.carmanager.core.domain.CarId

class SnoozeWorker(appContext: Context, workerParams: WorkerParameters) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val carId = inputData.getString(MainActivity.EXTRA_CAR_ID) ?: return Result.failure()
        applicationContext.appGraph.reminderSnoozer.snooze(CarId(carId))
        return Result.success()
    }

    companion object {
        fun request(carId: CarId): OneTimeWorkRequest = OneTimeWorkRequestBuilder<SnoozeWorker>()
            .setInputData(workDataOf(MainActivity.EXTRA_CAR_ID to carId.value))
            .build()
    }
}
