package ru.haykor.carmanager.core.data.mapper

import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderCarRuleEntity
import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderCategoryRuleEntity
import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderLogEntity
import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderSnoozeEntity
import ru.haykor.carmanager.core.domain.model.ReminderLevel
import ru.haykor.carmanager.core.domain.model.ReminderLog
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.model.ReminderSnooze

fun ReminderCategoryRuleEntity.toDomain() = ReminderRule(
    categoryId = categoryId,
    carId = null,
    intervalKm = intervalKm,
    intervalMonths = intervalMonths,
    enabled = enabled
)

fun ReminderCarRuleEntity.toDomain() = ReminderRule(
    categoryId = categoryId,
    carId = carId,
    intervalKm = intervalKm,
    intervalMonths = intervalMonths,
    enabled = enabled
)

fun ReminderLogEntity.toDomain() = ReminderLog(
    carId = carId,
    categoryId = categoryId,
    anchorRecordId = anchorRecordId,
    lastLevel = ReminderLevel.entries.firstOrNull { it.name == lastLevel } ?: ReminderLevel.OK
)

fun ReminderLog.toEntity() = ReminderLogEntity(
    carId = carId,
    categoryId = categoryId,
    anchorRecordId = anchorRecordId,
    lastLevel = lastLevel.name
)

fun ReminderSnoozeEntity.toDomain() = ReminderSnooze(carId = carId, until = until)

fun ReminderSnooze.toEntity() = ReminderSnoozeEntity(carId = carId, until = until)
