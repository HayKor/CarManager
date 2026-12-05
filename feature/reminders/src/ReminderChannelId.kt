package ru.haykor.carmanager.feature.reminders

/**
 * Notification channel used by reminder notifications. The app module creates this channel;
 * the UI reads its importance to tell whether notifications are actually deliverable.
 */
const val REMINDER_CHANNEL_ID = "service_reminders"
