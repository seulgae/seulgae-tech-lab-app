package com.seulgae.techlab.app.sync

import androidx.room.withTransaction
import com.seulgae.techlab.app.data.AppDatabase
import com.seulgae.techlab.app.note.data.NoteEntity
import com.seulgae.techlab.app.post.data.CategoryEntity
import com.seulgae.techlab.app.post.data.PostEntity
import com.seulgae.techlab.app.study.data.AttemptEntity
import com.seulgae.techlab.app.study.data.QuestionEntity
import com.seulgae.techlab.app.sync.data.SyncConflictEntity
import com.seulgae.techlab.app.sync.data.SyncDao
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject

/** 보낸 변경 하나와, 보낼 때 그 행의 수정 시각(보내는 사이 사용자가 또 고쳤는지 보려고). */
data class SentChange(val change: PushChange, val snapshot: Instant)

/**
 * 서버 행을 폰 DB 에 쓴다(받기·보내기 결과·되살리기). 화면 DAO 와 같은 표를 쓰며, 서버 값으로 쓴 행은 dirty 를 끈다.
 *
 * - 받기: dirty 인 폰 행은 건드리지 않는다. 다음 보내기에서 서버가 기준 번호·시각으로 정한다.
 * - 서버 slug 가 폰의 다른 글과 겹치면 폰 글 slug 에 -2 를 붙이고, 카테고리 이름이 겹치면 폰 카테고리를 서버 것으로 합친다.
 *
 * @author 길태형
 * @version 1.0, 동기화
 */
class SyncApplier(private val db: AppDatabase, private val dao: SyncDao, private val clock: Clock) {

    /** 받은 한 쪽을 한 트랜잭션으로 쓴다. */
    suspend fun applyPulled(changes: List<WireChange>) = db.withTransaction {
        changes.forEach { store(it.type, it.uid, it.version, it.deleted, it.data, force = false, markDirty = false) }
    }

    /**
     * 보내기 결과 하나를 반영한다.
     *
     * @return 거절이면 화면에 보일 문구, 아니면 null
     */
    suspend fun handle(result: PushResult, sent: SentChange): String? = db.withTransaction {
        val current = result.current
        when (result.status) {
            PushStatus.APPLIED, PushStatus.PHONE_WON -> {
                val previous = result.previous
                if (result.status == PushStatus.PHONE_WON && previous?.data != null) {
                    logConflict(previous.type, previous.uid, PushStatus.PHONE_WON, previous.data)
                }
                when {
                    current == null -> settleWithoutRow(result.type, result.uid)
                    unchangedSince(result.type, result.uid, sent.snapshot) -> storeChange(current, force = true)
                    /* 보내는 사이 또 고쳤다: 내용은 두고 기준 번호만 올려 다음에 다시 보낸다 */
                    else -> setVersion(result.type, result.uid, current.version)
                }
                null
            }

            PushStatus.SERVER_WON -> {
                localData(result.type, result.uid)?.let { logConflict(result.type, result.uid, PushStatus.SERVER_WON, it) }
                if (current != null) storeChange(current, force = true) else settleWithoutRow(result.type, result.uid)
                null
            }

            PushStatus.MERGED -> {
                if (current != null && current.uid != result.uid) {
                    dao.remapCategory(result.uid, current.uid)
                    dao.deleteCategory(result.uid)
                    storeChange(current, force = true)
                }
                null
            }

            else -> {
                /* 서버에서 지운 문제의 풀이 기록은 다시 보내도 소용없으니 폰에서도 지운다 */
                if (result.type == SyncType.ATTEMPT) {
                    val attempt = dao.attempt(result.uid)
                    if (attempt != null && dao.question(attempt.questionUid)?.takeIf { it.deletedAt == null } == null) {
                        dao.deleteAttempt(result.uid)
                    }
                }
                "${typeLabel(result.type)}: ${result.message ?: "거절됨"}"
            }
        }
    }

