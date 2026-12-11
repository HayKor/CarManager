package ru.haykor.carmanager.core.data.local.di

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import dev.zacsweers.metro.*
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.filesDir
import kotlinx.coroutines.Dispatchers
import ru.haykor.carmanager.core.data.local.AppDatabase
import ru.haykor.carmanager.core.data.local.dao.AttachmentDao
import ru.haykor.carmanager.core.data.local.dao.CarDao
import ru.haykor.carmanager.core.data.local.dao.ReminderLogDao
import ru.haykor.carmanager.core.data.local.dao.ReminderRuleDao
import ru.haykor.carmanager.core.data.local.dao.ServiceBundleDao
import ru.haykor.carmanager.core.data.local.dao.ServiceCategoryDao
import ru.haykor.carmanager.core.data.local.dao.ServiceRecordDao
import ru.haykor.carmanager.core.data.local.migration.MIGRATION_1_2
import ru.haykor.carmanager.core.data.local.migration.MIGRATION_2_3
import ru.haykor.carmanager.core.data.local.migration.MIGRATION_3_4

@ContributesTo(AppScope::class)
interface DatabaseModule {

    @Provides
    @FilesDir
    fun provideFilesDir(): PlatformFile = FileKit.filesDir

    @Provides
    @SingleIn(AppScope::class)
    fun provideAppDatabase(context: Context): AppDatabase {
        val appContext = context.applicationContext
        val dbFile = appContext.getDatabasePath("app.db")
        return Room.databaseBuilder<AppDatabase>(
            context = appContext,
            name = dbFile.absolutePath
        )
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
            .addCallback(AppDatabase.ATTACHMENT_PARENT_CHECK_CALLBACK)
            .build()
    }

    @Provides
    fun provideCarDao(database: AppDatabase): CarDao = database.carDao()

    @Provides
    fun provideServiceRecordDao(database: AppDatabase): ServiceRecordDao = database.serviceRecordDao()

    @Provides
    fun provideServiceBundleDao(database: AppDatabase): ServiceBundleDao = database.serviceBundleDao()

    @Provides
    fun provideAttachmentDao(database: AppDatabase): AttachmentDao = database.attachmentDao()

    @Provides
    fun provideServiceCategoryDao(database: AppDatabase): ServiceCategoryDao = database.serviceCategoryDao()

    @Provides
    fun provideReminderRuleDao(database: AppDatabase): ReminderRuleDao = database.reminderRuleDao()

    @Provides
    fun provideReminderLogDao(database: AppDatabase): ReminderLogDao = database.reminderLogDao()
}

@Qualifier
annotation class FilesDir
