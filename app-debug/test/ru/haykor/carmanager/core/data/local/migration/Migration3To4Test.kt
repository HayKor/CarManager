package ru.haykor.carmanager.core.data.local.migration

import androidx.room3.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteException
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import ru.haykor.carmanager.core.data.local.AppDatabase
import ru.haykor.carmanager.core.data.local.BundledSqliteNative
import ru.haykor.carmanager.core.data.local.entity.service.ServiceBundleEntity
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.model.AttachmentKind
import java.nio.file.Files
import kotlin.io.path.deleteIfExists
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class Migration3To4Test {

    @Before
    fun setUp() {
        BundledSqliteNative.install()
    }

    @Test
    fun migrationPreservesRecordsMigratesLegacyPhotosAndRebuildsFts(): Unit = runBlocking {
        val databaseFile = Files.createTempFile("app-migration-3-4", ".db")
        try {
            BundledSQLiteDriver().open(databaseFile.toString()).use { connection ->
                createV3Schema(connection)
                insertV3Data(connection)
                connection.execSQL("PRAGMA user_version = 3")
            }

            val database = Room.databaseBuilder<AppDatabase>(name = databaseFile.toString())
                .setDriver(BundledSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .addMigrations(MIGRATION_3_4)
                .build()

            try {
                val withPhoto = database.serviceRecordDao()
                    .observeWithCategory(ServiceRecordId("record-with-photo"))
                    .first()
                assertNotNull(withPhoto)
                assertEquals("Engine oil change", withPhoto.record.note)
                assertEquals(1, withPhoto.attachments.size)
                val migratedAttachment = withPhoto.attachments.single()
                assertEquals("photo/legacy.png", migratedAttachment.relativePath)
                assertEquals("legacy.png", migratedAttachment.displayName)
                assertEquals("image/png", migratedAttachment.mimeType)
                assertEquals(AttachmentKind.IMAGE, migratedAttachment.kind)
                assertEquals(0, migratedAttachment.sortOrder)

                val withoutPhoto = database.serviceRecordDao()
                    .observeWithCategory(ServiceRecordId("record-no-photo"))
                    .first()
                assertNotNull(withoutPhoto)
                assertTrue(withoutPhoto.attachments.isEmpty())

                // Reminder logs must survive the service_records table rebuild
                val logs = database.reminderLogDao().getAllLogs().filter { it.carId == CarId("car-1") }
                assertEquals(1, logs.size)
                assertEquals(ServiceRecordId("record-with-photo"), logs.single().anchorRecordId)

                // Existing records_fts matches preserved notes
                val recordMatches = database.carDao().searchCarsAndRecords(
                    t1 = "oil*",
                    t2 = null,
                    t3 = null,
                    t4 = null,
                    noCars = 1,
                    carIds = emptyList(),
                    noCats = 1,
                    categories = emptyList(),
                    from = null,
                    to = null
                ).first()
                assertEquals(listOf(ServiceRecordId("record-with-photo")), recordMatches.map { it.recordId })

                // bundles_fts matches newly inserted bundles
                database.serviceBundleDao().insertBundle(
                    ServiceBundleEntity(
                        id = ServiceBundleId("bundle-1"),
                        carId = CarId("car-1"),
                        title = "Winterization",
                        date = 300L,
                        atMileage = 20_000L,
                        note = "Coolant flush",
                        totalPriceOverride = null,
                        createdAt = 300L,
                        updatedAt = 300L
                    )
                )
                val bundleMatches = database.serviceBundleDao().searchBundles(
                    t1 = "winter*",
                    t2 = null,
                    t3 = null,
                    t4 = null,
                    noCars = 1,
                    carIds = emptyList(),
                    noCats = 1,
                    categories = emptyList(),
                    from = null,
                    to = null
                ).first()
                assertEquals(listOf(ServiceBundleId("bundle-1")), bundleMatches.map { it.bundle.id })
            } finally {
                database.close()
            }

            // Verify exclusive parent CHECK constraint directly on SQLite connection
            BundledSQLiteDriver().open(databaseFile.toString()).use { connection ->
                assertFailsWith<SQLiteException> {
                    connection.execSQL(
                        """
                        INSERT INTO attachments (
                            id, recordId, bundleId, sortOrder, kind, mimeType, displayName, sizeBytes, relativePath, createdAt
                        ) VALUES ('bad-both-null', NULL, NULL, 0, 'IMAGE', 'image/jpeg', 'a.jpg', 0, 'photo/a.jpg', 1)
                        """.trimIndent()
                    )
                }
                assertFailsWith<SQLiteException> {
                    connection.execSQL(
                        """
                        INSERT INTO attachments (
                            id, recordId, bundleId, sortOrder, kind, mimeType, displayName, sizeBytes, relativePath, createdAt
                        ) VALUES (
                            'bad-both-set', 'record-with-photo', 'bundle-1', 0, 'IMAGE',
                            'image/jpeg', 'a.jpg', 0, 'photo/a.jpg', 1
                        )
                        """.trimIndent()
                    )
                }
            }
        } finally {
            databaseFile.deleteIfExists()
        }
    }

    private fun createV3Schema(connection: SQLiteConnection) {
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `cars` (
                `id` TEXT NOT NULL, `brand` TEXT NOT NULL, `model` TEXT NOT NULL, `year` INTEGER NOT NULL,
                `note` TEXT, `vin` TEXT, `plateCountry` TEXT, `plate` TEXT, `mileage` INTEGER NOT NULL,
                `photoUri` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL,
                `mileageUpdatedAt` INTEGER, PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        connection.execSQL(
            "CREATE VIRTUAL TABLE IF NOT EXISTS `cars_fts` USING FTS5(`brand`, `model`, `plate`, `note`, tokenize=`unicode61`, content=`cars`)"
        )
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `service_categories` (
                `id` TEXT NOT NULL, `name` TEXT NOT NULL, PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `service_records` (
                `id` TEXT NOT NULL, `carId` TEXT NOT NULL, `atMileage` INTEGER NOT NULL, `price` INTEGER,
                `categoryId` TEXT NOT NULL, `note` TEXT, `photoUri` TEXT, `date` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `nextDueKm` INTEGER,
                `nextDueDate` INTEGER, PRIMARY KEY(`id`),
                FOREIGN KEY(`carId`) REFERENCES `cars`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(`categoryId`) REFERENCES `service_categories`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
            )
            """.trimIndent()
        )
        connection.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_service_records_carId` ON `service_records` (`carId`)"
        )
        connection.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_service_records_categoryId` ON `service_records` (`categoryId`)"
        )
        connection.execSQL(
            "CREATE VIRTUAL TABLE IF NOT EXISTS `records_fts` USING FTS5(`note`, tokenize=`unicode61`, content=`service_records`)"
        )
        connection.execSQL(
            "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_records_fts_BEFORE_UPDATE BEFORE UPDATE ON `service_records` BEGIN DELETE FROM `records_fts` WHERE `rowid`=OLD.`rowid`; END"
        )
        connection.execSQL(
            "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_records_fts_BEFORE_DELETE BEFORE DELETE ON `service_records` BEGIN DELETE FROM `records_fts` WHERE `rowid`=OLD.`rowid`; END"
        )
        connection.execSQL(
            "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_records_fts_AFTER_UPDATE AFTER UPDATE ON `service_records` BEGIN INSERT INTO `records_fts`(`rowid`, `note`) VALUES (NEW.`rowid`, NEW.`note`); END"
        )
        connection.execSQL(
            "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_records_fts_AFTER_INSERT AFTER INSERT ON `service_records` BEGIN INSERT INTO `records_fts`(`rowid`, `note`) VALUES (NEW.`rowid`, NEW.`note`); END"
        )
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `reminder_category_rules` (
                `categoryId` TEXT NOT NULL, `intervalKm` INTEGER, `intervalMonths` INTEGER, `enabled` INTEGER NOT NULL,
                PRIMARY KEY(`categoryId`),
                FOREIGN KEY(`categoryId`) REFERENCES `service_categories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `reminder_car_rules` (
                `carId` TEXT NOT NULL, `categoryId` TEXT NOT NULL, `intervalKm` INTEGER, `intervalMonths` INTEGER,
                `enabled` INTEGER NOT NULL, PRIMARY KEY(`carId`, `categoryId`),
                FOREIGN KEY(`carId`) REFERENCES `cars`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(`categoryId`) REFERENCES `service_categories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        connection.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_reminder_car_rules_categoryId` ON `reminder_car_rules` (`categoryId`)"
        )
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `reminder_logs` (
                `carId` TEXT NOT NULL, `categoryId` TEXT NOT NULL, `anchorRecordId` TEXT NOT NULL,
                `lastLevel` TEXT NOT NULL, PRIMARY KEY(`carId`, `categoryId`),
                FOREIGN KEY(`carId`) REFERENCES `cars`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(`categoryId`) REFERENCES `service_categories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(`anchorRecordId`) REFERENCES `service_records`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        connection.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_reminder_logs_categoryId` ON `reminder_logs` (`categoryId`)"
        )
        connection.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_reminder_logs_anchorRecordId` ON `reminder_logs` (`anchorRecordId`)"
        )
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `reminder_snoozes` (
                `carId` TEXT NOT NULL, `until` INTEGER NOT NULL, PRIMARY KEY(`carId`),
                FOREIGN KEY(`carId`) REFERENCES `cars`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
    }

    private fun insertV3Data(connection: SQLiteConnection) {
        connection.execSQL("INSERT INTO `service_categories` (`id`, `name`) VALUES ('cat-1', 'Oil Change')")
        connection.execSQL(
            """
            INSERT INTO `cars` (`id`, `brand`, `model`, `year`, `note`, `vin`, `plateCountry`, `plate`, `mileage`, `photoUri`, `createdAt`, `updatedAt`, `mileageUpdatedAt`)
            VALUES ('car-1', 'Toyota', 'Camry', 2020, NULL, NULL, NULL, NULL, 20000, NULL, 1, 1, 100)
            """.trimIndent()
        )
        connection.execSQL(
            """
            INSERT INTO `service_records` (`id`, `carId`, `atMileage`, `price`, `categoryId`, `note`, `photoUri`, `date`, `createdAt`, `updatedAt`, `nextDueKm`, `nextDueDate`)
            VALUES
                ('record-with-photo', 'car-1', 10000, 3000, 'cat-1', 'Engine oil change', 'photo/legacy.png', 100, 10, 10, NULL, NULL),
                ('record-no-photo', 'car-1', 15000, 2000, 'cat-1', 'Brake inspection', NULL, 200, 20, 20, NULL, NULL)
            """.trimIndent()
        )
        connection.execSQL(
            """
            INSERT INTO `reminder_logs` (`carId`, `categoryId`, `anchorRecordId`, `lastLevel`)
            VALUES ('car-1', 'cat-1', 'record-with-photo', 'OK')
            """.trimIndent()
        )
    }
}
