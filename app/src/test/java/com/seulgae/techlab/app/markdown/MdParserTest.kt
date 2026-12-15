package com.seulgae.techlab.app.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 블록 번호·해시가 웹(react-markdown + remark-gfm + remarkCallout + remarkDetails + rehypeBlockAnchors)과 같은지.
 * 기대값은 웹 파이프라인으로 sample.md 를 돌려 얻은 출력이다.
 *
 * @author 길태형
 * @version 1.0, 마크다운 렌더러
 */
class MdParserTest {

    private fun sample(): String =
        javaClass.getResource("/markdown/sample.md")!!.readText().replace("\r\n", "\n")

    @Test
    fun blockAnchorsMatchWeb() {
        val expected = listOf(
            "0 h1 2f6c93bb", "1 p 35890aaf", "2 h2 64b8ceb3", "3 li e78499ad", "4 li db5e7bfb",
            "5 li a5977dbb", "6 li a44e35c4", "7 li 2fba2452", "8 p 2fba2452", "9 li 1f14da79",
            "10 p 25f66699", "11 p 5984e287", "12 blockquote c8f0acc9", "13 p c8f0acc9", "14 p 06b98de5",
            "15 p fdf1fb9e", "16 blockquote c35fea60", "17 p c35fea60", "18 pre f644e09f", "19 table 5e5e5542",
            "20 p 1931ab30", "21 h2 64b8ceb3", "22 p 2dabfb42",
        )
        val actual = MdParser.parse(sample()).anchors.map { "${it.anchor.index} ${it.tag} ${it.anchor.hash}" }
        assertEquals(expected, actual)
    }

    @Test
    fun headingIdsMatchWebSlugs() {
        val doc = MdParser.parse(sample())
        assertEquals(listOf("트랜잭션-격리-수준", "목록--과-공백", "목록--과-공백-1"), doc.headings.map { it.id })
        assertEquals(listOf(1, 2, 2), doc.headings.map { it.depth })
        assertEquals(listOf(0, 2, 21), doc.headings.map { it.blockIndex })
    }

    @Test
    fun calloutKeepsLabelAndDetailsKeepsTitle() {
        val doc = MdParser.parse(sample())
        val callout = doc.blocks.filterIsInstance<MdBlock.Callout>().single()
        assertEquals(CalloutKind.NOTE, callout.kind)
        assertEquals("참고", callout.label)
        val details = doc.blocks.filterIsInstance<MdBlock.Details>().single()
        assertEquals("접힌 내용", details.title)
        assertTrue(doc.blocks.any { it is MdBlock.RawHtml })
    }

    @Test
    fun hashTextIgnoresWhitespaceDifferences() {
        assertEquals("811c9dc5", hashText(""))
        assertEquals(hashText("a b"), hashText("  a \n\t b "))
        assertEquals(hashText("a b"), hashText("a\u00a0b"))
    }
}
