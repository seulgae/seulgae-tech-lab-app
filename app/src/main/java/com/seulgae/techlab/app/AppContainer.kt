package com.seulgae.techlab.app

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import com.seulgae.techlab.app.data.AppDatabase
import com.seulgae.techlab.app.note.PenSettingsStore
import com.seulgae.techlab.app.note.data.NoteRepository
import com.seulgae.techlab.app.post.data.PostRepository
import com.seulgae.techlab.app.search.RecentSearchStore
import java.time.Clock

/* 앱 설정 DataStore(프로세스에 하나만) */
private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * 수동 의존성 컨테이너. 시각은 항상 [clock]에서 구한다(테스트에서 고정 가능).
 *
 * @author 길태형
 * @version 1.2, 필기 저장소·도구 설정 추가
 */
class AppContainer(
    val context: Context,
    val clock: Clock = Clock.systemDefaultZone(),
) {
    val database: AppDatabase by lazy {
        Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME).build()
    }

    val postRepository: PostRepository by lazy { PostRepository(database.postDao(), database, clock) }

    val recentSearchStore: RecentSearchStore by lazy { RecentSearchStore(context.settingsDataStore) }

    val noteRepository: NoteRepository by lazy { NoteRepository(database.noteDao(), clock) }

    val penSettingsStore: PenSettingsStore by lazy { PenSettingsStore(context.settingsDataStore) }
}
