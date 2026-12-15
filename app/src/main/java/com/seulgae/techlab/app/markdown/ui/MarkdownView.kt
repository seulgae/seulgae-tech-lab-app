package com.seulgae.techlab.app.markdown.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seulgae.techlab.app.markdown.CalloutKind
import com.seulgae.techlab.app.markdown.CodeHighlight
import com.seulgae.techlab.app.markdown.ColumnAlign
import com.seulgae.techlab.app.markdown.MdBlock
import com.seulgae.techlab.app.markdown.MdDocument
import com.seulgae.techlab.app.markdown.MdInline
import com.seulgae.techlab.app.markdown.TokenKind
import com.seulgae.techlab.app.ui.theme.TechLabTokens

private val CODE_BG = Color(0xFF111111)
private val INLINE_CODE_BG = Color(0x26FFFFFF)
private val LINK = Color(0xFF7CB7FF)

/* 코드 색(어두운 바탕용) */
private fun tokenColor(kind: TokenKind): Color = when (kind) {
    TokenKind.COMMENT -> Color(0xFF7D8590)
    TokenKind.STRING -> Color(0xFFA5D6FF)
    TokenKind.NUMBER -> Color(0xFF79C0FF)
    TokenKind.KEYWORD -> Color(0xFFFF7B72)
}

private fun calloutColor(kind: CalloutKind): Color = when (kind) {
    CalloutKind.NOTE -> Color(0xFF4493F8)
    CalloutKind.TIP -> Color(0xFF3FB950)
    CalloutKind.WARNING -> Color(0xFFD29922)
}

/**
 * 마크다운 본문(웹 MarkdownView 와 같은 모양). 기준점이 있는 블록은 registry 에 위치를 알린다(필기용).
 *
 * @author 길태형
 * @version 1.0, 마크다운 렌더러
 * @param document 파싱한 글
 * @param registry 블록 위치 모음(필기를 쓰지 않으면 null)
 * @param onLink 링크를 눌렀을 때(주소 그대로)
 */
@Composable
fun MarkdownView(document: MdDocument, registry: BlockRegistry?, onLink: (String) -> Unit, modifier: Modifier = Modifier) {
    val ctx = RenderContext(registry, onLink)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        document.blocks.forEach { ctx.Block(it) }
    }
}

/* 그리는 동안 함께 쓰는 값 */
private class RenderContext(val registry: BlockRegistry?, val onLink: (String) -> Unit) {

    val body = TextStyle(fontSize = 16.sp, lineHeight = 27.sp, color = TechLabTokens.ink)

