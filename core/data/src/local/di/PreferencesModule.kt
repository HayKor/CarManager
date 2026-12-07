package ru.haykor.carmanager.core.data.local.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import okio.Path.Companion.toPath

@ContributesTo(AppScope::class)
interface PreferencesModule {

    @Provides
    @SingleIn(AppScope::class)
    fun providePreferencesDataStore(context: Context): DataStore<Preferences> {
        val appContext = context.applicationContext
        return PreferenceDataStoreFactory.createWithPath(
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
            produceFile = {
                appContext.filesDir.resolve(PREFERENCES_FILE_NAME).absolutePath.toPath()
            }
        )
    }

    private companion object {
        const val PREFERENCES_FILE_NAME = "user_preferences.preferences_pb"
    }
}