    /**
     * 충돌 기록의 내용을 폰에 다시 쓰고 dirty 로 둔다(다음 동기화에서 나중에 고친 쪽으로 이긴다).
     * 폰에 그 행이 없으면(삭제가 이긴 경우) 새 uid 로 만든다. 서버는 지운 uid 를 되살리지 않기 때문이다.
     */
    suspend fun restore(conflict: SyncConflictEntity) = db.withTransaction {
        var data: JsonElement = SyncJson.parseToJsonElement(conflict.dataJson)
        val exists = localData(conflict.type, conflict.uid) != null
        val uid = if (exists) conflict.uid else UUID.randomUUID().toString()
        if (!exists && conflict.type == SyncType.POST) {
            val slug = data.jsonObject["slug"]?.let { (it as? JsonPrimitive)?.content }
            if (slug != null) data = JsonObject(data.jsonObject + ("slug" to JsonPrimitive(freeSlug(slug))))
        }
        store(conflict.type, uid, version(conflict.type, uid), deleted = false, data = data, force = true, markDirty = true)
        dao.deleteConflict(conflict.id)
    }

    private suspend fun storeChange(change: WireChange, force: Boolean) =
        store(change.type, change.uid, change.version, change.deleted, change.data, force, markDirty = false)

    private fun now(): Instant = clock.instant()

    private inline fun <reified T> decode(data: JsonElement?): T =
        SyncJson.decodeFromJsonElement(requireNotNull(data) { "내용(data)이 없습니다." })

    /*
     * 서버(또는 되살릴) 행 하나를 쓴다.
     * force=false 면 dirty 인 폰 행은 건너뛴다. markDirty=true 면 되살리기: 수정 시각을 지금으로, dirty 로 둔다.
     */
    private suspend fun store(type: String, uid: String, version: Long?, deleted: Boolean, data: JsonElement?, force: Boolean, markDirty: Boolean) {
        when (type) {
            SyncType.CATEGORY -> storeCategory(uid, version, deleted, data, force, markDirty)
            SyncType.POST -> storePost(uid, version, deleted, data, force, markDirty)
            SyncType.NOTE -> storeNote(uid, version, deleted, data, force, markDirty)
            SyncType.QUESTION -> storeQuestion(uid, version, deleted, data, force, markDirty)
            SyncType.ATTEMPT -> storeAttempt(uid, deleted, data, force)
        }
    }

    private suspend fun storeCategory(uid: String, version: Long?, deleted: Boolean, data: JsonElement?, force: Boolean, markDirty: Boolean) {
        val local = dao.category(uid)
        if (!force && local?.dirty == true) return
        if (deleted) {
            if (local != null) {
                dao.remapCategory(uid, null)
                dao.deleteCategory(uid)
            }
            return
        }
        val d = decode<CategoryData>(data)
        val label = d.label.trim()
        val normalized = label.lowercase()
        dao.categoryByNormalized(normalized)?.takeIf { it.uid != uid }?.let { other ->
            dao.remapCategory(other.uid, uid)
            dao.deleteCategory(other.uid)
        }
        val now = now()
        dao.upsertCategory(
            CategoryEntity(
                uid = uid, serverId = d.id ?: local?.serverId, label = label, normalized = normalized,
                createdAt = WireTime.parse(d.createdAt) ?: local?.createdAt ?: now,
                updatedAt = if (markDirty) now else local?.updatedAt ?: now,
                deletedAt = null, serverVersion = version, dirty = markDirty,
            ),
        )
    }

    private suspend fun storePost(uid: String, version: Long?, deleted: Boolean, data: JsonElement?, force: Boolean, markDirty: Boolean) {
        val local = dao.post(uid)
        if (!force && local?.dirty == true) return
        val now = now()
        if (data == null) {
            /* 서버가 글 행을 실제로 지운 경우(웹은 삭제 표시만 하므로 드묾): 폰에서는 삭제 표시 */
            if (local != null) dao.upsertPost(local.copy(deletedAt = local.deletedAt ?: now, serverVersion = version, dirty = false))
            return
        }
        val d = decode<PostData>(data)
        val slug = d.slug ?: local?.slug ?: "app-${uid.take(8)}"
        dao.postBySlug(slug)?.takeIf { it.uid != uid }?.let { other -> dao.upsertPost(other.copy(slug = freeSlug(slug))) }
        dao.upsertPost(
            PostEntity(
                uid = uid, slug = slug, title = d.title, summary = d.summary, bodyMd = d.bodyMd, categoryUid = d.categoryUid,
                tags = d.tags, status = d.status,
                createdAt = WireTime.parse(d.createdAt) ?: local?.createdAt ?: now,
                updatedAt = if (markDirty) now else WireTime.parse(d.updatedAt) ?: now,
                contentChangedAt = WireTime.parse(d.contentChangedAt) ?: local?.contentChangedAt ?: now,
                doneAt = WireTime.parse(d.doneAt),
                deletedAt = if (markDirty) null else WireTime.parse(d.deletedAt) ?: if (deleted) now else null,
                serverVersion = version, dirty = markDirty,
            ),
        )
    }

