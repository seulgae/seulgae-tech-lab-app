package com.seulgae.techlab.app.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

/**
 * 서버 JSON 모양 읽기: 오프셋 붙은 시각, 모르는 칸, 지운 행(data=null). null 칸은 보내지 않는다(서버는 없는 칸을 null 로 읽음).
 *
 * @author 길태형
 * @version 1.0, 동기화
 */
class SyncWireTest {
    @Test
    fun readsServerChangesWithOffsetsAndUnknownFields() {
        val json = """
            {"changes":[
              {"type":"post","uid":"u1","version":3,"deleted":false,"extra":1,
               "data":{"slug":"a","title":"T","summary":"","bodyMd":"B","categoryUid":null,"tags":["x"],"status":"done",
                       "doneAt":"2026-12-15T10:00:00+09:00","contentChangedAt":"2026-12-15T10:00:00+09:00",
                       "createdAt":"2026-12-15T10:00:00+09:00","updatedAt":"2026-12-15T10:00:00+09:00","deletedAt":null,"newField":"?"}},
              {"type":"note","uid":"u2","version":4,"deleted":true,"data":null}
            ],"next":4,"hasMore":false}
        """.trimIndent()

        val page = SyncJson.decodeFromString<ChangesResponse>(json)

        assertEquals(4L, page.next)
        val post = SyncJson.decodeFromJsonElement(PostData.serializer(), page.changes[0].data!!)
        assertEquals(listOf("x"), post.tags)
        assertEquals(Instant.parse("2026-12-15T01:00:00Z"), WireTime.parse(post.doneAt))
        assertNull(page.changes[1].data)
    }

    @Test
    fun pushRequestOmitsNullsAndSendsIsoTime() {
        val body = SyncJson.encodeToString(
            PushRequest.serializer(),
            PushRequest(listOf(PushChange("category", "c1", null, WireTime.format(Instant.parse("2026-12-15T01:00:00Z")), false, null))),
        )

        assertEquals(
            """{"changes":[{"type":"category","uid":"c1","changedAt":"2026-12-15T01:00:00Z","deleted":false}]}""",
            body,
        )
    }
}
