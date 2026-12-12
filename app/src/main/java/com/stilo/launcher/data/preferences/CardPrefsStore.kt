package com.stilo.launcher.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.stilo.launcher.domain.MetricType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "stilo_launcher_prefs")

class CardPrefsStore(private val context: Context) {

    private val slot0Key = stringPreferencesKey("slot_0")
    private val slot1Key = stringPreferencesKey("slot_1")
    private val slot2Key = stringPreferencesKey("slot_2")

    val selectedSlots: Flow<List<MetricType>> = context.dataStore.data.map { prefs ->
        listOf(
            parseMetric(prefs[slot0Key], MetricType.COOLANT_TEMP),
            parseMetric(prefs[slot1Key], MetricType.BATTERY_VOLTAGE),
            parseMetric(prefs[slot2Key], MetricType.ENGINE_LOAD)
        )
    }

    suspend fun saveSlot(index: Int, metric: MetricType) {
        context.dataStore.edit { prefs ->
            when (index) {
                0 -> prefs[slot0Key] = metric.name
                1 -> prefs[slot1Key] = metric.name
                2 -> prefs[slot2Key] = metric.name
            }
        }
    }

    suspend fun resetDefaults() {
        context.dataStore.edit { prefs ->
            prefs[slot0Key] = MetricType.COOLANT_TEMP.name
            prefs[slot1Key] = MetricType.BATTERY_VOLTAGE.name
            prefs[slot2Key] = MetricType.ENGINE_LOAD.name
        }
    }

    private fun parseMetric(raw: String?, fallback: MetricType): MetricType {
        return try {
            if (raw != null) MetricType.valueOf(raw) else fallback
        } catch (_: IllegalArgumentException) {
            fallback
        }
    }
}
