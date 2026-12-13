package com.stilo.launcher.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.stilo.launcher.domain.MetricType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "stilo_launcher_prefs")

class CardPrefsStore(private val context: Context) {

    private val slotKeys = listOf(
        stringPreferencesKey("slot_0"),
        stringPreferencesKey("slot_1"),
        stringPreferencesKey("slot_2"),
        stringPreferencesKey("slot_3"),
        stringPreferencesKey("slot_4"),
        stringPreferencesKey("slot_5")
    )

    private val whatsappFilterEnabledKey = booleanPreferencesKey("whatsapp_filter_enabled")
    private val whatsappAllowedContactsKey = stringSetPreferencesKey("whatsapp_allowed_contacts")

    private val defaultMetrics = listOf(
        MetricType.COOLANT_TEMP,
        MetricType.BATTERY_VOLTAGE,
        MetricType.ENGINE_LOAD,
        MetricType.INSTANT_FUEL,
        MetricType.AVG_FUEL,
        MetricType.THROTTLE_POS
    )

    val selectedSlots: Flow<List<MetricType>> = context.dataStore.data.map { prefs ->
        slotKeys.mapIndexed { idx, key ->
            parseMetric(prefs[key], defaultMetrics[idx])
        }
    }

    val whatsappFilterEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[whatsappFilterEnabledKey] ?: false
    }

    val whatsappAllowedContacts: Flow<List<String>> = context.dataStore.data.map { prefs ->
        (prefs[whatsappAllowedContactsKey] ?: emptySet())
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .sortedBy { it.lowercase() }
    }

    suspend fun saveSlot(index: Int, metric: MetricType) {
        if (index !in slotKeys.indices) return
        context.dataStore.edit { prefs ->
            prefs[slotKeys[index]] = metric.name
        }
    }

    suspend fun setWhatsAppFilterEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[whatsappFilterEnabledKey] = enabled
        }
    }

    suspend fun addWhatsAppAllowedContact(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = prefs[whatsappAllowedContactsKey]?.toMutableSet() ?: mutableSetOf()
            if (current.none { it.equals(clean, ignoreCase = true) }) {
                current.add(clean)
            }
            prefs[whatsappAllowedContactsKey] = current
        }
    }

    suspend fun removeWhatsAppAllowedContact(name: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[whatsappAllowedContactsKey]?.toMutableSet() ?: mutableSetOf()
            current.removeAll { it.equals(name, ignoreCase = true) }
            prefs[whatsappAllowedContactsKey] = current
        }
    }

    suspend fun resetDefaults() {
        context.dataStore.edit { prefs ->
            slotKeys.forEachIndexed { idx, key ->
                prefs[key] = defaultMetrics[idx].name
            }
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
