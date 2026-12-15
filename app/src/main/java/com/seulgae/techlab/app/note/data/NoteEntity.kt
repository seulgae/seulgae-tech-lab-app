package com.seulgae.techlab.app.note.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant

/**
 * 글 위 손글씨 필기(획 묶음 하나). 서버 tb_lab_note 와 같은 내용에 동기화용 열을 더했다.
 * 서버는 필기를 실제로 지우지만, 폰은 지운 사실을 서버에 알려야 해서 deletedAt 으로 표시만 한다.
 *
 * @author 길태형
 * @version 1.0, 손글씨 필기
 */
@Entity(tableName = "note", indices = [Index(value = ["postUid"])])
data class NoteEntity(
    /** 폰과 서버가 같은 행을 알아보는 uid(폰에서 만든 필기는 폰이 만든다) */
    @PrimaryKey val uid: String,
    /** 서버 필기 id(동기화 전이면 null) */
    val serverId: Long?,
    /** 글 uid(post.uid) */
    val postUid: String,
    /** 필기를 붙인 본문 블록 순번(웹 data-block-index) */
    val blockIndex: Int,
    /** 쓸 때 그 블록 글자의 해시 */
    val blockHash: String,
    /** 기준점의 블록 안 가로 위치(폭 대비 비율) */
    val anchorX: Double,
    /** 기준점의 블록 안 세로 위치(높이 대비 비율) */
    val anchorY: Double,
    /** 쓸 때의 블록 폭 */
    val refWidth: Double,
    /** pen, highlighter */
    val tool: String,
    /** #rrggbb 소문자 */
    val color: String,
    /** 기본 굵기(refWidth 기준) */
    val width: Double,
    /** 획 목록 JSON: [[[x, y, 필압], ...], ...] (서버와 같은 형식) */
    val strokes: String,
    /** 글에 반영함 표시 */
    val resolved: Boolean,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant?,
    /** 마지막으로 받은 서버 변경 번호 */
    val serverVersion: Long?,
    /** 서버에 보내야 할 변경이 있으면 true */
    val dirty: Boolean,
)
