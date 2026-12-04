package ru.haykor.carmanager.core.domain.fixtures

import ru.haykor.carmanager.core.domain.repository.ReminderScheduler

internal class FakeReminderScheduler : ReminderScheduler {

    var syncCalls = 0
        private set

    var immediateChecks = 0
        private set

    var syncError: Throwable? = null
    var immediateCheckError: Throwable? = null

    override suspend fun sync() {
        syncCalls++
        syncError?.let { throw it }
    }

    override fun requestImmediateCheck() {
        immediateChecks++
        immediateCheckError?.let { throw it }
    }
}
