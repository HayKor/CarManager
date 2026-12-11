package ru.haykor.carmanager.core.data.local

import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import ru.haykor.carmanager.core.data.local.dao.AttachmentDao
import ru.haykor.carmanager.core.data.local.dao.CarDao
import ru.haykor.carmanager.core.data.local.dao.ReminderLogDao
import ru.haykor.carmanager.core.data.local.dao.ReminderRuleDao
import ru.haykor.carmanager.core.data.local.dao.ServiceBundleDao
import ru.haykor.carmanager.core.data.local.dao.ServiceCategoryDao
import ru.haykor.carmanager.core.data.local.dao.ServiceRecordDao
import ru.haykor.carmanager.core.data.local.entity.car.CarEntity
import ru.haykor.carmanager.core.data.local.entity.car.CarFtsEntity
import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderCarRuleEntity
import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderCategoryRuleEntity
import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderLogEntity
import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderSnoozeEntity
import ru.haykor.carmanager.core.data.local.entity.service.AttachmentEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceBundleEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceBundleFtsEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceCategoryEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceRecordEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceRecordFtsEntity

@Database(
    entities = [
        CarEntity::class,
        CarFtsEntity::class,
        ServiceRecordEntity::class,
        ServiceRecordFtsEntity::class,
        ServiceBundleEntity::class,
        ServiceBundleFtsEntity::class,
        AttachmentEntity::class,
        ServiceCategoryEntity::class,
        ReminderCategoryRuleEntity::class,
        ReminderCarRuleEntity::class,
        ReminderLogEntity::class,
        ReminderSnoozeEntity::class
    ],
    version = 4,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun carDao(): CarDao
    abstract fun serviceRecordDao(): ServiceRecordDao
    abstract fun serviceBundleDao(): ServiceBundleDao
    abstract fun attachmentDao(): AttachmentDao
    abstract fun serviceCategoryDao(): ServiceCategoryDao
    abstract fun reminderRuleDao(): ReminderRuleDao
    abstract fun reminderLogDao(): ReminderLogDao

    companion object {
        val ATTACHMENT_PARENT_CHECK_CALLBACK: Callback = object : Callback() {
            override suspend fun onCreate(connection: SQLiteConnection) {
                super.onCreate(connection)
                installAttachmentParentTriggers(connection)
            }
        }

        fun installAttachmentParentTriggers(connection: SQLiteConnection) {
            connection.execSQL(
                """
                CREATE TRIGGER IF NOT EXISTS attachments_exclusive_parent_insert
                BEFORE INSERT ON `attachments`
                WHEN NOT ((NEW.`recordId` IS NOT NULL AND NEW.`bundleId` IS NULL)
                       OR (NEW.`recordId` IS NULL AND NEW.`bundleId` IS NOT NULL))
                BEGIN
                    SELECT RAISE(ABORT, 'Attachment must have exactly one parent');
                END
                """.trimIndent()
            )
            connection.execSQL(
                """
                CREATE TRIGGER IF NOT EXISTS attachments_exclusive_parent_update
                BEFORE UPDATE ON `attachments`
                WHEN NOT ((NEW.`recordId` IS NOT NULL AND NEW.`bundleId` IS NULL)
                       OR (NEW.`recordId` IS NULL AND NEW.`bundleId` IS NOT NULL))
                BEGIN
                    SELECT RAISE(ABORT, 'Attachment must have exactly one parent');
                END
                """.trimIndent()
            )
        }
    }
}
