package com.seulgae.techlab.app.sync.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.seulgae.techlab.app.AppContainer
import com.seulgae.techlab.app.sync.SyncApplier
import com.seulgae.techlab.app.sync.SyncEngine
import com.seulgae.techlab.app.sync.SyncOutcome
import com.seulgae.techlab.app.sync.SyncSettingsStore
import com.seulgae.techlab.app.sync.data.SyncConflictEntity
import com.seulgae.techlab.app.sync.data.SyncDao
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 설정 화면 상태. error 는 로그인·동기화 실패 문구(사라질 때까지 보임). */
data class SettingsState(
    val serverUrl: String = "",
    val loggedIn: Boolean = false,
    val running: Boolean = false,
    val pending: Int = 0,
    val lastSyncAt: Instant? = null,
    val lastMessage: String? = null,
    val conflicts: List<SyncConflictEntity> = emptyList(),
    val error: String? = null,
    val busy: Boolean = false,
)

/**
 * 설정 화면: 서버 주소, 로그인·로그아웃, 동기화 상태와 지금 동기화, 충돌 기록(되살리기·지우기).
 *
 * @author 길태형
 * @version 1.0, 동기화
 */
class SettingsViewModel(
    private val engine: SyncEngine,
    private val settings: SyncSettingsStore,
    private val dao: SyncDao,
    private val applier: SyncApplier,
) : ViewModel() {
    private val local = MutableStateFlow(Pair<String?, Boolean>(null, false))

    val state: StateFlow<SettingsState> = combine(
        settings.settings, dao.observeDirtyCount(), dao.observeConflicts(), engine.running, local,
    ) { s, pending, conflicts, running, (error, busy) ->
        SettingsState(s.serverUrl, s.token != null, running, pending, s.lastSyncAt, s.lastMessage, conflicts, error, busy)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SettingsState())

    fun saveServerUrl(url: String) {
        viewModelScope.launch { settings.setServerUrl(url) }
    }

    /** 비밀번호로 로그인하고, 되면 바로 한 번 동기화한다. 비밀번호는 저장하지 않는다. */
    fun login(password: String) {
        viewModelScope.launch {
            local.value = null to true
            val result = engine.login(password)
            local.value = result.exceptionOrNull()?.message to false
            if (result.isSuccess) report(engine.run())
        }
    }

    fun logout() {
        viewModelScope.launch { engine.logout() }
    }

    fun syncNow() {
        viewModelScope.launch { report(engine.run()) }
    }

    fun restore(conflict: SyncConflictEntity) {
        viewModelScope.launch {
            runCatching { applier.restore(conflict) }
                .onFailure { local.value = "되살리지 못했습니다: ${it.message}" to false }
        }
    }

    fun dismiss(conflict: SyncConflictEntity) {
        viewModelScope.launch { dao.deleteConflict(conflict.id) }
    }

    fun clearError() {
        local.value = null to local.value.second
    }

    private fun report(outcome: SyncOutcome) {
        local.value = when (outcome) {
            is SyncOutcome.Failed -> outcome.message
            SyncOutcome.NoServer -> "서버 주소를 먼저 넣어 주세요."
            else -> null
        } to false
    }

    companion object {
        fun factory(container: AppContainer) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = SettingsViewModel(
                container.syncEngine, container.syncSettings, container.database.syncDao(), container.syncApplier,
            ) as T
        }
    }
}
