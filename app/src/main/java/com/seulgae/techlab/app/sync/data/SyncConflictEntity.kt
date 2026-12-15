package com.seulgae.techlab.app.sync.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.Instant

/**
 * 동기화 충돌에서 진 쪽 내용(설계 5.4-3). 설정 화면에서 보고 복사하거나 되살린다.
 * kind: server_won(폰 내용이 졌다 → dataJson 은 폰 내용) · phone_won(서버 내용이 졌다 → dataJson 은 서버의 이전 내용).
 * dataJson 은 서버와 주고받는 모양(*Data)이라 되살릴 때 그대로 다시 쓴다.
 *
 * @author 길태형
 * @version 1.0, 동기화
 */
@Entity(tableName = "sync_conflict")
data class SyncConflictEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val uid: String,
    val title: String,
    val kind: String,
    val dataJson: String,
    val createdAt: Instant,
)
