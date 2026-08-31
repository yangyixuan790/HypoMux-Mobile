package com.hypostasis.cat.hypomux.mobile.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.hypostasis.cat.hypomux.mobile.core.model.EngineMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "hypomux_settings")

/**
 * Persistent user preferences persisted via DataStore. Mirrors HypoMux desktop's
 * settings directory, but keeps only what the mobile app surfaces.
 */
class SettingsStore(private val context: Context) {

    private val keyMode = stringPreferencesKey("engine_mode")
    private val keyAggregated = stringSetPreferencesKey("aggregated_adapter_ids")
    private val keyDark = booleanPreferencesKey("dark_theme")
    private val keyDynamicColor = booleanPreferencesKey("dynamic_color")
    private val keyDirectPackages = stringSetPreferencesKey("direct_packages")

    val engineMode: Flow<EngineMode> = context.dataStore.data.map { p ->
        runCatching { EngineMode.valueOf(p[keyMode] ?: EngineMode.PROXY.name) }
            .getOrDefault(EngineMode.PROXY)
    }

    val aggregatedAdapterIds: Flow<Set<String>> =
        context.dataStore.data.map { it[keyAggregated] ?: emptySet() }

    val darkTheme: Flow<Boolean> = context.dataStore.data.map { it[keyDark] ?: false }
    val dynamicColor: Flow<Boolean> = context.dataStore.data.map { it[keyDynamicColor] ?: true }
    val directPackages: Flow<Set<String>> =
        context.dataStore.data.map { it[keyDirectPackages] ?: emptySet() }

    suspend fun setEngineMode(mode: EngineMode) {
        context.dataStore.edit { it[keyMode] = mode.name }
    }

    suspend fun setAggregatedAdapterIds(ids: Set<String>) {
        context.dataStore.edit { it[keyAggregated] = ids }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.dataStore.edit { it[keyDark] = enabled }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.dataStore.edit { it[keyDynamicColor] = enabled }
    }

    suspend fun setDirectPackages(packages: Set<String>) {
        context.dataStore.edit { it[keyDirectPackages] = packages }
    }
}
