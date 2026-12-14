package com.seulgae.techlab.app.post.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant

/*
 * 동기화 공통 컬럼(모든 동기화 대상 표에 같은 이름으로 둔다)
 * - uid: 폰과 서버가 같은 행을 알아보는 값. 폰에서 만든 행은 폰이 UUID 를 만든다.
 * - serverVersion: 서버에서 마지막으로 받은 행 버전(한 번도 동기화 안 했으면 null).
 * - dirty: 폰에서 바뀌어 아직 서버로 보내지 않았으면 true.
 * - deletedAt: 삭제 표시(실제로 지우지 않아야 삭제도 동기화된다).
 */

/**
 * 카테고리. 이름은 대소문자·앞뒤 공백을 무시하고 하나로 본다([normalized]).
 *
 * @author 길태형
 * @version 1.0, 로컬 글
 */
@Entity(tableName = "category", indices = [Index(value = ["normalized"], unique = true)])
data class CategoryEntity(
    @PrimaryKey val uid: String,
    /** 서버 tb_lab_category.id(아직 서버에 없으면 null) */
    val serverId: String?,
    val label: String,
    val normalized: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant?,
    val serverVersion: Long?,
    val dirty: Boolean,
)

/**
 * 글. 서버 tb_lab_post 와 같은 값을 담고, 카테고리는 uid 로 가리킨다.
 *
 * @author 길태형
 * @version 1.0, 로컬 글
 */
@Entity(tableName = "post", indices = [Index(value = ["slug"], unique = true), Index(value = ["categoryUid"])])
data class PostEntity(
    @PrimaryKey val uid: String,
    val slug: String,
    val title: String,
    val summary: String,
    val bodyMd: String,
    val categoryUid: String?,
    val tags: List<String>,
    /** draft / done */
    val status: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** 제목·본문이 마지막으로 바뀐 시각(서버 content_changed_at) */
    val contentChangedAt: Instant,
    val doneAt: Instant?,
    val deletedAt: Instant?,
    val serverVersion: Long?,
    val dirty: Boolean,
)

/** 글 + 카테고리 이름(목록·상세 조회용). */
data class PostWithCategory(
    @Embedded val post: PostEntity,
    @ColumnInfo(name = "categoryLabel") val categoryLabel: String?,
)

/** 카테고리별 글 수. */
data class CategoryCount(
    val uid: String,
    val label: String,
    val count: Int,
)
