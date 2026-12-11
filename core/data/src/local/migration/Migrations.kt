package ru.haykor.carmanager.core.data.local.migration

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import ru.haykor.carmanager.core.data.local.AppDatabase
import kotlin.uuid.Uuid

private const val CREATE_RECORDS_FTS =
    "CREATE VIRTUAL TABLE IF NOT EXISTS `records_fts` USING FTS5(`note`, tokenize=`unicode61`, " +
        "content=`service_records`)"

private const val CREATE_RECORDS_FTS_BEFORE_UPDATE_TRIGGER =
    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_records_fts_BEFORE_UPDATE " +
        "BEFORE UPDATE ON `service_records` BEGIN DELETE FROM `records_fts` " +
        "WHERE `rowid`=OLD.`rowid`; END"

private const val CREATE_RECORDS_FTS_BEFORE_DELETE_TRIGGER =
    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_records_fts_BEFORE_DELETE " +
        "BEFORE DELETE ON `service_records` BEGIN DELETE FROM `records_fts` " +
        "WHERE `rowid`=OLD.`rowid`; END"

private const val CREATE_RECORDS_FTS_AFTER_UPDATE_TRIGGER =
    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_records_fts_AFTER_UPDATE " +
        "AFTER UPDATE ON `service_records` BEGIN INSERT INTO `records_fts`(`rowid`, `note`) " +
        "VALUES (NEW.`rowid`, NEW.`note`); END"

private const val CREATE_RECORDS_FTS_AFTER_INSERT_TRIGGER =
    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_records_fts_AFTER_INSERT " +
        "AFTER INSERT ON `service_records` BEGIN INSERT INTO `records_fts`(`rowid`, `note`) " +
        "VALUES (NEW.`rowid`, NEW.`note`); END"

private const val REBUILD_RECORDS_FTS = "INSERT INTO `records_fts`(`records_fts`) VALUES('rebuild')"

private const val ADD_CARS_MILEAGE_UPDATED_AT =
    "ALTER TABLE `cars` ADD COLUMN `mileageUpdatedAt` INTEGER"

private const val ADD_RECORDS_NEXT_DUE_KM =
    "ALTER TABLE `service_records` ADD COLUMN `nextDueKm` INTEGER"

private const val ADD_RECORDS_NEXT_DUE_DATE =
    "ALTER TABLE `service_records` ADD COLUMN `nextDueDate` INTEGER"

private const val CREATE_REMINDER_CATEGORY_RULES =
    "CREATE TABLE IF NOT EXISTS `reminder_category_rules` (`categoryId` TEXT NOT NULL, " +
        "`intervalKm` INTEGER, `intervalMonths` INTEGER, `enabled` INTEGER NOT NULL, " +
        "PRIMARY KEY(`categoryId`), FOREIGN KEY(`categoryId`) REFERENCES `service_categories`(`id`) " +
        "ON UPDATE NO ACTION ON DELETE CASCADE )"

private const val CREATE_REMINDER_CAR_RULES =
    "CREATE TABLE IF NOT EXISTS `reminder_car_rules` (`carId` TEXT NOT NULL, " +
        "`categoryId` TEXT NOT NULL, `intervalKm` INTEGER, `intervalMonths` INTEGER, " +
        "`enabled` INTEGER NOT NULL, PRIMARY KEY(`carId`, `categoryId`), " +
        "FOREIGN KEY(`carId`) REFERENCES `cars`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
        "FOREIGN KEY(`categoryId`) REFERENCES `service_categories`(`id`) " +
        "ON UPDATE NO ACTION ON DELETE CASCADE )"

private const val CREATE_REMINDER_CAR_RULES_CATEGORY_INDEX =
    "CREATE INDEX IF NOT EXISTS `index_reminder_car_rules_categoryId` " +
        "ON `reminder_car_rules` (`categoryId`)"

private const val CREATE_REMINDER_LOGS =
    "CREATE TABLE IF NOT EXISTS `reminder_logs` (`carId` TEXT NOT NULL, " +
        "`categoryId` TEXT NOT NULL, `anchorRecordId` TEXT NOT NULL, `lastLevel` TEXT NOT NULL, " +
        "PRIMARY KEY(`carId`, `categoryId`), " +
        "FOREIGN KEY(`carId`) REFERENCES `cars`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
        "FOREIGN KEY(`categoryId`) REFERENCES `service_categories`(`id`) " +
        "ON UPDATE NO ACTION ON DELETE CASCADE , " +
        "FOREIGN KEY(`anchorRecordId`) REFERENCES `service_records`(`id`) " +
        "ON UPDATE NO ACTION ON DELETE CASCADE )"

