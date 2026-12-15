package com.seulgae.techlab.app.sync

import java.io.IOException
import java.time.Instant
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 테스트용 메모리 서버. seulgae-tech-lab SyncServiceImpl·SyncDecision 규칙을 줄여 따라 한다:
 * 없으면 만들기(묘비면 서버 승), 기준 번호가 같으면 반영, 다르면 나중에 고친 쪽 승, 같은 이름 카테고리는 합치기,
 * slug 가 겹치면 -2, 풀이 기록은 uid 로 한 번만, 지우기 거절.
 *
 * @author 길태형
 * @version 1.0, 동기화
 */
class FakeSyncServer : SyncApi {
    class Row(var version: Long, var changedAt: Instant, var deleted: Boolean, var data: JsonElement?)

    val rows = LinkedHashMap<String, Row>()
    private var seq = 0L
    var online = true
    var password = "pw"
    var validToken = "token-1"
    var pageLimit = Int.MAX_VALUE
    var pushCalls = 0
    var rejectTypes = emptySet<String>()

    /** 보내기 요청을 받은 직후(반영 전) 부르는 훅: 보내는 사이 폰에서 고친 경우를 만든다. */
    var onPush: suspend () -> Unit = {}

    private fun key(type: String, uid: String) = "$type:$uid"

    fun row(type: String, uid: String): Row? = rows[key(type, uid)]

    fun text(type: String, uid: String, field: String): String? =
        row(type, uid)?.data?.jsonObject?.get(field)?.jsonPrimitive?.content

    /** 서버(웹)에서 직접 만들거나 고친 것처럼 넣는다. */
    fun put(type: String, uid: String, data: JsonElement, at: Instant) {
        val r = rows.getOrPut(key(type, uid)) { Row(0, at, false, null) }
        r.version = ++seq
        r.changedAt = at
        r.deleted = false
        r.data = data
    }

    /** 서버에서 지운 것처럼(묘비). 글은 삭제 표시로 남긴다. */
    fun delete(type: String, uid: String, at: Instant) {
        val r = rows.getValue(key(type, uid))
        r.version = ++seq
        r.changedAt = at
        r.deleted = true
        r.data = if (type == SyncType.POST) with(r.data!!.jsonObject, "deletedAt", at.toString()) else null
    }

    private fun with(o: JsonObject, field: String, value: String): JsonObject = JsonObject(o + (field to JsonPrimitive(value)))

    private fun change(type: String, uid: String, r: Row) = WireChange(type, uid, r.version, r.deleted, r.data)

    override suspend fun health(baseUrl: String): Boolean = online

    override suspend fun login(baseUrl: String, password: String): TokenResponse {
        if (!online) throw IOException("꺼짐")
        if (password != this.password) throw SyncHttpException(401, "비밀번호가 맞지 않습니다.")
        return TokenResponse(validToken, "2027-12-15T00:00:00Z")
    }

    private fun auth(token: String) {
        if (!online) throw IOException("꺼짐")
        if (token != validToken) throw SyncAuthException("토큰이 만료됐거나 맞지 않습니다.")
    }

    override suspend fun changes(baseUrl: String, token: String, since: Long, limit: Int): ChangesResponse {
        auth(token)
        val all = rows.entries.filter { it.value.version > since }.sortedBy { it.value.version }
        val page = all.take(minOf(limit, pageLimit))
        val list = page.map { (k, r) -> change(k.substringBefore(':'), k.substringAfter(':'), r) }
        return ChangesResponse(list, list.lastOrNull()?.version ?: since, all.size > page.size)
    }

    override suspend fun push(baseUrl: String, token: String, request: PushRequest): PushResponse {
        auth(token)
        pushCalls++
        onPush()
        val merged = HashMap<String, String>()
        val results = request.changes.sortedBy { SyncType.ORDER.indexOf(it.type) }.map { c -> apply(c, merged) }
        return PushResponse(results)
    }

    private fun apply(c: PushChange, merged: MutableMap<String, String>): PushResult {
        if (c.type in rejectTypes) return PushResult(c.type, c.uid, PushStatus.REJECTED, message = "테스트 거절")
        val at = Instant.parse(c.changedAt)
        var data = c.data?.jsonObject
        if (c.type == SyncType.POST && data != null) {
            val cat = data["categoryUid"]?.jsonPrimitive?.content
            if (cat != null && cat in merged) data = with(data, "categoryUid", merged.getValue(cat))
        }
        if (c.type == SyncType.ATTEMPT) {
            if (c.deleted) return PushResult(c.type, c.uid, PushStatus.REJECTED, message = "풀이 기록은 지울 수 없습니다.")
            row(c.type, c.uid)?.let { return PushResult(c.type, c.uid, PushStatus.APPLIED, current = change(c.type, c.uid, it)) }
            put(c.type, c.uid, data!!, at)
            return PushResult(c.type, c.uid, PushStatus.APPLIED, current = change(c.type, c.uid, row(c.type, c.uid)!!))
        }
        val existing = row(c.type, c.uid)
        if (existing == null) {
            if (c.deleted) return PushResult(c.type, c.uid, PushStatus.APPLIED)
            if (c.type == SyncType.CATEGORY) {
                val label = data!!["label"]!!.jsonPrimitive.content.trim().lowercase()
                val same = rows.entries.firstOrNull { (k, r) ->
                    k.startsWith("category:") && !r.deleted && r.data!!.jsonObject["label"]!!.jsonPrimitive.content.trim().lowercase() == label
                }
                if (same != null) {
                    val uid = same.key.substringAfter(':')
                    merged[c.uid] = uid
                    return PushResult(c.type, c.uid, PushStatus.MERGED, current = change(c.type, uid, same.value))
                }
            }
            if (c.type == SyncType.POST) {
                val base = data!!["slug"]!!.jsonPrimitive.content
                var slug = base
                var n = 2
                while (rows.entries.any { (k, r) -> k.startsWith("post:") && r.data?.jsonObject?.get("slug")?.jsonPrimitive?.content == slug }) slug = "$base-${n++}"
                data = with(data, "slug", slug)
            }
            put(c.type, c.uid, data!!, at)
            return PushResult(c.type, c.uid, PushStatus.APPLIED, current = change(c.type, c.uid, row(c.type, c.uid)!!))
        }
        if (existing.deleted && c.type != SyncType.POST) {
            return PushResult(c.type, c.uid, PushStatus.SERVER_WON, current = change(c.type, c.uid, existing))
        }
        val previous = change(c.type, c.uid, existing)
        val status = when {
            existing.version == c.baseVersion -> PushStatus.APPLIED
            at.isAfter(existing.changedAt) -> PushStatus.PHONE_WON
            else -> return PushResult(c.type, c.uid, PushStatus.SERVER_WON, current = previous)
        }
        if (c.deleted) {
            delete(c.type, c.uid, at)
        } else {
            if (c.type == SyncType.POST) data = with(data!!, "slug", existing.data!!.jsonObject["slug"]!!.jsonPrimitive.content)
            put(c.type, c.uid, data!!, at)
        }
        val cur = row(c.type, c.uid)!!
        return PushResult(c.type, c.uid, status, current = change(c.type, c.uid, cur), previous = if (status == PushStatus.PHONE_WON) previous else null)
    }
}

/** 테스트용 토큰 암호화: 뒤집어 둔다(평문 그대로가 아님만 확인). */
class ReverseCipher : TokenCipher {
    override fun encrypt(plain: String): String = "enc:" + plain.reversed()

    override fun decrypt(stored: String): String? = stored.removePrefix("enc:").takeIf { stored.startsWith("enc:") }?.reversed()
}
