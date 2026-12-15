package com.seulgae.techlab.app.note

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/**
 * 필기 도구 설정 저장(웹 localStorage `lab:note-pen` 과 같은 역할, 폰에만 저장).
 *
 * @author 길태형
 * @version 1.0, 손글씨 필기
 */
class PenSettingsStore(private val dataStore: DataStore<Preferences>) {
    val pen: Flow<PenSettings> = dataStore.data.map { prefs ->
        prefs[KEY]?.let { runCatching { Json.decodeFromString<PenSettings>(it) }.getOrNull() } ?: PenSettings.DEFAULT
    }

    suspend fun set(pen: PenSettings) {
        dataStore.edit { it[KEY] = Json.encodeToString(pen) }
    }

    companion object {
        private val KEY = stringPreferencesKey("notePen")
    }
}
