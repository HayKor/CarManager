package ru.haykor.carmanager.core.data.local.migration

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import org.junit.Before
import org.junit.Test
import ru.haykor.carmanager.core.data.local.BundledSqliteNative
import java.nio.file.Files
import kotlin.io.path.deleteIfExists
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class Migration2To3Test {

    @Before
    fun setUp() {
        BundledSqliteNative.install()
    }

    @Test
    fun migrationAddsReminderSchemaAndBackfillsMileageDates() = runBlocking {
        val databaseFile = Files.createTempFile("app-migration-2-3", ".db")
        try {
            BundledSQLiteDriver().open(databaseFile.toString()).use { connection ->
                createV2Schema(connection)
                insertV2Data(connection)

                MIGRATION_2_3.migrate(connection)

                assertTrue("mileageUpdatedAt" in columnNames(connection, "cars"))
                assertTrue(
                    columnNames(connection, "service_records").containsAll(listOf("nextDueKm", "nextDueDate"))
                )
                listOf(
                    "reminder_category_rules",
                    "reminder_car_rules",
                    "reminder_logs",
                    "reminder_snoozes"
                ).forEach { table ->
                    assertTrue(tableExists(connection, table), "Missing table $table")
                }

                assertEquals(
                    date(2026, 3, 1),
                    longOrNull(connection, "SELECT mileageUpdatedAt FROM cars WHERE id = 'car-1'")
                )
                assertNull(longOrNull(connection, "SELECT mileageUpdatedAt FROM cars WHERE id = 'car-2'"))
                assertNull(longOrNull(connection, "SELECT nextDueKm FROM service_records WHERE id = 'record-1'"))
                assertNull(longOrNull(connection, "SELECT nextDueDate FROM service_records WHERE id = 'record-2'"))

                connection.execSQL("PRAGMA foreign_keys = ON")
                connection.execSQL(
                    """
                    INSERT INTO reminder_logs (carId, categoryId, anchorRecordId, lastLevel)
                    VALUES ('car-1', 'category-1', 'record-1', 'SOON')
                    """.trimIndent()
                )
                connection.execSQL(
                    """
                    INSERT INTO reminder_car_rules (carId, categoryId, intervalKm, intervalMonths, enabled)
                    VALUES ('car-1', 'category-1', 10000, 6, 1)
                    """.trimIndent()
                )
                connection.execSQL("INSERT INTO reminder_snoozes (carId, until) VALUES ('car-1', 123)")

                connection.execSQL("DELETE FROM service_records WHERE id = 'record-1'")

                assertEquals(0L, count(connection, "reminder_logs"))

                connection.execSQL("DELETE FROM cars WHERE id = 'car-1'")

                assertEquals(0L, count(connection, "reminder_car_rules"))
                assertEquals(0L, count(connection, "reminder_snoozes"))
            }
        } finally {
            databaseFile.deleteIfExists()
        }
    }

    private fun createV2Schema(connection: SQLiteConnection) {
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `cars` (
                `id` TEXT NOT NULL,
                `brand` TEXT NOT NULL,
                `model` TEXT NOT NULL,
                `year` INTEGER NOT NULL,
                `note` TEXT,
                `vin` TEXT,
                `plateCountry` TEXT,
                `plate` TEXT,
                `mileage` INTEGER NOT NULL,
                `photoUri` TEXT,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `service_categories` (
                `id` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `service_records` (
                `id` TEXT NOT NULL,
                `carId` TEXT NOT NULL,
                `atMileage` INTEGER NOT NULL,
                `price` INTEGER,
                `categoryId` TEXT NOT NULL,
                `note` TEXT,
                `photoUri` TEXT,
                `date` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`carId`) REFERENCES `cars`(`id`)
                    ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(`categoryId`) REFERENCES `service_categories`(`id`)
                    ON UPDATE NO ACTION ON DELETE RESTRICT
            )
            """.trimIndent()
        )
    }

    private fun insertV2Data(connection: SQLiteConnection) {
        connection.execSQL("INSERT INTO service_categories (id, name) VALUES ('category-1', 'Oil Change')")
        connection.execSQL(
            """
            INSERT INTO cars (id, brand, model, year, note, vin, plateCountry, plate, mileage,
                photoUri, createdAt, updatedAt)
            VALUES
                ('car-1', 'Toyota', 'Camry', 2020, NULL, NULL, NULL, NULL, 20000, NULL, 1, 1),
                ('car-2', 'Honda', 'Civic', 2021, NULL, NULL, NULL, NULL, 5000, NULL, 2, 2)
            """.trimIndent()
        )
        connection.execSQL(
            """
            INSERT INTO service_records (id, carId, atMileage, price, categoryId, note, photoUri,
                date, createdAt, updatedAt)
            VALUES
                ('record-1', 'car-1', 10000, NULL, 'category-1', 'first', NULL, ${date(2026, 1, 1)}, 1, 1),
                ('record-2', 'car-1', 20000, NULL, 'category-1', 'second', NULL, ${date(2026, 3, 1)}, 2, 2)
            """.trimIndent()
        )
    }

    private fun date(year: Int, month: Int, day: Int): Long =
        LocalDate(year, month, day).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()

    private fun tableExists(connection: SQLiteConnection, table: String): Boolean =
        connection.prepare("SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?").use { statement ->
            statement.bindText(1, table)
            statement.step()
        }

    private fun columnNames(connection: SQLiteConnection, table: String): List<String> =
        connection.prepare("PRAGMA table_info(`$table`)").use { statement ->
            buildList { while (statement.step()) add(statement.getText(1)) }
        }

    private fun longOrNull(connection: SQLiteConnection, sql: String): Long? =
        connection.prepare(sql).use { statement ->
            if (statement.step() && !statement.isNull(0)) statement.getLong(0) else null
        }

    private fun count(connection: SQLiteConnection, table: String): Long =
        connection.prepare("SELECT COUNT(*) FROM `$table`").use { statement ->
            statement.step()
            statement.getLong(0)
        }
}
