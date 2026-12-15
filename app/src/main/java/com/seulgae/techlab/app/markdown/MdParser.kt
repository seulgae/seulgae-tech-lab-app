package com.seulgae.techlab.app.markdown

import org.commonmark.ext.autolink.AutolinkExtension
import org.commonmark.ext.gfm.strikethrough.Strikethrough
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.ext.gfm.tables.TableBlock
import org.commonmark.ext.gfm.tables.TableCell
import org.commonmark.ext.gfm.tables.TableHead
import org.commonmark.ext.gfm.tables.TableRow
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.ext.task.list.items.TaskListItemMarker
import org.commonmark.ext.task.list.items.TaskListItemsExtension
import org.commonmark.node.BlockQuote
import org.commonmark.node.BulletList
import org.commonmark.node.Code
import org.commonmark.node.Emphasis
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.HardLineBreak
import org.commonmark.node.Heading
import org.commonmark.node.HtmlBlock
import org.commonmark.node.HtmlInline
import org.commonmark.node.Image
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.Link
import org.commonmark.node.ListBlock
import org.commonmark.node.ListItem
import org.commonmark.node.Node
import org.commonmark.node.OrderedList
import org.commonmark.node.Paragraph
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.StrongEmphasis
import org.commonmark.node.Text
import org.commonmark.node.ThematicBreak
import org.commonmark.parser.Parser

/**
 * markdown 을 앱 블록 모델로 바꾼다. 웹과 같은 확장을 따른다.
 * - GFM: 표, 취소선, 할 일 목록, 주소 자동 링크
 * - `> [!NOTE|TIP|WARNING]` 인용 → 콜아웃(웹 remarkCallout)
 * - 편집기 `접기` 조각(`<details>` + `<summary>`) → 접기(웹 remarkDetails)
 * - 필기 기준점: 웹 rehypeBlockAnchors 와 같은 블록(h1~h6, p, li, pre, table, blockquote)에 문서 순서로 번호·해시
 *
 * @author 길태형
 * @version 1.0, 마크다운 렌더러
 */
object MdParser {
    private val parser: Parser = Parser.builder()
        .extensions(
            listOf(
                TablesExtension.create(),
                StrikethroughExtension.create(),
                TaskListItemsExtension.create(),
                AutolinkExtension.create(),
            ),
        )
        .build()

    private val CALLOUT = Regex("""^\[!(NOTE|TIP|WARNING)][ \t]*$""", RegexOption.IGNORE_CASE)
    private val DETAILS_OPEN = Regex("""^<details>[ \t]*\r?\n[ \t]*<summary>([^<>\n]*)</summary>[ \t]*$""")
    private val DETAILS_CLOSE = Regex("""^</details>$""")

    /** markdown 글을 파싱한다. */
    fun parse(source: String): MdDocument = Converter().run(parser.parse(source))

    /* 문서 하나를 바꾸는 동안의 상태(기준점 번호, 목차, 제목 id) */
    private class Converter {
        private val anchors = ArrayList<AnchorEntry?>()
        private val headings = ArrayList<MdHeading>()
        private val slugger = Slugger()

        fun run(document: Node): MdDocument {
            val blocks = blocks(children(document))
            return MdDocument(blocks, headings, anchors.map { it!! })
        }

        /* 번호를 먼저 잡고(앞순회), 글자는 자식까지 만든 뒤 채운다 */
        private fun reserve(): Int {
            anchors.add(null)
            return anchors.size - 1
        }

        private fun fill(index: Int, tag: String, text: String): BlockAnchor =
            BlockAnchor(index, hashText(text)).also { anchors[index] = AnchorEntry(tag, it, text) }

        private fun children(node: Node): List<Node> {
            val list = ArrayList<Node>()
            var child = node.firstChild
            while (child != null) {
                list.add(child)
                child = child.next
            }
            return list
        }

