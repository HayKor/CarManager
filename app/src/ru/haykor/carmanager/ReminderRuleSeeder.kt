package ru.haykor.carmanager

import ru.haykor.carmanager.core.data.local.dao.ReminderRuleDao
import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderCategoryRuleEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceCategoryEntity

/**
 * Prefills the default category intervals but keeps every rule disabled until the user opts in.
 * Existing rules are left untouched by the IGNORE insert.
 */
suspend fun seedDefaultReminderRules(ruleDao: ReminderRuleDao, categories: Map<String, ServiceCategoryEntity>) {
    ReminderDefaults.categoryRules.forEach { (name, interval) ->
        val category = categories[name] ?: return@forEach
        ruleDao.insertCategoryIfAbsent(
            ReminderCategoryRuleEntity(
                categoryId = category.id,
                intervalKm = interval.intervalKm,
                intervalMonths = interval.intervalMonths,
                enabled = false
            )
        )
    }
}
