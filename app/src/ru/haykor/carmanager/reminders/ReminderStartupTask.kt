package ru.haykor.carmanager.reminders

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import ru.haykor.carmanager.core.common.StartupTask
import ru.haykor.carmanager.core.domain.repository.ReminderScheduler

@Inject
@ContributesIntoSet(AppScope::class)
class ReminderStartupTask(private val channel: ReminderChannel, private val scheduler: ReminderScheduler) :
    StartupTask {

    override suspend fun run() {
        channel.ensureChannel()
        runCatching { scheduler.sync() }
    }
}