        /* 형제 블록들. 접기 조각은 여는 줄부터 닫는 줄까지를 하나로 묶는다 */
        private fun blocks(nodes: List<Node>, tightParagraphs: Boolean = false): List<MdBlock> {
            val out = ArrayList<MdBlock>()
            var i = 0
            while (i < nodes.size) {
                val node = nodes[i]
                val open = (node as? HtmlBlock)?.let { DETAILS_OPEN.find(it.literal.trim()) }
                if (open != null) {
                    val end = closingIndex(nodes, i)
                    if (end > 0) {
                        out.add(MdBlock.Details(open.groupValues[1], blocks(nodes.subList(i + 1, end))))
                        i = end + 1
                        continue
                    }
                }
                block(node, tightParagraphs)?.let(out::add)
                i += 1
            }
            return out
        }

        private fun closingIndex(nodes: List<Node>, from: Int): Int {
            var depth = 1
            for (j in from + 1 until nodes.size) {
                val html = (nodes[j] as? HtmlBlock)?.literal?.trim() ?: continue
                if (DETAILS_OPEN.matches(html)) depth += 1
                else if (DETAILS_CLOSE.matches(html)) {
                    depth -= 1
                    if (depth == 0) return j
                }
            }
            return -1
        }

        private fun block(node: Node, tightParagraph: Boolean): MdBlock? = when (node) {
            is Heading -> {
                val index = reserve()
                val inlines = inlines(node)
                val text = inlineText(inlines)
                val id = slugger.slug(text)
                val anchor = fill(index, "h${node.level}", text)
                headings.add(MdHeading(id, text.replace('\n', ' ').trim(), node.level, index))
                MdBlock.Heading(node.level, inlines, id, anchor)
            }
            is Paragraph -> {
                if (tightParagraph) {
                    MdBlock.Paragraph(inlines(node), null)
                } else {
                    val index = reserve()
                    val inlines = inlines(node)
                    MdBlock.Paragraph(inlines, fill(index, "p", inlineText(inlines)))
                }
            }
            is BlockQuote -> quote(node)
            is ListBlock -> list(node)
            is FencedCodeBlock -> code(node.info.orEmpty().trim().substringBefore(' '), node.literal.orEmpty())
            is IndentedCodeBlock -> code("", node.literal.orEmpty())
            is TableBlock -> table(node)
            is ThematicBreak -> MdBlock.Rule
            is HtmlBlock -> MdBlock.RawHtml(node.literal.orEmpty().trimEnd())
            else -> null
        }

        private fun code(language: String, literal: String): MdBlock {
            val index = reserve()
            return MdBlock.CodeBlock(language, literal.removeSuffix("\n"), fill(index, "pre", literal))
        }

        private fun quote(node: BlockQuote): MdBlock {
            val kind = calloutKind(node)
            if (kind != null) {
                /* aside 는 기준점이 아니고, 제목 문단(p.callout-title)부터 번호를 받는다 */
                val titleIndex = reserve()
                val titleAnchor = fill(titleIndex, "p", kind.label)
                return MdBlock.Callout(kind, titleAnchor, blocks(children(node)))
            }
            val index = reserve()
            val children = blocks(children(node))
            return MdBlock.Quote(children, fill(index, "blockquote", blocksText(children)))
        }

        /* 첫 문단이 `[!KIND]` 한 줄로 시작하면 그 줄을 떼어 내고 종류를 돌려준다 */
        private fun calloutKind(node: BlockQuote): CalloutKind? {
            val first = node.firstChild as? Paragraph ?: return null
            val lead = ArrayList<Text>()
            var cursor = first.firstChild
            while (cursor is Text) {
                lead.add(cursor)
                cursor = cursor.next
            }
            if (lead.isEmpty()) return null
            if (cursor != null && cursor !is SoftLineBreak && cursor !is HardLineBreak) return null
            val match = CALLOUT.find(lead.joinToString("") { it.literal }) ?: return null
            lead.forEach(Node::unlink)
            cursor?.unlink()
            if (first.firstChild == null) first.unlink()
            return CalloutKind.valueOf(match.groupValues[1].uppercase())
        }