private const val CREATE_REMINDER_LOGS_CATEGORY_INDEX =
    "CREATE INDEX IF NOT EXISTS `index_reminder_logs_categoryId` ON `reminder_logs` (`categoryId`)"

private const val CREATE_REMINDER_LOGS_ANCHOR_INDEX =
    "CREATE INDEX IF NOT EXISTS `index_reminder_logs_anchorRecordId` ON `reminder_logs` (`anchorRecordId`)"

private const val CREATE_REMINDER_SNOOZES =
    "CREATE TABLE IF NOT EXISTS `reminder_snoozes` (`carId` TEXT NOT NULL, `until` INTEGER NOT NULL, " +
        "PRIMARY KEY(`carId`), FOREIGN KEY(`carId`) REFERENCES `cars`(`id`) " +
        "ON UPDATE NO ACTION ON DELETE CASCADE )"

private const val BACKFILL_CARS_MILEAGE_UPDATED_AT =
    "UPDATE `cars` SET `mileageUpdatedAt` = " +
        "(SELECT MAX(`date`) FROM `service_records` WHERE `service_records`.`carId` = `cars`.`id`)"

val MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(CREATE_RECORDS_FTS)
        connection.execSQL(CREATE_RECORDS_FTS_BEFORE_UPDATE_TRIGGER)
        connection.execSQL(CREATE_RECORDS_FTS_BEFORE_DELETE_TRIGGER)
        connection.execSQL(CREATE_RECORDS_FTS_AFTER_UPDATE_TRIGGER)
        connection.execSQL(CREATE_RECORDS_FTS_AFTER_INSERT_TRIGGER)
        connection.execSQL(REBUILD_RECORDS_FTS)
    }
}

val MIGRATION_2_3: Migration = object : Migration(2, 3) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(ADD_CARS_MILEAGE_UPDATED_AT)
        connection.execSQL(ADD_RECORDS_NEXT_DUE_KM)
        connection.execSQL(ADD_RECORDS_NEXT_DUE_DATE)
        connection.execSQL(CREATE_REMINDER_CATEGORY_RULES)
        connection.execSQL(CREATE_REMINDER_CAR_RULES)
        connection.execSQL(CREATE_REMINDER_CAR_RULES_CATEGORY_INDEX)
        connection.execSQL(CREATE_REMINDER_LOGS)
        connection.execSQL(CREATE_REMINDER_LOGS_CATEGORY_INDEX)
        connection.execSQL(CREATE_REMINDER_LOGS_ANCHOR_INDEX)
        connection.execSQL(CREATE_REMINDER_SNOOZES)
        connection.execSQL(BACKFILL_CARS_MILEAGE_UPDATED_AT)
    }
}

private const val CREATE_SERVICE_BUNDLES =
    "CREATE TABLE IF NOT EXISTS `service_bundles` (`id` TEXT NOT NULL, `carId` TEXT NOT NULL, " +
        "`title` TEXT, `date` INTEGER NOT NULL, `atMileage` INTEGER NOT NULL, `note` TEXT, " +
        "`totalPriceOverride` INTEGER, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
        "PRIMARY KEY(`id`), FOREIGN KEY(`carId`) REFERENCES `cars`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"

private const val CREATE_SERVICE_BUNDLES_CAR_INDEX =
    "CREATE INDEX IF NOT EXISTS `index_service_bundles_carId` ON `service_bundles` (`carId`)"

private const val CREATE_BUNDLES_FTS =
    "CREATE VIRTUAL TABLE IF NOT EXISTS `bundles_fts` USING FTS5(`title`, `note`, tokenize=`unicode61`, " +
        "content=`service_bundles`)"

private const val CREATE_BUNDLES_FTS_BEFORE_UPDATE_TRIGGER =
    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_bundles_fts_BEFORE_UPDATE " +
        "BEFORE UPDATE ON `service_bundles` BEGIN DELETE FROM `bundles_fts` WHERE `rowid`=OLD.`rowid`; END"

