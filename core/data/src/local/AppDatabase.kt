package ru.haykor.carmanager.core.data.local

import androidx.room3.Database
import androidx.room3.RoomDatabase
import ru.haykor.carmanager.core.data.local.dao.CarDao
import ru.haykor.carmanager.core.data.local.dao.ReminderLogDao
import ru.haykor.carmanager.core.data.local.dao.ReminderRuleDao
import ru.haykor.carmanager.core.data.local.dao.ServiceCategoryDao
import ru.haykor.carmanager.core.data.local.dao.ServiceRecordDao
import ru.haykor.carmanager.core.data.local.entity.car.CarEntity
import ru.haykor.carmanager.core.data.local.entity.car.CarFtsEntity
import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderCarRuleEntity
import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderCategoryRuleEntity
import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderLogEntity
import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderSnoozeEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceCategoryEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceRecordEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceRecordFtsEntity

@Database(
    entities = [
        CarEntity::class,
        CarFtsEntity::class,
        ServiceRecordEntity::class,
        ServiceRecordFtsEntity::class,
        ServiceCategoryEntity::class,
        ReminderCategoryRuleEntity::class,
        ReminderCarRuleEntity::class,
        ReminderLogEntity::class,
        ReminderSnoozeEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun carDao(): CarDao
    abstract fun serviceRecordDao(): ServiceRecordDao
    abstract fun serviceCategoryDao(): ServiceCategoryDao
    abstract fun reminderRuleDao(): ReminderRuleDao
    abstract fun reminderLogDao(): ReminderLogDao
}