        private fun list(node: ListBlock): MdBlock {
            val tight = node.isTight
            val items = children(node).filterIsInstance<ListItem>().map { item ->
                val index = reserve()
                val checked = taskMarker(item)?.isChecked
                val children = blocks(children(item), tightParagraphs = tight)
                MdBlock.ListItem(children, checked, fill(index, "li", blocksText(children)))
            }
            val start = (node as? OrderedList)?.markerStartNumber ?: 1
            return MdBlock.ListBlock(node is OrderedList, start, tight, items)
        }

        /* 할 일 표시는 항목 바로 아래나 첫 문단 맨 앞에 붙는다. 찾으면 떼어 낸다 */
        private fun taskMarker(item: ListItem): TaskListItemMarker? {
            val direct = item.firstChild as? TaskListItemMarker
            val nested = (item.firstChild as? Paragraph)?.firstChild as? TaskListItemMarker
            val marker = direct ?: nested ?: return null
            marker.unlink()
            return marker
        }

        private fun table(node: TableBlock): MdBlock {
            val index = reserve()
            var header: List<List<MdInline>> = emptyList()
            var aligns: List<ColumnAlign> = emptyList()
            val rows = ArrayList<List<List<MdInline>>>()
            for (section in children(node)) {
                for (row in children(section).filterIsInstance<TableRow>()) {
                    val cells = children(row).filterIsInstance<TableCell>()
                    val contents = cells.map { inlines(it) }
                    if (section is TableHead) {
                        header = contents
                        aligns = cells.map { align(it.alignment) }
                    } else {
                        rows.add(contents)
                    }
                }
            }
            val text = (listOf(header) + rows).joinToString(" ") { row -> row.joinToString(" ") { inlineText(it) } }
            return MdBlock.Table(header, rows, aligns, fill(index, "table", text))
        }

        private fun align(alignment: TableCell.Alignment?): ColumnAlign = when (alignment) {
            TableCell.Alignment.LEFT -> ColumnAlign.LEFT
            TableCell.Alignment.CENTER -> ColumnAlign.CENTER
            TableCell.Alignment.RIGHT -> ColumnAlign.RIGHT
            null -> ColumnAlign.NONE
        }

        private fun inlines(node: Node): List<MdInline> = children(node).mapNotNull(::inline)

        private fun inline(node: Node): MdInline? = when (node) {
            is Text -> MdInline.Text(node.literal)
            is Code -> MdInline.Code(node.literal)
            is StrongEmphasis -> MdInline.Bold(inlines(node))
            is Emphasis -> MdInline.Italic(inlines(node))
            is Strikethrough -> MdInline.Strike(inlines(node))
            is Link -> MdInline.Link(node.destination.orEmpty(), inlines(node))
            is Image -> MdInline.Image(inlineText(inlines(node)), node.destination.orEmpty())
            is SoftLineBreak -> MdInline.Break(hard = false)
            is HardLineBreak -> MdInline.Break(hard = true)
            is HtmlInline -> MdInline.RawHtml(node.literal.orEmpty())
            else -> null
        }
    }

    /* 블록들의 글자. 블록 사이는 웹 hast 처럼 줄바꿈(해시에서는 한 칸)으로 잇는다 */
    internal fun blocksText(blocks: List<MdBlock>): String = blocks.joinToString("\n") { blockText(it) }

    private fun blockText(block: MdBlock): String = when (block) {
        is MdBlock.Heading -> inlineText(block.inlines)
        is MdBlock.Paragraph -> inlineText(block.inlines)
        is MdBlock.ListBlock -> block.items.joinToString("\n") { blockText(it) }
        is MdBlock.ListItem -> blocksText(block.children)
        is MdBlock.CodeBlock -> block.code
        is MdBlock.Table -> (listOf(block.header) + block.rows).joinToString("\n") { row ->
            row.joinToString("\n") { inlineText(it) }
        }
        is MdBlock.Quote -> blocksText(block.children)
        is MdBlock.Callout -> block.label + "\n" + blocksText(block.children)
        is MdBlock.Details -> block.title + "\n" + blocksText(block.children)
        MdBlock.Rule, is MdBlock.RawHtml -> ""
    }
}
