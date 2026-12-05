package ru.haykor.carmanager

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import ru.haykor.carmanager.core.data.local.AppDatabase
import ru.haykor.carmanager.core.data.local.BundledSqliteNative
import ru.haykor.carmanager.core.data.local.dao.ReminderRuleDao
import ru.haykor.carmanager.core.data.local.entity.service.ServiceCategoryEntity
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull

class ReminderRuleSeederTest {

    private lateinit var database: AppDatabase
    private lateinit var ruleDao: ReminderRuleDao

    @Before
    fun setUp() {
        BundledSqliteNative.install()
        database = Room.inMemoryDatabaseBuilder<AppDatabase>()
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        ruleDao = database.reminderRuleDao()
    }

    @After
    fun tearDown() = runBlocking {
        database.close()
    }

    @Test
    fun `default rules are prefilled with intervals but all disabled`() = runBlocking {
        val defaults = ReminderDefaults.categoryRules
        val categories = defaults.keys.map { name ->
            ServiceCategoryEntity(id = ServiceCategoryId.random(), name = name)
        }
        database.serviceCategoryDao().insertAll(categories)

        seedDefaultReminderRules(ruleDao, categories.associateBy { it.name })

        val rules = ruleDao.getAllCategoryRules().associateBy { it.categoryId }
        assertEquals(defaults.size, rules.size)
        categories.forEach { category ->
            val rule = assertNotNull(rules[category.id])
            val interval = defaults.getValue(category.name)
            assertEquals(interval.intervalKm, rule.intervalKm)
            assertEquals(interval.intervalMonths, rule.intervalMonths)
            assertFalse(rule.enabled)
        }
    }

    @Test
    fun `seeding twice keeps a single disabled rule`() = runBlocking {
        val category = ServiceCategoryEntity(id = ServiceCategoryId.random(), name = "Oil Change")
        database.serviceCategoryDao().insertAll(listOf(category))

        seedDefaultReminderRules(ruleDao, mapOf(category.name to category))
        seedDefaultReminderRules(ruleDao, mapOf(category.name to category))

        val rule = ruleDao.getAllCategoryRules().single()
        assertEquals(category.id, rule.categoryId)
        assertFalse(rule.enabled)
    }
}
