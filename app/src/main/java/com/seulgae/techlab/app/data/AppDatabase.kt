package com.seulgae.techlab.app.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.seulgae.techlab.app.post.data.CategoryEntity
import com.seulgae.techlab.app.post.data.PostDao
import com.seulgae.techlab.app.post.data.PostEntity

/**
 * 앱의 Room 데이터베이스. 첫 배포 전이라 엔티티를 더해도 version 1 을 유지한다.
 *
 * @author 길태형
 * @version 1.0, 로컬 글
 */
@Database(entities = [CategoryEntity::class, PostEntity::class], version = 1, exportSchema = true)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun postDao(): PostDao

    companion object {
        const val NAME = "techlab.db"
    }
}
