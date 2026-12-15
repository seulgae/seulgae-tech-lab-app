package com.seulgae.techlab.app.note.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.seulgae.techlab.app.AppContainer
import com.seulgae.techlab.app.note.NoteGroup
import com.seulgae.techlab.app.note.NotePoint
import com.seulgae.techlab.app.note.NoteState
import com.seulgae.techlab.app.note.PenSettings
import com.seulgae.techlab.app.note.PenSettingsStore
import com.seulgae.techlab.app.note.StrokeHit
import com.seulgae.techlab.app.note.data.NoteRepository
import com.seulgae.techlab.app.note.diffForSave
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/** 마지막 변경 뒤 저장하기까지 기다리는 시간(웹 NOTE_SAVE_DELAY_MS 와 같음). */
const val NOTE_SAVE_DELAY_MS = 700L

/**
 * 글 하나의 필기 상태(웹 useNotes 와 같은 역할). 바뀐 묶음만 잠시 뒤 폰 DB 에 저장하고,
 * "필기 끝"과 화면을 떠날 때는 바로 저장한다. 화면을 떠난 뒤의 저장은 앱 범위에서 끝까지 한다.
 *
 * @author 길태형
 * @version 1.0, 손글씨 필기
 */
class NoteViewModel(
    private val repo: NoteRepository,
    private val penStore: PenSettingsStore,
    private val appScope: CoroutineScope,
    private val postUid: String,
    private val saveDelayMs: Long = NOTE_SAVE_DELAY_MS,
) : ViewModel() {
    private val _state = MutableStateFlow(NoteState())
    val state: StateFlow<NoteState> = _state

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded

    val pen: StateFlow<PenSettings> = penStore.pen.stateIn(viewModelScope, SharingStarted.Eagerly, PenSettings.DEFAULT)

    /* 마지막으로 저장한 묶음(key → 내용) */
    private val saved = HashMap<String, NoteGroup>()
    private val saveLock = Mutex()
    private var pending: Job? = null

    init {
        viewModelScope.launch {
            val groups = repo.load(postUid)
            groups.forEach { saved[it.key] = it }
            _state.value = NoteState(groups)
            _loaded.value = true
        }
    }

    /** 새 묶음 key(서버와 같이 쓰는 uid). */
    fun newKey(): String = UUID.randomUUID().toString()

    fun addStroke(groupKey: String?, newGroup: NoteGroup?, stroke: List<NotePoint>) = change { it.addStroke(groupKey, newGroup, stroke) }

    fun erase(hits: List<StrokeHit>, merge: Boolean) = change { it.eraseStrokes(hits, merge) }

    fun removeGroup(key: String) = change { it.removeGroup(key) }

    fun setResolved(key: String, resolved: Boolean) = change { s -> s.patchGroup(key) { it.copy(resolved = resolved) } }

    /** 글이 바뀌어 위치를 확인한 필기를 지금 블록에 다시 고정한다. */
    fun repin(key: String, blockIndex: Int, blockHash: String) =
        change { s -> s.patchGroup(key) { it.copy(blockIndex = blockIndex, blockHash = blockHash) } }

    fun undo() = change { it.undo() }

    fun redo() = change { it.redo() }

    fun setPen(next: PenSettings) {
        viewModelScope.launch { penStore.set(next) }
    }

    /** 필기 끝: 기다리지 않고 바로 저장한다. */
    fun done() = saveNow()

    private fun saveNow() {
        pending?.cancel()
        pending = appScope.launch { flush() }
    }

    private fun change(update: (NoteState) -> NoteState) {
        _state.value = update(_state.value)
        pending?.cancel()
        /* 기다림도 앱 범위에서: 화면을 닫아도 저장은 끝난다 */
        pending = appScope.launch {
            delay(saveDelayMs)
            flush()
        }
    }

    /* 저장 상태와 비교해 바뀐 것만 쓴다(한 번에 하나씩) */
    private suspend fun flush() = saveLock.withLock {
        val diff = diffForSave(_state.value.groups, saved)
        if (diff.creates.isEmpty() && diff.updates.isEmpty() && diff.deletes.isEmpty()) return@withLock
        repo.save(postUid, diff)
        (diff.creates + diff.updates).forEach { saved[it.key] = it }
        diff.deletes.forEach { saved.remove(it) }
    }

    override fun onCleared() {
        /* 화면을 떠날 때 남은 변경을 바로 저장한다 */
        if (pending?.isActive == true) saveNow()
    }

    companion object {
        fun factory(container: AppContainer, postUid: String): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                NoteViewModel(container.noteRepository, container.penSettingsStore, container.appScope, postUid) as T
        }
    }
}