    private suspend fun storeNote(uid: String, version: Long?, deleted: Boolean, data: JsonElement?, force: Boolean, markDirty: Boolean) {
        val local = dao.note(uid)
        if (!force && local?.dirty == true) return
        if (deleted) {
            dao.deleteNote(uid)
            return
        }
        val d = decode<NoteData>(data)
        val now = now()
        dao.upsertNote(
            NoteEntity(
                uid = uid, serverId = local?.serverId, postUid = d.postUid, blockIndex = d.blockIndex, blockHash = d.blockHash,
                anchorX = d.anchorX, anchorY = d.anchorY, refWidth = d.refWidth, tool = d.tool, color = d.color, width = d.width,
                strokes = SyncJson.encodeToString(d.strokes), resolved = d.resolved,
                createdAt = WireTime.parse(d.createdAt) ?: local?.createdAt ?: now,
                updatedAt = if (markDirty) now else WireTime.parse(d.updatedAt) ?: now,
                deletedAt = null, serverVersion = version, dirty = markDirty,
            ),
        )
    }

    private suspend fun storeQuestion(uid: String, version: Long?, deleted: Boolean, data: JsonElement?, force: Boolean, markDirty: Boolean) {
        val local = dao.question(uid)
        if (!force && local?.dirty == true) return
        if (deleted) {
            dao.deleteAttemptsOf(uid)
            dao.deleteQuestion(uid)
            return
        }
        val d = decode<QuestionData>(data)
        val now = now()
        dao.upsertQuestion(
            QuestionEntity(
                uid = uid, serverId = local?.serverId, postUid = d.postUid, type = d.type, difficulty = d.difficulty,
                question = d.question, choicesJson = listJson(d.choices), answerIndex = d.answerIndex,
                choiceExplanationsJson = listJson(d.choiceExplanations), acceptedAnswersJson = listJson(d.acceptedAnswers),
                modelAnswer = d.modelAnswer, rubricJson = listJson(d.rubric), explanation = d.explanation,
                sourceQuote = d.sourceQuote, sourceBlockIndex = d.sourceBlockIndex,
                postCheckedAt = WireTime.parse(d.postCheckedAt) ?: now, hidden = d.hidden, reviewStage = d.reviewStage,
                nextReviewOn = d.nextReviewOn?.let { LocalDate.parse(it).toEpochDay() }, inWrongNote = d.inWrongNote,
                correctStreak = d.correctStreak, lastResult = d.lastResult, lastAttemptedAt = WireTime.parse(d.lastAttemptedAt),
                createdAt = WireTime.parse(d.createdAt) ?: local?.createdAt ?: now,
                updatedAt = if (markDirty) now else WireTime.parse(d.updatedAt) ?: now,
                deletedAt = null, serverVersion = version, dirty = markDirty,
            ),
        )
    }

    private suspend fun storeAttempt(uid: String, deleted: Boolean, data: JsonElement?, force: Boolean) {
        val local = dao.attempt(uid)
        if (deleted) {
            if (local != null && (force || !local.dirty)) dao.deleteAttempt(uid)
            return
        }
        if (local != null) {
            if (force) dao.attemptSynced(uid)
            return
        }
        val d = decode<AttemptData>(data)
        dao.upsertAttempt(AttemptEntity(uid, d.questionUid, d.result, d.answer, requireNotNull(WireTime.parse(d.attemptedAt)), dirty = false))
    }

