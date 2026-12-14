package com.seulgae.techlab.app.post.data

import androidx.room.withTransaction
import com.seulgae.techlab.app.data.AppDatabase
import com.seulgae.techlab.app.post.Post
import com.seulgae.techlab.app.post.PostError
import com.seulgae.techlab.app.post.PostForm
import com.seulgae.techlab.app.post.PostRules
import com.seulgae.techlab.app.post.PostStatus
import com.seulgae.techlab.app.search.SearchQuery
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Instant
import java.util.UUID

/**
 * 글 저장소(폰 안). 모든 변경은 `updatedAt` 을 지금으로 바꾸고 `dirty` 를 켜서 다음 동기화 때 서버로 보내게 한다.
 * 규칙은 서버와 같다: slug 는 한 번 쓰면(삭제된 글 포함) 다시 못 쓰고 바꿀 수 없으며, 정리 완료로 바꿀 때 doneAt 을 채운다.
 *
 * @author 길태형
 * @version 1.0, 로컬 글
 */
class PostRepository(
    private val dao: PostDao,
    private val db: AppDatabase,
    private val clock: Clock,
) {
    private fun now(): Instant = clock.instant()

    /** 글 목록(최신 작성 먼저). [status]·[categoryUid]가 null 이면 거르지 않는다. */
    fun observeList(status: PostStatus?, categoryUid: String?): Flow<List<Post>> =
        dao.observeList(status?.code, categoryUid).map { rows -> rows.map { it.toPost() } }

    /** 카테고리별 글 수(그 상태의 글이 있는 카테고리만). */
    fun observeCategoryCounts(status: PostStatus?): Flow<List<CategoryCount>> = dao.observeCategoryCounts(status?.code)

    /** 카테고리 이름 목록(글쓰기 제안용). */
    fun observeCategoryLabels(): Flow<List<String>> = dao.observeCategories().map { list -> list.map { it.label } }

    /** 제목·요약·본문 부분 일치 검색(서버와 같은 방식, 최신 작성 먼저). 빈 검색어는 빈 목록. */
    suspend fun search(input: String): List<Post> {
        val pattern = SearchQuery.toLikePattern(input) ?: return emptyList()
        return dao.search(pattern).map { it.toPost() }
    }

    /** 삭제되지 않은 글 하나. */
    suspend fun get(slug: String): Post? = dao.getLive(slug)?.toPost()

    /** 새 글을 저장한다. */
    suspend fun create(form: PostForm): Result<Post> = runCatching {
        PostRules.validate(form)?.let { throw PostError(it) }
        db.withTransaction {
            // 삭제된 글의 slug 도 다시 쓰지 않는다(웹·서버와 같음)
            if (dao.findAnyBySlug(form.slug) != null) throw PostError("이미 있는 주소(slug)입니다: ${form.slug}")
            val now = now()
            dao.insertPost(
                PostEntity(
                    uid = UUID.randomUUID().toString(),
                    slug = form.slug,
                    title = form.title.trim(),
                    summary = form.summary.trim(),
                    bodyMd = form.bodyMd,
                    categoryUid = resolveCategory(form.categoryName, now),
                    tags = PostRules.parseTags(form.tagsText),
                    status = form.status.code,
                    createdAt = now,
                    updatedAt = now,
                    contentChangedAt = now,
                    doneAt = if (form.status == PostStatus.DONE) now else null,
                    deletedAt = null,
                    serverVersion = null,
                    dirty = true,
                ),
            )
        }
        requireNotNull(get(form.slug))
    }

    /** 글을 고친다. 주소(slug)는 바꿀 수 없다. */
    suspend fun update(slug: String, form: PostForm): Result<Post> = runCatching {
        if (form.slug != slug) throw PostError("주소(slug)는 바꿀 수 없습니다.")
        PostRules.validate(form)?.let { throw PostError(it) }
        db.withTransaction {
            val old = dao.getLive(slug)?.post ?: throw PostError("글을 찾을 수 없습니다.")
            val now = now()
            val title = form.title.trim()
            dao.updatePost(
                withStatus(old, form.status, now).copy(
                    title = title,
                    summary = form.summary.trim(),
                    bodyMd = form.bodyMd,
                    categoryUid = resolveCategory(form.categoryName, now),
                    tags = PostRules.parseTags(form.tagsText),
                    contentChangedAt = if (old.title != title || old.bodyMd != form.bodyMd) now else old.contentChangedAt,
                    updatedAt = now,
                    dirty = true,
                ),
            )
        }
        requireNotNull(get(slug))
    }

    /** 상태(정리 중 ↔ 정리 완료)만 바꾼다. */
    suspend fun setStatus(slug: String, status: PostStatus) {
        db.withTransaction {
            val old = dao.getLive(slug)?.post ?: return@withTransaction
            if (old.status == status.code) return@withTransaction
            val now = now()
            dao.updatePost(withStatus(old, status, now).copy(updatedAt = now, dirty = true))
        }
    }

    /** 삭제 표시만 한다(목록·검색에서 빠지고, slug 는 다시 못 쓴다). */
    suspend fun delete(slug: String) {
        db.withTransaction {
            val old = dao.getLive(slug)?.post ?: return@withTransaction
            val now = now()
            dao.updatePost(old.copy(deletedAt = now, updatedAt = now, dirty = true))
        }
    }

    /* 상태가 바뀔 때만 doneAt 을 다시 정한다(서버 Post.changeStatus 와 같음) */
    private fun withStatus(post: PostEntity, status: PostStatus, now: Instant): PostEntity =
        if (post.status == status.code) post
        else post.copy(status = status.code, doneAt = if (status == PostStatus.DONE) now else null)

    /* 카테고리 이름 → uid. 비었으면 null, 없으면 새로 만든다(대소문자·앞뒤 공백 무시, 삭제된 같은 이름은 되살린다). */
    private suspend fun resolveCategory(name: String, now: Instant): String? {
        val label = name.trim()
        if (label.isEmpty()) return null
        val normalized = label.lowercase()
        val found = dao.findCategory(normalized)
        if (found != null) {
            if (found.deletedAt != null) dao.updateCategory(found.copy(deletedAt = null, updatedAt = now, dirty = true))
            return found.uid
        }
        val uid = UUID.randomUUID().toString()
        dao.insertCategory(CategoryEntity(uid, null, label, normalized, now, now, null, null, true))
        return uid
    }
}

/** 조회 결과를 화면용 글로 바꾼다. */
internal fun PostWithCategory.toPost() = Post(
    uid = post.uid,
    slug = post.slug,
    title = post.title,
    summary = post.summary,
    bodyMd = post.bodyMd,
    categoryUid = post.categoryUid,
    categoryLabel = categoryLabel,
    tags = post.tags,
    status = PostStatus.fromCode(post.status),
    createdAt = post.createdAt,
    updatedAt = post.updatedAt,
    doneAt = post.doneAt,
)
