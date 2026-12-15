package com.seulgae.techlab.app.sync

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** 동기화 설정과 상태. token 은 복호화한 값(없거나 깨졌으면 null). */
data class SyncSettings(
    val serverUrl: String,
    val token: String?,
    val cursor: Long,
    val lastSyncAt: Instant?,
    val lastMessage: String?,
)

/**
 * 동기화 설정 저장소(DataStore). 토큰은 [TokenCipher] 로 암호화해 둔다. 서버 주소 기본값은 빌드 때 넣은 값.
 *
 * @author 길태형
 * @version 1.0, 동기화
 */
class SyncSettingsStore(
    private val store: DataStore<Preferences>,
    private val cipher: TokenCipher,
    private val defaultServerUrl: String,
) {
    val settings: Flow<SyncSettings> = store.data.map { p ->
        SyncSettings(
            serverUrl = p[SERVER_URL] ?: defaultServerUrl,
            token = p[TOKEN]?.let(cipher::decrypt),
            cursor = p[CURSOR] ?: 0L,
            lastSyncAt = p[LAST_AT]?.let(Instant::ofEpochMilli),
            lastMessage = p[LAST_MESSAGE],
        )
    }

    suspend fun current(): SyncSettings = settings.first()

    /** 서버 주소를 바꾼다. 다른 서버면 처음부터 다시 받도록 커서를 0 으로 돌리고 토큰을 지운다. */
    suspend fun setServerUrl(url: String) {
        store.edit {
            val old = it[SERVER_URL] ?: defaultServerUrl
            it[SERVER_URL] = url.trim()
            if (old.trim().trimEnd('/') != url.trim().trimEnd('/')) {
                it.remove(TOKEN)
                it[CURSOR] = 0L
            }
        }
    }

    suspend fun setToken(token: String?) {
        store.edit { if (token == null) it.remove(TOKEN) else it[TOKEN] = cipher.encrypt(token) }
    }

    suspend fun setCursor(cursor: Long) {
        store.edit { it[CURSOR] = cursor }
    }

    suspend fun recordResult(at: Instant?, message: String) {
        store.edit {
            if (at != null) it[LAST_AT] = at.toEpochMilli()
            it[LAST_MESSAGE] = message
        }
    }

    private companion object {
        val SERVER_URL = stringPreferencesKey("sync.serverUrl")
        val TOKEN = stringPreferencesKey("sync.token")
        val CURSOR = longPreferencesKey("sync.cursor")
        val LAST_AT = longPreferencesKey("sync.lastAt")
        val LAST_MESSAGE = stringPreferencesKey("sync.lastMessage")
    }
}