    /* 서버에 행이 없다고 끝난 경우(폰에서 만들고 지운 행 등): 폰의 삭제 표시 행을 정리한다 */
    private suspend fun settleWithoutRow(type: String, uid: String) {
        when (type) {
            SyncType.CATEGORY -> dao.category(uid)?.takeIf { it.deletedAt != null }?.let { dao.deleteCategory(uid) }
            SyncType.POST -> dao.post(uid)?.let { if (it.deletedAt != null) dao.upsertPost(it.copy(dirty = false)) }
            SyncType.NOTE -> dao.note(uid)?.takeIf { it.deletedAt != null }?.let { dao.deleteNote(uid) }
            SyncType.QUESTION -> dao.question(uid)?.takeIf { it.deletedAt != null }?.let {
                dao.deleteAttemptsOf(uid)
                dao.deleteQuestion(uid)
            }
            SyncType.ATTEMPT -> dao.attemptSynced(uid)
        }
    }

    private suspend fun unchangedSince(type: String, uid: String, snapshot: Instant): Boolean = when (type) {
        SyncType.CATEGORY -> dao.category(uid)?.updatedAt
        SyncType.POST -> dao.post(uid)?.updatedAt
        SyncType.NOTE -> dao.note(uid)?.updatedAt
        SyncType.QUESTION -> dao.question(uid)?.updatedAt
        else -> null
    }.let { it == null || it == snapshot }

    private suspend fun setVersion(type: String, uid: String, version: Long) {
        when (type) {
            SyncType.CATEGORY -> dao.setCategoryVersion(uid, version)
            SyncType.POST -> dao.setPostVersion(uid, version)
            SyncType.NOTE -> dao.setNoteVersion(uid, version)
            SyncType.QUESTION -> dao.setQuestionVersion(uid, version)
            SyncType.ATTEMPT -> dao.attemptSynced(uid)
        }
    }

    private suspend fun version(type: String, uid: String): Long? = when (type) {
        SyncType.CATEGORY -> dao.category(uid)?.serverVersion
        SyncType.POST -> dao.post(uid)?.serverVersion
        SyncType.NOTE -> dao.note(uid)?.serverVersion
        SyncType.QUESTION -> dao.question(uid)?.serverVersion
        else -> null
    }

    /** 폰 행의 지금 내용(보낼 모양). 행이 없으면 null. */
    suspend fun localData(type: String, uid: String): JsonElement? = when (type) {
        SyncType.CATEGORY -> dao.category(uid)?.toData()
        SyncType.POST -> dao.post(uid)?.toData()
        SyncType.NOTE -> dao.note(uid)?.toData()
        SyncType.QUESTION -> dao.question(uid)?.toData()
        SyncType.ATTEMPT -> dao.attempt(uid)?.toData()
        else -> null
    }

    private suspend fun logConflict(type: String, uid: String, kind: String, data: JsonElement) {
        dao.insertConflict(SyncConflictEntity(type = type, uid = uid, title = titleOf(type, data), kind = kind, dataJson = data.toString(), createdAt = now()))
    }

    private suspend fun freeSlug(base: String): String {
        var slug = base
        var n = 2
        while (dao.postBySlug(slug) != null) slug = "$base-${n++}"
        return slug
    }

    companion object {
        fun typeLabel(type: String): String = when (type) {
            SyncType.CATEGORY -> "카테고리"
            SyncType.POST -> "글"
            SyncType.NOTE -> "필기"
            SyncType.QUESTION -> "문제"
            SyncType.ATTEMPT -> "풀이 기록"
            else -> type
        }

        /** 충돌 기록 목록에 보일 짧은 제목. */
        fun titleOf(type: String, data: JsonElement): String {
            val o = runCatching { data.jsonObject }.getOrNull()
            fun text(key: String) = (o?.get(key) as? JsonPrimitive)?.content
            val raw = when (type) {
                SyncType.CATEGORY -> text("label")
                SyncType.POST -> text("title")
                SyncType.QUESTION -> text("question")
                SyncType.NOTE -> "필기 (블록 ${text("blockIndex") ?: "?"})"
                else -> null
            } ?: typeLabel(type)
            return if (raw.length > 60) raw.take(60) + "…" else raw
        }
    }
}
