package com.seulgae.techlab.app.sync.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import com.seulgae.techlab.app.note.data.NoteEntity
import com.seulgae.techlab.app.post.data.CategoryEntity
import com.seulgae.techlab.app.post.data.PostEntity
import com.seulgae.techlab.app.study.data.AttemptEntity
import com.seulgae.techlab.app.study.data.QuestionEntity
import kotlinx.coroutines.flow.Flow

/**
 * 동기화가 쓰는 조회·쓰기. 화면용 DAO 와 달리 삭제 표시한 행도 다룬다.
 *
 * @author 길태형
 * @version 1.0, 동기화
 */
@Dao
interface SyncDao {
    /* 보낼 행(만든 순서대로) */
    @Query("SELECT * FROM category WHERE dirty = 1 ORDER BY createdAt, uid LIMIT :limit")
    suspend fun dirtyCategories(limit: Int): List<CategoryEntity>

    @Query("SELECT * FROM post WHERE dirty = 1 ORDER BY createdAt, uid LIMIT :limit")
    suspend fun dirtyPosts(limit: Int): List<PostEntity>

    @Query("SELECT * FROM note WHERE dirty = 1 ORDER BY createdAt, uid LIMIT :limit")
    suspend fun dirtyNotes(limit: Int): List<NoteEntity>

    @Query("SELECT * FROM question WHERE dirty = 1 ORDER BY createdAt, uid LIMIT :limit")
    suspend fun dirtyQuestions(limit: Int): List<QuestionEntity>

    @Query("SELECT * FROM question_attempt WHERE dirty = 1 ORDER BY attemptedAt, uid LIMIT :limit")
    suspend fun dirtyAttempts(limit: Int): List<AttemptEntity>

    @Query(
        "SELECT (SELECT COUNT(*) FROM category WHERE dirty = 1) + (SELECT COUNT(*) FROM post WHERE dirty = 1) + " +
            "(SELECT COUNT(*) FROM note WHERE dirty = 1) + (SELECT COUNT(*) FROM question WHERE dirty = 1) + " +
            "(SELECT COUNT(*) FROM question_attempt WHERE dirty = 1)",
    )
    fun observeDirtyCount(): Flow<Int>

    @Query("SELECT * FROM category WHERE uid = :uid")
    suspend fun category(uid: String): CategoryEntity?

    @Query("SELECT * FROM post WHERE uid = :uid")
    suspend fun post(uid: String): PostEntity?

    @Query("SELECT * FROM note WHERE uid = :uid")
    suspend fun note(uid: String): NoteEntity?

    @Query("SELECT * FROM question WHERE uid = :uid")
    suspend fun question(uid: String): QuestionEntity?

    @Query("SELECT * FROM question_attempt WHERE uid = :uid")
    suspend fun attempt(uid: String): AttemptEntity?

    @Query("SELECT * FROM category WHERE normalized = :normalized")
    suspend fun categoryByNormalized(normalized: String): CategoryEntity?

    @Query("SELECT * FROM post WHERE slug = :slug")
    suspend fun postBySlug(slug: String): PostEntity?

    @Upsert
    suspend fun upsertCategory(row: CategoryEntity)

    @Upsert
    suspend fun upsertPost(row: PostEntity)

    @Upsert
    suspend fun upsertNote(row: NoteEntity)

    @Upsert
    suspend fun upsertQuestion(row: QuestionEntity)

    @Upsert
    suspend fun upsertAttempt(row: AttemptEntity)

    @Query("DELETE FROM category WHERE uid = :uid")
    suspend fun deleteCategory(uid: String)

    @Query("DELETE FROM note WHERE uid = :uid")
    suspend fun deleteNote(uid: String)

    @Query("DELETE FROM question WHERE uid = :uid")
    suspend fun deleteQuestion(uid: String)

    @Query("DELETE FROM question_attempt WHERE uid = :uid")
    suspend fun deleteAttempt(uid: String)

    @Query("DELETE FROM question_attempt WHERE questionUid = :questionUid")
    suspend fun deleteAttemptsOf(questionUid: String)

    /** 카테고리를 합칠 때 글이 가리키는 카테고리를 바꾼다(to 가 null 이면 카테고리 없음). */
    @Query("UPDATE post SET categoryUid = :to WHERE categoryUid = :from")
    suspend fun remapCategory(from: String, to: String?)

    @Query("UPDATE category SET serverVersion = :version WHERE uid = :uid")
    suspend fun setCategoryVersion(uid: String, version: Long)

    @Query("UPDATE post SET serverVersion = :version WHERE uid = :uid")
    suspend fun setPostVersion(uid: String, version: Long)

    @Query("UPDATE note SET serverVersion = :version WHERE uid = :uid")
    suspend fun setNoteVersion(uid: String, version: Long)

    @Query("UPDATE question SET serverVersion = :version WHERE uid = :uid")
    suspend fun setQuestionVersion(uid: String, version: Long)

    @Query("UPDATE question_attempt SET dirty = 0 WHERE uid = :uid")
    suspend fun attemptSynced(uid: String)

    @Insert
    suspend fun insertConflict(row: SyncConflictEntity)

    @Query("SELECT * FROM sync_conflict ORDER BY createdAt DESC, id DESC")
    fun observeConflicts(): Flow<List<SyncConflictEntity>>

    @Query("SELECT * FROM sync_conflict WHERE id = :id")
    suspend fun conflict(id: Long): SyncConflictEntity?

    @Query("DELETE FROM sync_conflict WHERE id = :id")
    suspend fun deleteConflict(id: Long)
}
