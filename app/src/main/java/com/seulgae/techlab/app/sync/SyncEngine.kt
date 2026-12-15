package com.seulgae.techlab.app.sync

import com.seulgae.techlab.app.sync.data.SyncDao
import java.io.IOException
import java.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException

/** 동기화 한 번의 결과. */
sealed interface SyncOutcome {
    data class Done(val pushed: Int, val pulled: Int, val rejected: List<String>) : SyncOutcome
    data object Offline : SyncOutcome
    data object NeedLogin : SyncOutcome
    data object NoServer : SyncOutcome
    data class Failed(val message: String) : SyncOutcome
}

/**
 * 동기화 한 번: 켜짐 확인 → 보내기(category → post → note → question → attempt, 500개씩) → 받기(커서 이후 끝까지).
 * 화면은 기다리지 않는다(폰에 먼저 저장). 한 번에 하나만 돈다.
 *
 * @author 길태형
 * @version 1.0, 동기화
 */
class SyncEngine(
    private val api: SyncApi,
    private val settings: SyncSettingsStore,
    private val dao: SyncDao,
    private val applier: SyncApplier,
    private val clock: Clock,
) {
    private val mutex = Mutex()
    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    /** 비밀번호로 앱 토큰을 받아 저장한다. 실패하면 서버 문구. */
    suspend fun login(password: String): Result<Unit> = runCatching {
        val url = settings.current().serverUrl
        require(url.isNotBlank()) { "서버 주소가 없습니다." }
        val token = api.login(url, password)
        settings.setToken(token.token)
    }.recoverCatching { e ->
        throw IllegalStateException(
            when (e) {
                is SyncHttpException -> e.message ?: "로그인 실패"
                is IOException -> "서버에 연결할 수 없습니다."
                else -> e.message ?: "로그인 실패"
            },
        )
    }

    suspend fun logout() = settings.setToken(null)

    suspend fun run(): SyncOutcome = mutex.withLock {
        _running.value = true
        try {
            runOnce()
        } finally {
            _running.value = false
        }
    }

    private suspend fun runOnce(): SyncOutcome {
        val s = settings.current()
        if (s.serverUrl.isBlank()) return SyncOutcome.NoServer
        /* 로그인 전에는 서버에 묻지도 않는다 */
        val token = s.token ?: return SyncOutcome.NeedLogin
        if (!api.health(s.serverUrl)) {
            settings.recordResult(null, "서버에 연결할 수 없어 폰에만 저장했습니다.")
            return SyncOutcome.Offline
        }
        return try {
            val rejected = mutableListOf<String>()
            val pushed = pushAll(s.serverUrl, token, rejected)
            val pulled = pullAll(s.serverUrl, token, s.cursor)
            val message = buildString {
                append("보냄 $pushed · 받음 $pulled")
                if (rejected.isNotEmpty()) append(" · 거절 ${rejected.size}: ").append(rejected.take(3).joinToString(" / "))
            }
            settings.recordResult(clock.instant(), message)
            SyncOutcome.Done(pushed, pulled, rejected)
        } catch (e: SyncAuthException) {
            settings.setToken(null)
            settings.recordResult(null, "로그인이 만료됐습니다. 설정에서 다시 로그인하세요.")
            SyncOutcome.NeedLogin
        } catch (e: IOException) {
            settings.recordResult(null, "동기화 중 연결이 끊겼습니다. 다음에 이어서 합니다.")
            SyncOutcome.Offline
        } catch (e: SerializationException) {
            settings.recordResult(null, "서버 응답을 읽지 못했습니다.")
            SyncOutcome.Failed(e.message ?: "응답 형식 오류")
        }
    }

    /*
     * 보낼 행을 500개씩 모아 보낸다. 한 번 보낸 행은 이번 동기화에서 다시 보내지 않는다(거절된 행·보내는 사이 고친 행은 다음에).
     * 매번 DB 에서 다시 모으므로, 앞 묶음에서 합쳐진 카테고리를 가리키게 바뀐 글이 바뀐 값으로 나간다.
     */
    private suspend fun pushAll(url: String, token: String, rejected: MutableList<String>): Int {
        val tried = HashSet<String>()
        var pushed = 0
        while (true) {
            val batch = collect(tried)
            if (batch.isEmpty()) return pushed
            batch.forEach { tried += it.change.type + ":" + it.change.uid }
            val response = api.push(url, token, PushRequest(batch.map { it.change }))
            val byKey = batch.associateBy { it.change.type + ":" + it.change.uid }
            for (result in response.results) {
                val sent = byKey[result.type + ":" + result.uid] ?: continue
                applier.handle(result, sent)?.let(rejected::add)
            }
            pushed += batch.size
        }
    }

    private suspend fun collect(tried: Set<String>): List<SentChange> {
        val out = ArrayList<SentChange>()
        fun room() = BATCH - out.size
        fun fresh(type: String, uid: String) = (type + ":" + uid) !in tried
        val scan = BATCH + tried.size
        dao.dirtyCategories(scan).filter { fresh(SyncType.CATEGORY, it.uid) }.take(room()).forEach {
            out += SentChange(PushChange(SyncType.CATEGORY, it.uid, it.serverVersion, WireTime.format(it.updatedAt), it.deletedAt != null, it.toData()), it.updatedAt)
        }
        dao.dirtyPosts(scan).filter { fresh(SyncType.POST, it.uid) }.take(room()).forEach {
            out += SentChange(PushChange(SyncType.POST, it.uid, it.serverVersion, WireTime.format(it.updatedAt), it.deletedAt != null, it.toData()), it.updatedAt)
        }
        dao.dirtyNotes(scan).filter { fresh(SyncType.NOTE, it.uid) }.take(room()).forEach {
            out += SentChange(PushChange(SyncType.NOTE, it.uid, it.serverVersion, WireTime.format(it.updatedAt), it.deletedAt != null, it.toData()), it.updatedAt)
        }
        dao.dirtyQuestions(scan).filter { fresh(SyncType.QUESTION, it.uid) }.take(room()).forEach {
            out += SentChange(PushChange(SyncType.QUESTION, it.uid, it.serverVersion, WireTime.format(it.updatedAt), it.deletedAt != null, it.toData()), it.updatedAt)
        }
        dao.dirtyAttempts(scan).filter { fresh(SyncType.ATTEMPT, it.uid) }.take(room()).forEach {
            out += SentChange(PushChange(SyncType.ATTEMPT, it.uid, null, WireTime.format(it.attemptedAt), false, it.toData()), it.attemptedAt)
        }
        return out
    }

    /* 커서 이후를 다 받는다. 쪽마다 커서를 저장해 중간에 끊겨도 받은 데까지만 간다 */
    private suspend fun pullAll(url: String, token: String, from: Long): Int {
        var cursor = from
        var pulled = 0
        do {
            val page = api.changes(url, token, cursor, BATCH)
            applier.applyPulled(page.changes)
            cursor = page.next
            settings.setCursor(cursor)
            pulled += page.changes.size
        } while (page.hasMore)
        return pulled
    }

    companion object {
        const val BATCH = 500
    }
}
