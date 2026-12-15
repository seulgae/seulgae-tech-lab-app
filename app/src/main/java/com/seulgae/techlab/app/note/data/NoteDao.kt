package com.seulgae.techlab.app.note.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

/**
 * 필기 DAO.
 *
 * @author 길태형
 * @version 1.0, 손글씨 필기
 */
@Dao
interface NoteDao {
    /** 글의 살아 있는 필기(쓴 순서) */
    @Query("SELECT * FROM note WHERE postUid = :postUid AND deletedAt IS NULL ORDER BY createdAt, uid")
    suspend fun listLive(postUid: String): List<NoteEntity>

    /** 지운 것도 포함한 한 행 */
    @Query("SELECT * FROM note WHERE uid = :uid")
    suspend fun get(uid: String): NoteEntity?

    @Upsert
    suspend fun upsert(note: NoteEntity)
}
