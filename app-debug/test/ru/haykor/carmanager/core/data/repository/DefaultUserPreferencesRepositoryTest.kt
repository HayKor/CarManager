package ru.haykor.carmanager.core.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath
import org.junit.After
import org.junit.Before
import org.junit.Test
import ru.haykor.carmanager.core.domain.model.Currency
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.core.result.DataResult
import java.io.File
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertIs

class DefaultUserPreferencesRepositoryTest {

    private lateinit var tempDir: File
    private lateinit var storeScope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var repository: DefaultUserPreferencesRepository

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("user-preferences").toFile()
        storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        dataStore = createDataStore(storeScope)
        repository = DefaultUserPreferencesRepository(dataStore)
    }

    @After
    fun tearDown() {
        runBlocking {
            storeScope.coroutineContext[Job]?.cancelAndJoin()
        }
        tempDir.deleteRecursively()
    }

    @Test
    fun `initial currency defaults to RUB`() = runBlocking {
        assertEquals(Currency.RUB, repository.observeCurrency().first())
    }

    @Test
    fun `setCurrency persists and emits updated currency`() = runBlocking {
        val emissions = mutableListOf<Currency>()
        val collectJob = launch {
            repository.observeCurrency().take(2).toList(emissions)
        }

        val result = repository.setCurrency(Currency.USD)
        collectJob.join()

        assertIs<DataResult.Success<Unit>>(result)
        assertEquals(listOf(Currency.RUB, Currency.USD), emissions)
        assertEquals(Currency.USD, repository.observeCurrency().first())
    }

    @Test
    fun `selected currency persists after reopening DataStore`() = runBlocking {
        repository.setCurrency(Currency.EUR)
        storeScope.coroutineContext[Job]?.cancelAndJoin()

        storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        dataStore = createDataStore(storeScope)
        repository = DefaultUserPreferencesRepository(dataStore)

        assertEquals(Currency.EUR, repository.observeCurrency().first())
    }

    @Test
    fun `unknown stored currency falls back to RUB`() = runBlocking {
        dataStore.edit { prefs -> prefs[stringPreferencesKey("currency")] = "UNKNOWN" }

        assertEquals(Currency.RUB, repository.observeCurrency().first())
    }

    @Test
    fun `unrelated preference update does not emit duplicate currency`() = runBlocking {
        repository.setCurrency(Currency.UAH)
        val emissions = mutableListOf<Currency>()
        val collectJob = launch {
            repository.observeCurrency().take(2).toList(emissions)
        }

        dataStore.edit { prefs -> prefs[intPreferencesKey("other_pref")] = 42 }
        repository.setCurrency(Currency.USD)
        collectJob.join()

        assertEquals(listOf(Currency.UAH, Currency.USD), emissions)
    }

    @Test
    fun `initial distance unit defaults to KILOMETERS`() = runBlocking {
        assertEquals(DistanceUnit.KILOMETERS, repository.observeDistanceUnit().first())
    }

    @Test
    fun `setDistanceUnit persists and emits updated unit`() = runBlocking {
        val emissions = mutableListOf<DistanceUnit>()
        val collectJob = launch {
            repository.observeDistanceUnit().take(2).toList(emissions)
        }

        val result = repository.setDistanceUnit(DistanceUnit.MILES)
        collectJob.join()

        assertIs<DataResult.Success<Unit>>(result)
        assertEquals(listOf(DistanceUnit.KILOMETERS, DistanceUnit.MILES), emissions)
        assertEquals(DistanceUnit.MILES, repository.observeDistanceUnit().first())
    }

    @Test
    fun `selected distance unit persists after reopening DataStore`() = runBlocking {
        repository.setDistanceUnit(DistanceUnit.MILES)
        storeScope.coroutineContext[Job]?.cancelAndJoin()

        storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        dataStore = createDataStore(storeScope)
        repository = DefaultUserPreferencesRepository(dataStore)

        assertEquals(DistanceUnit.MILES, repository.observeDistanceUnit().first())
    }

    @Test
    fun `unknown stored distance unit falls back to KILOMETERS`() = runBlocking {
        dataStore.edit { prefs -> prefs[stringPreferencesKey("distance_unit")] = "UNKNOWN" }

        assertEquals(DistanceUnit.KILOMETERS, repository.observeDistanceUnit().first())
    }

    @Test
    fun `currency change does not re-emit distance unit and vice versa`() = runBlocking {
        val distanceEmissions = mutableListOf<DistanceUnit>()
        val currencyEmissions = mutableListOf<Currency>()
        val distanceJob = launch {
            repository.observeDistanceUnit().take(2).toList(distanceEmissions)
        }
        val currencyJob = launch {
            repository.observeCurrency().take(2).toList(currencyEmissions)
        }

        repository.setCurrency(Currency.USD)
        repository.setDistanceUnit(DistanceUnit.MILES)
        distanceJob.join()
        currencyJob.join()

        assertEquals(listOf(DistanceUnit.KILOMETERS, DistanceUnit.MILES), distanceEmissions)
        assertEquals(listOf(Currency.RUB, Currency.USD), currencyEmissions)
    }

    private fun createDataStore(scope: CoroutineScope): DataStore<Preferences> =
        PreferenceDataStoreFactory.createWithPath(
            scope = scope,
            produceFile = { File(tempDir, "user_preferences.preferences_pb").absolutePath.toPath() }
        )
}
