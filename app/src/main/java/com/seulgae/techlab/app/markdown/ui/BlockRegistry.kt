package com.seulgae.techlab.app.markdown.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.IntSize
import com.seulgae.techlab.app.markdown.BlockAnchor
import com.seulgae.techlab.app.note.BlockRect

/**
 * 본문 블록의 화면 위치 모음. 필기 층(surface) 기준 사각형을 웹 collectBlocks 처럼 내 준다.
 * 위치는 배치가 바뀔 때(onPlaced)만 갱신되고, 스크롤은 본문 전체가 함께 움직여 상대 위치가 그대로다.
 *
 * @author 길태형
 * @version 1.0, 마크다운 렌더러
 */
class BlockRegistry {
    private var surface: LayoutCoordinates? = null
    private val blocks = HashMap<Int, Pair<String, LayoutCoordinates>>()

    /* 마지막으로 알린 위치. 같은 자리에 다시 놓일 때는 version 을 올리지 않는다(그리기 ↔ 배치가 서로를 계속 부르지 않게) */
    private val lastRects = HashMap<Int, Pair<String, Rect?>>()
    private var lastSurfaceSize: IntSize? = null

    /** 블록 위치가 실제로 바뀌었을 때만 오른다(그리기·입력이 위치를 다시 읽게). */
    var version by mutableIntStateOf(0)
        private set

    fun setSurface(coordinates: LayoutCoordinates) {
        val changed = surface !== coordinates || lastSurfaceSize != coordinates.size
        surface = coordinates
        lastSurfaceSize = coordinates.size
        if (changed) version += 1
    }

    fun report(anchor: BlockAnchor, coordinates: LayoutCoordinates) {
        blocks[anchor.index] = anchor.hash to coordinates
        val now = anchor.hash to rectPx(anchor.index)
        /* 바탕이 아직 없어 위치를 모를 때(null)도 같은 값이면 다시 알리지 않는다. 바탕이 잡히면 setSurface 가 알린다 */
        if (lastRects[anchor.index] != now) {
            lastRects[anchor.index] = now
            version += 1
        }
    }

    /** 블록 사각형(px, surface 기준). 화면에서 빠진 블록(접힌 내용)은 뺀다. */
    fun rectPx(index: Int): Rect? {
        val base = surface?.takeIf { it.isAttached } ?: return null
        val (_, coords) = blocks[index] ?: return null
        if (!coords.isAttached) return null
        return base.localBoundingBoxOf(coords, clipBounds = false)
    }

    /** 블록 윗변의 위치(px, container 기준). 목차에서 그 제목으로 스크롤할 때 쓴다. */
    fun topIn(container: LayoutCoordinates, index: Int): Float? {
        val (_, coords) = blocks[index] ?: return null
        if (!container.isAttached || !coords.isAttached) return null
        return container.localBoundingBoxOf(coords, clipBounds = false).top
    }

    /** 필기 계산용 블록 목록(dp, surface 기준, 순번 차례). */
    fun rects(density: Float): List<BlockRect> = blocks.keys.sorted().mapNotNull { index ->
        val r = rectPx(index) ?: return@mapNotNull null
        BlockRect(index, blocks.getValue(index).first, r.left / density.toDouble(), r.top / density.toDouble(), r.width / density.toDouble(), r.height / density.toDouble())
    }
}

/** 이 블록의 위치를 registry 에 알린다(기준점이 있는 블록만). */
fun Modifier.anchored(registry: BlockRegistry?, anchor: BlockAnchor?): Modifier =
    if (registry == null || anchor == null) this else this.onPlaced { registry.report(anchor, it) }
