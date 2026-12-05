package ru.haykor.carmanager.feature.reminders.component

import kotlin.coroutines.cancellation.CancellationException

/**
 * Runs a post-save scheduling call that is best-effort: the rule is already persisted, so scheduling
 * trouble must never freeze the editor. Coroutine cancellation is not a scheduling failure and is rethrown.
 */
internal suspend fun scheduleBestEffort(block: suspend () -> Unit) {
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // Best-effort by contract; the next startup/rule change re-syncs.
    }
}
