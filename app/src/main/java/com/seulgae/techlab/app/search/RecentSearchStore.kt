package com.seulgae.techlab.app.search

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/**
 * 최근 검색어(폰에만 저장, 동기화하지 않음). 웹 `recentSearches.js` 와 같은 규칙:
 * 최근 것이 앞, 같은 말은 하나만, 최대 10개, 꺼져 있으면 저장하지 않고 목록은 그대로 둔다.
 *
 * @author 길태형
 * @version 1.0, 로컬 글 검색
 */
class RecentSearchStore(private val dataStore: DataStore<Preferences>) {
    val items: Flow<List<String>> = dataStore.data.map { decode(it[ITEMS]) }

    val off: Flow<Boolean> = dataStore.data.map { it[OFF] ?: false }

    /** 검색어를 맨 앞에 넣는다(앞뒤 공백 제거, 빈 검색어·꺼짐이면 그대로). */
    suspend fun add(term: String) {
        val q = term.trim()
        if (q.isEmpty()) return
        dataStore.edit { prefs ->
            if (prefs[OFF] == true) return@edit
            prefs[ITEMS] = encode((listOf(q) + decode(prefs[ITEMS]).filter { it != q }).take(MAX))
        }
    }

    suspend fun remove(term: String) {
        dataStore.edit { it[ITEMS] = encode(decode(it[ITEMS]).filter { v -> v != term }) }
    }

    suspend fun clear() {
        dataStore.edit { it[ITEMS] = encode(emptyList()) }
    }

    suspend fun setOff(value: Boolean) {
        dataStore.edit { it[OFF] = value }
    }

    private fun encode(list: List<String>) = Json.encodeToString(list)

    private fun decode(raw: String?): List<String> =
        raw?.let { runCatching { Json.decodeFromString<List<String>>(it) }.getOrNull() } ?: emptyList()

    companion object {
        private const val MAX = 10
        private val ITEMS = stringPreferencesKey("recentSearches")
        private val OFF = booleanPreferencesKey("recentSearches.off")
    }
}
