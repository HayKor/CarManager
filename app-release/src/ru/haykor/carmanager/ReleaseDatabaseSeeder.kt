package ru.haykor.carmanager

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import ru.haykor.carmanager.core.common.StartupTask
import ru.haykor.carmanager.core.data.local.dao.ReminderRuleDao
import ru.haykor.carmanager.core.data.local.dao.ServiceCategoryDao
import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderCategoryRuleEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceCategoryEntity
import ru.haykor.carmanager.core.domain.ServiceCategoryId

@Inject
@ContributesIntoSet(AppScope::class)
class ReleaseDatabaseSeeder(private val categoryDao: ServiceCategoryDao, private val ruleDao: ReminderRuleDao) :
    StartupTask {

    override suspend fun run() {
        if (categoryDao.getAll().isEmpty()) {
            categoryDao.insertAll(defaultCategories())
        }
        val categories = categoryDao.getAll().associateBy { it.name }
        ReminderDefaults.categoryRules.forEach { (name, interval) ->
            val category = categories[name] ?: return@forEach
            ruleDao.insertCategoryIfAbsent(
                ReminderCategoryRuleEntity(
                    categoryId = category.id,
                    intervalKm = interval.intervalKm,
                    intervalMonths = interval.intervalMonths,
                    enabled = true
                )
            )
        }
    }

    private fun defaultCategories() = listOf(
        ServiceCategoryEntity(id = ServiceCategoryId.random(), name = "Scheduled Maintenance"),
        ServiceCategoryEntity(id = ServiceCategoryId.random(), name = "Oil Change"),
        ServiceCategoryEntity(id = ServiceCategoryId.random(), name = "Tire Replacement"),
        ServiceCategoryEntity(id = ServiceCategoryId.random(), name = "Brake Service"),
        ServiceCategoryEntity(id = ServiceCategoryId.random(), name = "Repair")
    )
}
