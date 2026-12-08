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
import ru.haykor.carmanager.core.domain.model.FormatSettings
import ru.haykor.carmanager.core.domain.model.UserPreferences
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
    fun `initial preferences default to KILOMETERS and RUB`() = runBlocking {
        assertEquals(
            UserPreferences(FormatSettings(DistanceUnit.KILOMETERS, Currency.RUB)),
            repository.preferences.first()
        )
    }

    @Test
    fun `setCurrency persists and emits updated preferences`() = runBlocking {
        val emissions = mutableListOf<UserPreferences>()
        val collectJob = launch {
            repository.preferences.take(2).toList(emissions)
        }

        val result = repository.setCurrency(Currency.USD)
        collectJob.join()

        assertIs<DataResult.Success<Unit>>(result)
        assertEquals(
            listOf(
                UserPreferences(FormatSettings(DistanceUnit.KILOMETERS, Currency.RUB)),
                UserPreferences(FormatSettings(DistanceUnit.KILOMETERS, Currency.USD))
            ),
            emissions
        )
        assertEquals(
            UserPreferences(FormatSettings(DistanceUnit.KILOMETERS, Currency.USD)),
            repository.preferences.first()
        )
    }

    @Test
    fun `selected currency persists after reopening DataStore`() = runBlocking {
        repository.setCurrency(Currency.EUR)
        storeScope.coroutineContext[Job]?.cancelAndJoin()

        storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        dataStore = createDataStore(storeScope)
        repository = DefaultUserPreferencesRepository(dataStore)

        assertEquals(Currency.EUR, repository.preferences.first().formatSettings.currency)
    }

    @Test
    fun `unknown stored currency falls back to RUB`() = runBlocking {
        dataStore.edit { prefs -> prefs[stringPreferencesKey("currency")] = "UNKNOWN" }

        assertEquals(Currency.RUB, repository.preferences.first().formatSettings.currency)
    }

    @Test
    fun `unrelated preference update does not emit duplicate preferences`() = runBlocking {
        repository.setCurrency(Currency.UAH)
        val emissions = mutableListOf<UserPreferences>()
        val collectJob = launch {
            repository.preferences.take(2).toList(emissions)
        }

        dataStore.edit { prefs -> prefs[intPreferencesKey("other_pref")] = 42 }
        repository.setCurrency(Currency.USD)
        collectJob.join()

        assertEquals(
            listOf(
                UserPreferences(FormatSettings(DistanceUnit.KILOMETERS, Currency.UAH)),
                UserPreferences(FormatSettings(DistanceUnit.KILOMETERS, Currency.USD))
            ),
            emissions
        )
    }

    @Test
    fun `setDistanceUnit persists and emits updated preferences`() = runBlocking {
        val emissions = mutableListOf<UserPreferences>()
        val collectJob = launch {
            repository.preferences.take(2).toList(emissions)
        }

        val result = repository.setDistanceUnit(DistanceUnit.MILES)
        collectJob.join()

        assertIs<DataResult.Success<Unit>>(result)
        assertEquals(
            listOf(
                UserPreferences(FormatSettings(DistanceUnit.KILOMETERS, Currency.RUB)),
                UserPreferences(FormatSettings(DistanceUnit.MILES, Currency.RUB))
            ),
            emissions
        )
        assertEquals(
            UserPreferences(FormatSettings(DistanceUnit.MILES, Currency.RUB)),
            repository.preferences.first()
        )
    }

    @Test
    fun `selected distance unit persists after reopening DataStore`() = runBlocking {
        repository.setDistanceUnit(DistanceUnit.MILES)
        storeScope.coroutineContext[Job]?.cancelAndJoin()

        storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        dataStore = createDataStore(storeScope)
        repository = DefaultUserPreferencesRepository(dataStore)

        assertEquals(DistanceUnit.MILES, repository.preferences.first().formatSettings.distanceUnit)
    }

    @Test
    fun `unknown stored distance unit falls back to KILOMETERS`() = runBlocking {
        dataStore.edit { prefs -> prefs[stringPreferencesKey("distance_unit")] = "UNKNOWN" }

        assertEquals(DistanceUnit.KILOMETERS, repository.preferences.first().formatSettings.distanceUnit)
    }

    @Test
    fun `sequential currency and distance unit updates keep both values in preferences`() = runBlocking {
        val emissions = mutableListOf<UserPreferences>()
        val collectJob = launch {
            repository.preferences.take(3).toList(emissions)
        }

        repository.setCurrency(Currency.USD)
        repository.setDistanceUnit(DistanceUnit.MILES)
        collectJob.join()

        assertEquals(
            listOf(
                UserPreferences(FormatSettings(DistanceUnit.KILOMETERS, Currency.RUB)),
                UserPreferences(FormatSettings(DistanceUnit.KILOMETERS, Currency.USD)),
                UserPreferences(FormatSettings(DistanceUnit.MILES, Currency.USD))
            ),
            emissions
        )
    }

    private fun createDataStore(scope: CoroutineScope): DataStore<Preferences> =
        PreferenceDataStoreFactory.createWithPath(
            scope = scope,
            produceFile = { File(tempDir, "user_preferences.preferences_pb").absolutePath.toPath() }
        )
}
