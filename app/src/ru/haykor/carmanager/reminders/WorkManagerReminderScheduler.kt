package ru.haykor.carmanager.reminders

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.first
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import ru.haykor.carmanager.core.domain.repository.ReminderRuleRepository
import ru.haykor.carmanager.core.domain.repository.ReminderScheduler
import java.util.concurrent.TimeUnit
import kotlin.time.Clock
import kotlin.time.Instant

@Inject
@ContributesBinding(AppScope::class)
class WorkManagerReminderScheduler(
    private val context: Context,
    private val rules: ReminderRuleRepository,
    private val clock: Clock
) : ReminderScheduler {

    private val manager: WorkManager
        get() = WorkManager.getInstance(context)

    override suspend fun sync() {
        val anyEnabled = rules.observeRules().first().any { it.enabled }
        if (!anyEnabled) {
            manager.cancelUniqueWork(PERIODIC_WORK)
            return
        }
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(
            REPEAT_HOURS,
            TimeUnit.HOURS,
            FLEX_HOURS,
            TimeUnit.HOURS
        )
            .setInitialDelay(
                nextDailyRunDelayMillis(clock.now(), TimeZone.currentSystemDefault()),
                TimeUnit.MILLISECONDS
            )
            .build()
        manager.enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    override fun requestImmediateCheck() {
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(IMMEDIATE_DELAY_SECONDS, TimeUnit.SECONDS)
            .build()
        manager.enqueueUniqueWork(IMMEDIATE_WORK, ExistingWorkPolicy.REPLACE, request)
    }

    private companion object {
        const val PERIODIC_WORK = "reminder-periodic"
        const val IMMEDIATE_WORK = "reminder-immediate"
        const val REPEAT_HOURS = 24L
        const val FLEX_HOURS = 1L
        const val IMMEDIATE_DELAY_SECONDS = 2L
    }
}

fun nextDailyRunDelayMillis(now: Instant, zone: TimeZone, hour: Int = 10): Long {
    val local = now.toLocalDateTime(zone)
    var target = LocalDateTime(local.date, LocalTime(hour, 0)).toInstant(zone)
    if (target <= now) {
        target = LocalDateTime(local.date.plus(1, DateTimeUnit.DAY), LocalTime(hour, 0)).toInstant(zone)
    }
    return (target - now).inWholeMilliseconds
}
