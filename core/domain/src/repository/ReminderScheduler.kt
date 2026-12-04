package ru.haykor.carmanager.core.domain.repository

interface ReminderScheduler {

    suspend fun sync()

    fun requestImmediateCheck()
}
