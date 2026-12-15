package com.seulgae.techlab.app.markdown

/**
 * 필기를 붙이는 블록 기준점. 웹 `data-block-index`·`data-block-hash` 와 같은 값이다.
 *
 * @author 길태형
 * @version 1.0, 마크다운 렌더러
 */
data class BlockAnchor(val index: Int, val hash: String)

/** 기준점 하나와 그 블록의 웹 태그 이름(h1, p, li, pre, table, blockquote), 해시를 낸 글자(문제 근거 찾기용). */
data class AnchorEntry(val tag: String, val anchor: BlockAnchor, val text: String = "")

/** 목차 한 줄. */
data class MdHeading(val id: String, val text: String, val depth: Int, val blockIndex: Int)

/** 콜아웃 종류와 제목(웹 remarkCallout 과 같은 이름). */
enum class CalloutKind(val label: String) { NOTE("참고"), TIP("팁"), WARNING("주의") }

/** 표 칸 정렬. */
enum class ColumnAlign { NONE, LEFT, CENTER, RIGHT }

/** 글 안의 짧은 조각(문단·제목·표 칸 안). */
sealed interface MdInline {
    data class Text(val text: String) : MdInline
    data class Code(val code: String) : MdInline
    data class Bold(val children: List<MdInline>) : MdInline
    data class Italic(val children: List<MdInline>) : MdInline
    data class Strike(val children: List<MdInline>) : MdInline
    data class Link(val url: String, val children: List<MdInline>) : MdInline
    data class Image(val alt: String, val url: String) : MdInline

    /** 줄바꿈. hard 가 아니면 문단 안에서 이어지는 줄(화면에서는 띄어쓰기). */
    data class Break(val hard: Boolean) : MdInline

    /** 날 HTML. 웹처럼 글자 그대로 보여 주지만 해시 글자에서는 빠진다. */
    data class RawHtml(val html: String) : MdInline
}

/** 본문 블록. anchor 가 있는 블록에 필기를 붙일 수 있다. */
sealed interface MdBlock {
    data class Heading(val level: Int, val inlines: List<MdInline>, val id: String, val anchor: BlockAnchor) : MdBlock

    /** anchor 가 null 이면 빽빽한 목록 항목 안의 글(웹에서 p 로 감싸지 않음)이다. */
    data class Paragraph(val inlines: List<MdInline>, val anchor: BlockAnchor?) : MdBlock

    data class ListBlock(val ordered: Boolean, val start: Int, val tight: Boolean, val items: List<ListItem>) : MdBlock

    /** checked 가 null 이면 할 일 항목이 아니다. */
    data class ListItem(val children: List<MdBlock>, val checked: Boolean?, val anchor: BlockAnchor) : MdBlock

    data class CodeBlock(val language: String, val code: String, val anchor: BlockAnchor) : MdBlock

    data class Table(
        val header: List<List<MdInline>>,
        val rows: List<List<List<MdInline>>>,
        val aligns: List<ColumnAlign>,
        val anchor: BlockAnchor,
    ) : MdBlock

    data class Quote(val children: List<MdBlock>, val anchor: BlockAnchor) : MdBlock

    data class Callout(val kind: CalloutKind, val titleAnchor: BlockAnchor, val children: List<MdBlock>) : MdBlock {
        val label: String get() = kind.label
    }

    data class Details(val title: String, val children: List<MdBlock>) : MdBlock

    data object Rule : MdBlock

    data class RawHtml(val html: String) : MdBlock
}

/**
 * 파싱한 글. anchors 는 웹과 같은 순서의 기준점 목록이다.
 *
 * @author 길태형
 * @version 1.0, 마크다운 렌더러
 */
data class MdDocument(val blocks: List<MdBlock>, val headings: List<MdHeading>, val anchors: List<AnchorEntry>)

/** 조각들의 글자(해시·목차용). 날 HTML 과 이미지는 빠진다(웹 hast 의 글자와 같게). */
fun inlineText(inlines: List<MdInline>): String = buildString {
    fun walk(list: List<MdInline>) {
        for (i in list) {
            when (i) {
                is MdInline.Text -> append(i.text)
                is MdInline.Code -> append(i.code)
                is MdInline.Bold -> walk(i.children)
                is MdInline.Italic -> walk(i.children)
                is MdInline.Strike -> walk(i.children)
                is MdInline.Link -> walk(i.children)
                is MdInline.Break -> append('\n')
                is MdInline.Image, is MdInline.RawHtml -> Unit
            }
        }
    }
    walk(inlines)
}
