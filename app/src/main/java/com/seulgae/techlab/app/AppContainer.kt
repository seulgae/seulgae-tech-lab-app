package com.seulgae.techlab.app

import com.seulgae.techlab.app.sync.HttpSyncApi
import com.seulgae.techlab.app.sync.KeystoreTokenCipher
import com.seulgae.techlab.app.sync.SyncApi
import com.seulgae.techlab.app.sync.SyncApplier
import com.seulgae.techlab.app.sync.SyncEngine
import com.seulgae.techlab.app.sync.SyncScheduler
import com.seulgae.techlab.app.sync.SyncSettingsStore
import com.seulgae.techlab.app.sync.TokenCipher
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
import com.seulgae.techlab.app.study.data.StudyRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.time.Clock

/* 앱 설정 DataStore(프로세스에 하나만) */
private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * 수동 의존성 컨테이너. 시각은 항상 [clock]에서 구한다(테스트에서 고정 가능).
 *
 * @author 길태형
 * @version 1.3, 동기화 엔진·설정 추가
 */
class AppContainer(
    val context: Context,
    val clock: Clock = Clock.systemDefaultZone(),
    private val syncApi: SyncApi = HttpSyncApi(),
    private val tokenCipher: TokenCipher = KeystoreTokenCipher(),
) {
    /** 화면이 닫혀도 끝까지 해야 하는 일(필기 저장 등)을 돌리는 앱 범위. */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: AppDatabase by lazy {
        Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME).build()
    }

    val postRepository: PostRepository by lazy { PostRepository(database.postDao(), database, clock) }

    val recentSearchStore: RecentSearchStore by lazy { RecentSearchStore(context.settingsDataStore) }

    val noteRepository: NoteRepository by lazy { NoteRepository(database.noteDao(), clock) }

    val penSettingsStore: PenSettingsStore by lazy { PenSettingsStore(context.settingsDataStore) }

    val studyRepository: StudyRepository by lazy { StudyRepository(database, clock) }

    val syncSettings: SyncSettingsStore by lazy {
        SyncSettingsStore(context.settingsDataStore, tokenCipher, BuildConfig.SERVER_URL)
    }

    val syncApplier: SyncApplier by lazy { SyncApplier(database, database.syncDao(), clock) }

    val syncEngine: SyncEngine by lazy { SyncEngine(syncApi, syncSettings, database.syncDao(), syncApplier, clock) }

    val syncScheduler: SyncScheduler by lazy { SyncScheduler(context, appScope, syncEngine) }
}
