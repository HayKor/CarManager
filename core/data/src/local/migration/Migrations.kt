package ru.haykor.carmanager.core.data.local.migration

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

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