private const val CREATE_BUNDLES_FTS_BEFORE_DELETE_TRIGGER =
    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_bundles_fts_BEFORE_DELETE " +
        "BEFORE DELETE ON `service_bundles` BEGIN DELETE FROM `bundles_fts` WHERE `rowid`=OLD.`rowid`; END"

private const val CREATE_BUNDLES_FTS_AFTER_UPDATE_TRIGGER =
    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_bundles_fts_AFTER_UPDATE " +
        "AFTER UPDATE ON `service_bundles` BEGIN INSERT INTO `bundles_fts`(`rowid`, `title`, `note`) " +
        "VALUES (NEW.`rowid`, NEW.`title`, NEW.`note`); END"

private const val CREATE_BUNDLES_FTS_AFTER_INSERT_TRIGGER =
    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_bundles_fts_AFTER_INSERT " +
        "AFTER INSERT ON `service_bundles` BEGIN INSERT INTO `bundles_fts`(`rowid`, `title`, `note`) " +
        "VALUES (NEW.`rowid`, NEW.`title`, NEW.`note`); END"

private const val CREATE_ATTACHMENTS =
    "CREATE TABLE IF NOT EXISTS `attachments` (`id` TEXT NOT NULL, `recordId` TEXT, `bundleId` TEXT, " +
        "`sortOrder` INTEGER NOT NULL, `kind` TEXT NOT NULL, `mimeType` TEXT NOT NULL, " +
        "`displayName` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `relativePath` TEXT NOT NULL, " +
        "`createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
        "FOREIGN KEY(`recordId`) REFERENCES `service_records`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
        "FOREIGN KEY(`bundleId`) REFERENCES `service_bundles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
        "CHECK((`recordId` IS NOT NULL AND `bundleId` IS NULL) OR (`recordId` IS NULL AND `bundleId` IS NOT NULL)))"

private const val CREATE_ATTACHMENTS_RECORD_INDEX =
    "CREATE INDEX IF NOT EXISTS `index_attachments_recordId` ON `attachments` (`recordId`)"

private const val CREATE_ATTACHMENTS_BUNDLE_INDEX =
    "CREATE INDEX IF NOT EXISTS `index_attachments_bundleId` ON `attachments` (`bundleId`)"

private const val CREATE_SERVICE_RECORDS_NEW =
    "CREATE TABLE IF NOT EXISTS `service_records_new` (`id` TEXT NOT NULL, `carId` TEXT NOT NULL, " +
        "`atMileage` INTEGER NOT NULL, `price` INTEGER, `categoryId` TEXT NOT NULL, `note` TEXT, " +
        "`date` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
        "`nextDueKm` INTEGER, `nextDueDate` INTEGER, `bundleId` TEXT, PRIMARY KEY(`id`), " +
        "FOREIGN KEY(`carId`) REFERENCES `cars`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
        "FOREIGN KEY(`categoryId`) REFERENCES `service_categories`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , " +
        "FOREIGN KEY(`bundleId`) REFERENCES `service_bundles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"

private const val CREATE_SERVICE_RECORDS_CAR_INDEX =
    "CREATE INDEX IF NOT EXISTS `index_service_records_carId` ON `service_records` (`carId`)"

private const val CREATE_SERVICE_RECORDS_CATEGORY_INDEX =
    "CREATE INDEX IF NOT EXISTS `index_service_records_categoryId` ON `service_records` (`categoryId`)"

private const val CREATE_SERVICE_RECORDS_BUNDLE_INDEX =
    "CREATE INDEX IF NOT EXISTS `index_service_records_bundleId` ON `service_records` (`bundleId`)"

private data class LegacyPhotoRow(val recordId: String, val photoUri: String, val createdAt: Long)

