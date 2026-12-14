package com.seulgae.techlab.app.post.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * 글·카테고리 DAO. 조회는 삭제 표시된 행을 빼고 돌려준다.
 *
 * @author 길태형
 * @version 1.0, 로컬 글
 */
@Dao
interface PostDao {
    @Query(
        """
        SELECT p.*, c.label AS categoryLabel FROM post p
        LEFT JOIN category c ON c.uid = p.categoryUid
        WHERE p.deletedAt IS NULL
          AND (:status IS NULL OR p.status = :status)
          AND (:categoryUid IS NULL OR p.categoryUid = :categoryUid)
        ORDER BY p.createdAt DESC
        """,
    )
    fun observeList(status: String?, categoryUid: String?): Flow<List<PostWithCategory>>

    @Query(
        """
        SELECT c.uid AS uid, c.label AS label, COUNT(p.uid) AS count FROM category c
        JOIN post p ON p.categoryUid = c.uid AND p.deletedAt IS NULL AND (:status IS NULL OR p.status = :status)
        WHERE c.deletedAt IS NULL
        GROUP BY c.uid ORDER BY c.label
        """,
    )
    fun observeCategoryCounts(status: String?): Flow<List<CategoryCount>>

    @Query("SELECT * FROM category WHERE deletedAt IS NULL ORDER BY label")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query(
        """
        SELECT p.*, c.label AS categoryLabel FROM post p
        LEFT JOIN category c ON c.uid = p.categoryUid
        WHERE p.slug = :slug AND p.deletedAt IS NULL
        """,
    )
    suspend fun getLive(slug: String): PostWithCategory?

    @Query(
        """
        SELECT p.*, c.label AS categoryLabel FROM post p
        LEFT JOIN category c ON c.uid = p.categoryUid
        WHERE p.deletedAt IS NULL
          AND (p.title LIKE :pattern ESCAPE '\' OR p.summary LIKE :pattern ESCAPE '\' OR p.bodyMd LIKE :pattern ESCAPE '\')
        ORDER BY p.createdAt DESC
        """,
    )
    suspend fun search(pattern: String): List<PostWithCategory>

    @Query("SELECT * FROM post WHERE slug = :slug")
    suspend fun findAnyBySlug(slug: String): PostEntity?

    @Query("SELECT * FROM category WHERE normalized = :normalized")
    suspend fun findCategory(normalized: String): CategoryEntity?

    @Insert
    suspend fun insertPost(post: PostEntity)

    @Update
    suspend fun updatePost(post: PostEntity)

    @Insert
    suspend fun insertCategory(category: CategoryEntity)

    @Update
    suspend fun updateCategory(category: CategoryEntity)
}
