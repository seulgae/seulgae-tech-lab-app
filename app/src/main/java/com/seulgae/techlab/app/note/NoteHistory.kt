package com.seulgae.techlab.app.note

/** 되돌리기 기록 최대 개수. */
const val HISTORY_LIMIT = 100

/** 지울 획: 묶음 key 와 그 묶음 안 획 순번(같은 상태에서 계산해 바로 쓴다). */
data class StrokeHit(val key: String, val strokeIndex: Int)

/**
 * 필기 상태와 되돌리기 기록(웹 noteState.js 이식, 불변).
 * 획을 더하거나 지우면 이전 groups 를 past 에 쌓는다. 반영함·다시 고정 같은 속성은 기록 전체에 함께 적용해
 * 되돌리기로 획을 되살려도 그 표시는 바뀌지 않는다.
 *
 * @author 길태형
 * @version 1.0, 손글씨 필기
 */
data class NoteState(
    val groups: List<NoteGroup> = emptyList(),
    val past: List<List<NoteGroup>> = emptyList(),
    val future: List<List<NoteGroup>> = emptyList(),
) {
    val canUndo: Boolean get() = past.isNotEmpty()
    val canRedo: Boolean get() = future.isNotEmpty()

    private fun commit(next: List<NoteGroup>) = NoteState(next, (past + listOf(groups)).takeLast(HISTORY_LIMIT), emptyList())

    /** 획 하나: groupKey 묶음이 있으면 거기에, 없으면 newGroup 으로 새 묶음. */
    fun addStroke(groupKey: String?, newGroup: NoteGroup?, stroke: List<NotePoint>): NoteState {
        if (groupKey != null && groups.any { it.key == groupKey }) {
            return commit(groups.map { if (it.key == groupKey) it.copy(strokes = it.strokes + listOf(stroke)) else it })
        }
        requireNotNull(newGroup) { "새 묶음이 필요합니다" }
        return commit(groups + newGroup.copy(strokes = listOf(stroke)))
    }

    /** 획들을 지운다. 획이 모두 지워진 묶음은 없앤다. merge 면 같은 지우개 동작으로 보고 기록을 쌓지 않는다. */
    fun eraseStrokes(hits: List<StrokeHit>, merge: Boolean): NoteState {
        if (hits.isEmpty()) return this
        val next = groups.mapNotNull { g ->
            val remove = hits.filter { it.key == g.key }.map { it.strokeIndex }.toSet()
            if (remove.isEmpty()) g else g.copy(strokes = g.strokes.filterIndexed { i, _ -> i !in remove }).takeIf { it.strokes.isNotEmpty() }
        }
        return if (merge) copy(groups = next) else commit(next)
    }

    /** 묶음 하나를 지운다. */
    fun removeGroup(key: String): NoteState = commit(groups.filter { it.key != key })

    /** 획이 아닌 속성을 현재와 기록 모두에 적용한다. */
    fun patchGroup(key: String, patch: (NoteGroup) -> NoteGroup): NoteState {
        val apply = { list: List<NoteGroup> -> list.map { if (it.key == key) patch(it) else it } }
        return NoteState(apply(groups), past.map(apply), future.map(apply))
    }

    fun undo(): NoteState = if (past.isEmpty()) this else NoteState(past.last(), past.dropLast(1), listOf(groups) + future)

    fun redo(): NoteState = if (future.isEmpty()) this else NoteState(future.first(), past + listOf(groups), future.drop(1))
}

/** 저장할 변화. deletes 는 묶음 key. */
data class NoteDiff(val creates: List<NoteGroup>, val updates: List<NoteGroup>, val deletes: List<String>)

/** 마지막 저장 상태와 비교해 바뀐 것만 고른다. */
fun diffForSave(groups: List<NoteGroup>, saved: Map<String, NoteGroup>): NoteDiff {
    val keys = groups.map { it.key }.toSet()
    return NoteDiff(
        creates = groups.filter { it.key !in saved },
        updates = groups.filter { it.key in saved && saved[it.key] != it },
        deletes = saved.keys.filter { it !in keys },
    )
}
