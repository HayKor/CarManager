package ru.haykor.carmanager.core.domain.fixtures

import ru.haykor.carmanager.core.domain.repository.ReminderScheduler

internal class FakeReminderScheduler : ReminderScheduler {

    var syncCalls = 0
        private set

    var immediateChecks = 0
        private set

    override suspend fun sync() {
        syncCalls++
    }

    override fun requestImmediateCheck() {
        immediateChecks++
    }
}
