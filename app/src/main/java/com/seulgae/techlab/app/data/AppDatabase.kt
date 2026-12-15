package com.seulgae.techlab.app.data

import com.seulgae.techlab.app.sync.data.SyncConflictEntity
import com.seulgae.techlab.app.sync.data.SyncDao
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.seulgae.techlab.app.note.data.NoteDao
import com.seulgae.techlab.app.note.data.NoteEntity
import com.seulgae.techlab.app.study.data.AttemptEntity
import com.seulgae.techlab.app.study.data.QuestionEntity
import com.seulgae.techlab.app.study.data.StudyDao
import com.seulgae.techlab.app.post.data.CategoryEntity
import com.seulgae.techlab.app.post.data.PostDao
import com.seulgae.techlab.app.post.data.PostEntity

/**
 * 앱의 Room 데이터베이스. 1단계 APK 를 깔아 둔 폰의 글이 지워지지 않게 버전을 올릴 때는 자동 이전을 둔다.
 *
 * @author 길태형
 * @version 1.3, 동기화 충돌 기록 표 추가(v4)
 */
@Database(
    entities = [CategoryEntity::class, PostEntity::class, NoteEntity::class, QuestionEntity::class, AttemptEntity::class, SyncConflictEntity::class],
    version = 4,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4)],
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun postDao(): PostDao

    abstract fun noteDao(): NoteDao

    abstract fun studyDao(): StudyDao

    abstract fun syncDao(): SyncDao

    companion object {
        const val NAME = "techlab.db"
    }
}