    @Composable
    fun Block(block: MdBlock) {
        when (block) {
            is MdBlock.Heading -> Heading(block)
            is MdBlock.Paragraph -> Text(
                inline(block.inlines),
                style = body,
                modifier = Modifier.fillMaxWidth().anchored(registry, block.anchor),
            )
            is MdBlock.ListBlock -> ListView(block)
            is MdBlock.ListItem -> Unit
            is MdBlock.CodeBlock -> Code(block)
            is MdBlock.Table -> Table(block)
            is MdBlock.Quote -> Column(
                Modifier
                    .fillMaxWidth()
                    .anchored(registry, block.anchor)
                    .drawBehind { drawRect(TechLabTokens.line, size = size.copy(width = 3.dp.toPx())) }
                    .padding(start = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) { block.children.forEach { Block(it) } }
            is MdBlock.Callout -> Callout(block)
            is MdBlock.Details -> Details(block)
            MdBlock.Rule -> HorizontalDivider(color = TechLabTokens.line)
            is MdBlock.RawHtml -> Text(block.html, style = body.copy(color = TechLabTokens.ink2))
        }
    }

    @Composable
    fun Heading(block: MdBlock.Heading) {
        val size = when (block.level) {
            1 -> 26.sp
            2 -> 22.sp
            3 -> 19.sp
            else -> 17.sp
        }
        Text(
            inline(block.inlines),
            style = TextStyle(fontSize = size, lineHeight = size * 1.35, fontWeight = FontWeight.Bold, color = TechLabTokens.ink),
            modifier = Modifier.fillMaxWidth().padding(top = if (block.level <= 2) 10.dp else 4.dp).anchored(registry, block.anchor),
        )
    }

    @Composable
    fun ListView(list: MdBlock.ListBlock) {
        Column(verticalArrangement = Arrangement.spacedBy(if (list.tight) 4.dp else 10.dp)) {
            list.items.forEachIndexed { i, item ->
                Row(Modifier.fillMaxWidth().anchored(registry, item.anchor)) {
                    val marker = when {
                        item.checked == true -> "☑"
                        item.checked == false -> "☐"
                        list.ordered -> "${list.start + i}."
                        else -> "•"
                    }
                    Text(marker, style = body.copy(color = TechLabTokens.ink2), modifier = Modifier.width(26.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (list.tight) 4.dp else 10.dp)) {
                        item.children.forEach { Block(it) }
                    }
                }
            }
        }
    }

    @Composable
    fun Code(block: MdBlock.CodeBlock) {
        val text = buildAnnotatedString {
            append(block.code)
            CodeHighlight.tokenize(block.code, block.language).forEach {
                addStyle(SpanStyle(color = tokenColor(it.kind)), it.start, it.end)
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .anchored(registry, block.anchor)
                .background(CODE_BG, RoundedCornerShape(TechLabTokens.radius))
                .border(1.dp, TechLabTokens.lineSoft, RoundedCornerShape(TechLabTokens.radius))
                .horizontalScroll(rememberScrollState())
                .padding(14.dp),
        ) {
            Text(text, style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 20.sp, color = TechLabTokens.ink), softWrap = false)
        }
    }

    @Composable
    fun Table(block: MdBlock.Table) {
        val cells = listOf(block.header) + block.rows
        Box(Modifier.fillMaxWidth().anchored(registry, block.anchor).horizontalScroll(rememberScrollState())) {
            MdTableLayout(columns = block.aligns.size.coerceAtLeast(block.header.size)) {
                cells.forEachIndexed { r, row ->
                    for (c in 0 until block.header.size) {
                        val align = when (block.aligns.getOrNull(c)) {
                            ColumnAlign.CENTER -> TextAlign.Center
                            ColumnAlign.RIGHT -> TextAlign.End
                            else -> TextAlign.Start
                        }
                        Text(
                            inline(row.getOrNull(c).orEmpty()),
                            style = body.copy(fontSize = 14.sp, lineHeight = 21.sp, fontWeight = if (r == 0) FontWeight.Bold else FontWeight.Normal, textAlign = align),
                            modifier = Modifier
                                .background(if (r == 0) TechLabTokens.paper2 else Color.Transparent)
                                .border(0.5.dp, TechLabTokens.line)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }

    @Composable
    fun Callout(block: MdBlock.Callout) {
        val color = calloutColor(block.kind)
        Column(
            Modifier
                .fillMaxWidth()
                .background(color.copy(alpha = 0.08f), RoundedCornerShape(TechLabTokens.radius))
                .drawBehind { drawRect(color, size = size.copy(width = 3.dp.toPx())) }
                .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                block.label,
                style = body.copy(color = color, fontWeight = FontWeight.Bold),
                modifier = Modifier.fillMaxWidth().anchored(registry, block.titleAnchor),
            )
            block.children.forEach { Block(it) }
        }
    }

    @Composable
    fun Details(block: MdBlock.Details) {
        var open by rememberSaveable(block.title) { mutableStateOf(false) }
        Column(
            Modifier
                .fillMaxWidth()
                .border(1.dp, TechLabTokens.line, RoundedCornerShape(TechLabTokens.radius))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                (if (open) "▾ " else "▸ ") + block.title,
                style = body.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.fillMaxWidth().clickable { open = !open },
            )
            if (open) block.children.forEach { Block(it) }
        }
    }

    /* 조각들을 꾸민 글자로. 이어지는 줄은 띄어쓰기, 강제 줄바꿈은 줄바꿈, 날 HTML 은 글자 그대로(웹과 같게) */
    fun inline(list: List<MdInline>): AnnotatedString = buildAnnotatedString {
        fun walk(items: List<MdInline>) {
            for (i in items) {
                when (i) {
                    is MdInline.Text -> append(i.text)
                    is MdInline.Code -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = INLINE_CODE_BG, fontSize = 14.sp)) { append(i.code) }
                    is MdInline.Bold -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { walk(i.children) }
                    is MdInline.Italic -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { walk(i.children) }
                    is MdInline.Strike -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { walk(i.children) }
                    is MdInline.Link -> withLink(
                        LinkAnnotation.Clickable(
                            tag = i.url,
                            styles = TextLinkStyles(SpanStyle(color = LINK, textDecoration = TextDecoration.Underline)),
                        ) { onLink(i.url) },
                    ) { walk(i.children) }
                    is MdInline.Image -> withStyle(SpanStyle(color = TechLabTokens.ink2)) { append("[그림${if (i.alt.isBlank()) "" else ": ${i.alt}"}]") }
                    is MdInline.Break -> append(if (i.hard) "\n" else " ")
                    is MdInline.RawHtml -> append(i.html)
                }
            }
        }
        walk(list)
    }
}

/** 큰 제목 글자 줄 높이 계산용. */
private operator fun TextUnit.times(f: Double) = (value * f).sp

/** 표: 칸들을 행 우선으로 받아 열마다 가장 넓은 칸, 행마다 가장 높은 칸에 맞춰 놓는다(각 칸은 한 번만 잰다). */
@Composable
private fun MdTableLayout(columns: Int, content: @Composable () -> Unit) {
    Layout(content) { measurables, _ ->
        val cols = columns.coerceAtLeast(1)
        val rows = (measurables.size + cols - 1) / cols
        val minW = 48.dp.roundToPx()
        val maxW = 260.dp.roundToPx()
        val widths = IntArray(cols) { c ->
            (0 until rows).maxOf { r -> measurables.getOrNull(r * cols + c)?.maxIntrinsicWidth(Int.MAX_VALUE) ?: 0 }.coerceIn(minW, maxW)
        }
        val heights = IntArray(rows) { r ->
            (0 until cols).maxOf { c -> measurables.getOrNull(r * cols + c)?.maxIntrinsicHeight(widths[c]) ?: 0 }
        }
        val placeables = measurables.mapIndexed { i, m -> m.measure(Constraints.fixed(widths[i % cols], heights[i / cols])) }
        layout(widths.sum(), heights.sum()) {
            var y = 0
            for (r in 0 until rows) {
                var x = 0
                for (c in 0 until cols) {
                    placeables.getOrNull(r * cols + c)?.place(x, y)
                    x += widths[c]
                }
                y += heights[r]
            }
        }
    }
}
