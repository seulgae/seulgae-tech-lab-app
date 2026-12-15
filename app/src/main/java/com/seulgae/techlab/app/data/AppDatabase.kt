package com.seulgae.techlab.app.data

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.seulgae.techlab.app.note.data.NoteDao
import com.seulgae.techlab.app.note.data.NoteEntity
import com.seulgae.techlab.app.post.data.CategoryEntity
import com.seulgae.techlab.app.post.data.PostDao
import com.seulgae.techlab.app.post.data.PostEntity

/**
 * 앱의 Room 데이터베이스. 1단계 APK 를 깔아 둔 폰의 글이 지워지지 않게 버전을 올릴 때는 자동 이전을 둔다.
 *
 * @author 길태형
 * @version 1.1, 필기 표 추가(v2)
 */
@Database(
    entities = [CategoryEntity::class, PostEntity::class, NoteEntity::class],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun postDao(): PostDao

    abstract fun noteDao(): NoteDao

    companion object {
        const val NAME = "techlab.db"
    }
}
