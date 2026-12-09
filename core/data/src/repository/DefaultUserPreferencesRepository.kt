package ru.haykor.carmanager.core.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.Currency
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.core.domain.model.FormatSettings
import ru.haykor.carmanager.core.domain.model.UserPreferences
import ru.haykor.carmanager.core.domain.repository.UserPreferencesRepository
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult
import kotlin.coroutines.cancellation.CancellationException

@Inject
@ContributesBinding(AppScope::class)
class DefaultUserPreferencesRepository(private val dataStore: DataStore<Preferences>) : UserPreferencesRepository {

    override val preferences: Flow<UserPreferences> = dataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs ->
            UserPreferences(
                formatSettings = FormatSettings(
                    distanceUnit = DistanceUnit.fromNameOrDefault(prefs[KEY_DISTANCE_UNIT]),
                    currency = Currency.fromNameOrDefault(prefs[KEY_CURRENCY])
                )
            )
        }
        .distinctUntilChanged()

    override suspend fun setCurrency(currency: Currency): EmptyResult<DataError> =
        editPreferences { prefs -> prefs[KEY_CURRENCY] = currency.name }

    override suspend fun setDistanceUnit(unit: DistanceUnit): EmptyResult<DataError> =
        editPreferences { prefs -> prefs[KEY_DISTANCE_UNIT] = unit.name }

    private suspend fun editPreferences(block: (MutablePreferences) -> Unit): EmptyResult<DataError> = try {
        dataStore.edit(block)
        DataResult.Success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (_: IOException) {
        DataResult.Failure(DataError.Local.Unknown)
    }

    private companion object {
        val KEY_CURRENCY = stringPreferencesKey("currency")
        val KEY_DISTANCE_UNIT = stringPreferencesKey("distance_unit")
    }
}
