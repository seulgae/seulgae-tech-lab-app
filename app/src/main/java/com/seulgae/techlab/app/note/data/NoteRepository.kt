package com.seulgae.techlab.app.note.data

import com.seulgae.techlab.app.note.NoteDiff
import com.seulgae.techlab.app.note.NoteGroup
import com.seulgae.techlab.app.note.NotePoint
import com.seulgae.techlab.app.note.NoteTool
import kotlinx.serialization.json.Json
import java.time.Clock

/**
 * 필기 저장소. 화면이 고른 변화(만들기·바꾸기·지우기)만 쓴다. 바뀐 행은 dirty 로 표시해 동기화 때 보낸다.
 *
 * @author 길태형
 * @version 1.0, 손글씨 필기
 */
class NoteRepository(private val dao: NoteDao, private val clock: Clock) {

    /** 글의 필기 묶음(지운 것 빼고). */
    suspend fun load(postUid: String): List<NoteGroup> = dao.listLive(postUid).map { it.toGroup() }

    /** 변화를 저장한다. 지운 필기를 되살리면(같은 uid 로 만들기) 그 행이 다시 살아난다. */
    suspend fun save(postUid: String, diff: NoteDiff) {
        val now = clock.instant()
        for (g in diff.creates + diff.updates) {
            val old = dao.get(g.key)
            dao.upsert(
                NoteEntity(
                    uid = g.key,
                    serverId = old?.serverId,
                    postUid = postUid,
                    blockIndex = g.blockIndex,
                    blockHash = g.blockHash,
                    anchorX = g.anchorX,
                    anchorY = g.anchorY,
                    refWidth = g.refWidth,
                    tool = g.tool.code,
                    color = g.color,
                    width = g.width,
                    strokes = encodeStrokes(g.strokes),
                    resolved = g.resolved,
                    createdAt = old?.createdAt ?: now,
                    updatedAt = now,
                    deletedAt = null,
                    serverVersion = old?.serverVersion,
                    dirty = true,
                ),
            )
        }
        for (key in diff.deletes) {
            val old = dao.get(key) ?: continue
            if (old.deletedAt == null) dao.upsert(old.copy(deletedAt = now, updatedAt = now, dirty = true))
        }
    }

    private fun NoteEntity.toGroup() = NoteGroup(
        key = uid,
        blockIndex = blockIndex,
        blockHash = blockHash,
        anchorX = anchorX,
        anchorY = anchorY,
        refWidth = refWidth,
        tool = NoteTool.fromCode(tool),
        color = color,
        width = width,
        strokes = decodeStrokes(strokes),
        resolved = resolved,
    )

    companion object {
        /** 서버 strokes 형식으로. */
        fun encodeStrokes(strokes: List<List<NotePoint>>): String =
            Json.encodeToString(strokes.map { s -> s.map { listOf(it.x, it.y, it.p) } })

        /** 서버 strokes 형식에서(필압이 없으면 기본값). */
        fun decodeStrokes(raw: String): List<List<NotePoint>> =
            Json.decodeFromString<List<List<List<Double>>>>(raw).map { s ->
                s.map { NotePoint(it[0], it[1], it.getOrElse(2) { 0.5 }) }
            }
    }
}
