package com.seulgae.techlab.app.sync

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 서버 동기화 API. 서버 주소는 부를 때마다 받는다(설정에서 바꿀 수 있음).
 *
 * @author 길태형
 * @version 1.0, 동기화
 */
interface SyncApi {
    /** 서버가 켜져 있는지 짧게 확인한다. 연결이 안 되면 false. */
    suspend fun health(baseUrl: String): Boolean

    /** 비밀번호로 토큰을 받는다. 틀리면 [SyncHttpException](401·429). */
    suspend fun login(baseUrl: String, password: String): TokenResponse

    /** 커서 이후에 바뀐 행. 토큰이 무효면 [SyncAuthException]. */
    suspend fun changes(baseUrl: String, token: String, since: Long, limit: Int): ChangesResponse

    /** 폰의 변경을 보낸다. 토큰이 무효면 [SyncAuthException]. */
    suspend fun push(baseUrl: String, token: String, request: PushRequest): PushResponse
}

/** 서버가 오류 상태를 돌려줌(메시지는 서버 문구). */
open class SyncHttpException(val code: Int, message: String) : IOException(message)

/** 토큰이 만료됐거나 맞지 않음 → 다시 로그인. */
class SyncAuthException(message: String) : SyncHttpException(401, message)

/**
 * HttpURLConnection 으로 부르는 구현(라이브러리를 더하지 않는다).
 *
 * @author 길태형
 * @version 1.0, 동기화
 */
class HttpSyncApi : SyncApi {

    override suspend fun health(baseUrl: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val c = open(baseUrl, "/api/health", "GET", null, HEALTH_TIMEOUT_MS)
            try {
                c.responseCode in 200..299
            } finally {
                c.disconnect()
            }
        }.getOrDefault(false)
    }

    override suspend fun login(baseUrl: String, password: String): TokenResponse =
        call(baseUrl, "/api/auth/token", "POST", null, SyncJson.encodeToString(Password(password)), auth = false)
            .let { SyncJson.decodeFromString(it) }

    override suspend fun changes(baseUrl: String, token: String, since: Long, limit: Int): ChangesResponse =
        call(baseUrl, "/api/sync/changes?since=$since&limit=$limit", "GET", token, null, auth = true)
            .let { SyncJson.decodeFromString(it) }

    override suspend fun push(baseUrl: String, token: String, request: PushRequest): PushResponse =
        call(baseUrl, "/api/sync/push", "POST", token, SyncJson.encodeToString(request), auth = true)
            .let { SyncJson.decodeFromString(it) }

    @Serializable
    private data class Password(val password: String)

    private suspend fun call(baseUrl: String, path: String, method: String, token: String?, body: String?, auth: Boolean): String =
        withContext(Dispatchers.IO) {
            val c = open(baseUrl, path, method, token, TIMEOUT_MS)
            try {
                if (body != null) {
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/json")
                    c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
                val code = c.responseCode
                val text = (if (code < 400) c.inputStream else c.errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
                if (code >= 400) {
                    val message = messageOf(text) ?: "서버 오류($code)"
                    throw if (code == 401 && auth) SyncAuthException(message) else SyncHttpException(code, message)
                }
                text
            } finally {
                c.disconnect()
            }
        }

    private fun open(baseUrl: String, path: String, method: String, token: String?, timeoutMs: Int): HttpURLConnection {
        val c = URI.create(baseUrl.trim().trimEnd('/') + path).toURL().openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = timeoutMs
        c.readTimeout = timeoutMs
        c.setRequestProperty("Accept", "application/json")
        if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
        return c
    }

    private fun messageOf(body: String): String? =
        runCatching { SyncJson.parseToJsonElement(body).jsonObject["message"]?.jsonPrimitive?.content }.getOrNull()

    companion object {
        const val HEALTH_TIMEOUT_MS = 2_000
        const val TIMEOUT_MS = 20_000
    }
}
