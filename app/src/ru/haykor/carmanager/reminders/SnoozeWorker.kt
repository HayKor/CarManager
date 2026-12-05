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
import ru.haykor.carmanager.core.result.DataResult

class SnoozeWorker(appContext: Context, workerParams: WorkerParameters) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val carId = inputData.getString(MainActivity.EXTRA_CAR_ID) ?: return Result.failure()
        return when (applicationContext.appGraph.reminderSnoozer.snooze(CarId(carId))) {
            is DataResult.Success -> Result.success()
            is DataResult.Failure -> Result.failure()
        }
    }

    companion object {
        fun request(carId: CarId): OneTimeWorkRequest = OneTimeWorkRequestBuilder<SnoozeWorker>()
            .setInputData(workDataOf(MainActivity.EXTRA_CAR_ID to carId.value))
            .build()
    }
}