val MIGRATION_3_4: Migration = object : Migration(3, 4) {
    override suspend fun migrate(connection: SQLiteConnection) {
        val legacyPhotos = connection.prepare(
            "SELECT `id`, `photoUri`, `createdAt` FROM `service_records` WHERE `photoUri` IS NOT NULL"
        ).use { statement ->
            buildList {
                while (statement.step()) {
                    add(
                        LegacyPhotoRow(
                            recordId = statement.getText(0),
                            photoUri = statement.getText(1),
                            createdAt = statement.getLong(2)
                        )
                    )
                }
            }
        }

        connection.execSQL(CREATE_SERVICE_BUNDLES)
        connection.execSQL(CREATE_SERVICE_BUNDLES_CAR_INDEX)
        connection.execSQL(CREATE_BUNDLES_FTS)
        connection.execSQL(CREATE_BUNDLES_FTS_BEFORE_UPDATE_TRIGGER)
        connection.execSQL(CREATE_BUNDLES_FTS_BEFORE_DELETE_TRIGGER)
        connection.execSQL(CREATE_BUNDLES_FTS_AFTER_UPDATE_TRIGGER)
        connection.execSQL(CREATE_BUNDLES_FTS_AFTER_INSERT_TRIGGER)

        connection.execSQL(CREATE_ATTACHMENTS)
        connection.execSQL(CREATE_ATTACHMENTS_RECORD_INDEX)
        connection.execSQL(CREATE_ATTACHMENTS_BUNDLE_INDEX)
        AppDatabase.installAttachmentParentTriggers(connection)

        connection.execSQL("CREATE TEMP TABLE `_tmp_reminder_logs` AS SELECT * FROM `reminder_logs`")
        connection.execSQL("DELETE FROM `reminder_logs`")

        connection.execSQL("DROP TRIGGER IF EXISTS room_fts_content_sync_records_fts_BEFORE_UPDATE")
        connection.execSQL("DROP TRIGGER IF EXISTS room_fts_content_sync_records_fts_BEFORE_DELETE")
        connection.execSQL("DROP TRIGGER IF EXISTS room_fts_content_sync_records_fts_AFTER_UPDATE")
        connection.execSQL("DROP TRIGGER IF EXISTS room_fts_content_sync_records_fts_AFTER_INSERT")

        connection.execSQL(CREATE_SERVICE_RECORDS_NEW)
        connection.execSQL(
            """
            INSERT INTO `service_records_new` (
                `id`, `carId`, `atMileage`, `price`, `categoryId`, `note`,
                `date`, `createdAt`, `updatedAt`, `nextDueKm`, `nextDueDate`, `bundleId`
            )
            SELECT
                `id`, `carId`, `atMileage`, `price`, `categoryId`, `note`,
                `date`, `createdAt`, `updatedAt`, `nextDueKm`, `nextDueDate`, NULL
            FROM `service_records`
            """.trimIndent()
        )
        connection.execSQL("DROP TABLE `service_records`")
        connection.execSQL("ALTER TABLE `service_records_new` RENAME TO `service_records`")

        connection.execSQL(CREATE_SERVICE_RECORDS_CAR_INDEX)
        connection.execSQL(CREATE_SERVICE_RECORDS_CATEGORY_INDEX)
        connection.execSQL(CREATE_SERVICE_RECORDS_BUNDLE_INDEX)

        connection.execSQL(CREATE_RECORDS_FTS_BEFORE_UPDATE_TRIGGER)
        connection.execSQL(CREATE_RECORDS_FTS_BEFORE_DELETE_TRIGGER)
        connection.execSQL(CREATE_RECORDS_FTS_AFTER_UPDATE_TRIGGER)
        connection.execSQL(CREATE_RECORDS_FTS_AFTER_INSERT_TRIGGER)
        connection.execSQL(REBUILD_RECORDS_FTS)

        connection.execSQL("INSERT INTO `reminder_logs` SELECT * FROM `_tmp_reminder_logs`")
        connection.execSQL("DROP TABLE `_tmp_reminder_logs`")

        for (legacy in legacyPhotos) {
            val displayName = legacy.photoUri.substringAfterLast('/').ifBlank { "photo.jpg" }
            val mimeType = inferImageMimeType(legacy.photoUri)
            connection.prepare(
                """
                INSERT INTO `attachments` (
                    `id`, `recordId`, `bundleId`, `sortOrder`, `kind`,
                    `mimeType`, `displayName`, `sizeBytes`, `relativePath`, `createdAt`
                ) VALUES (?, ?, NULL, 0, 'IMAGE', ?, ?, 0, ?, ?)
                """.trimIndent()
            ).use { stmt ->
                stmt.bindText(1, Uuid.random().toString())
                stmt.bindText(2, legacy.recordId)
                stmt.bindText(3, mimeType)
                stmt.bindText(4, displayName)
                stmt.bindText(5, legacy.photoUri)
                stmt.bindLong(6, legacy.createdAt)
                stmt.step()
            }
        }
    }

    private fun inferImageMimeType(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "heic", "heif" -> "image/heic"
        else -> "image/jpeg"
    }
}
