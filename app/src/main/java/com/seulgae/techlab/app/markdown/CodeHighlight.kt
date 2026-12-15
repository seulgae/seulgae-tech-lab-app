package com.seulgae.techlab.app.markdown

import java.util.Locale

/** 색칠할 조각 종류. */
enum class TokenKind { COMMENT, STRING, NUMBER, KEYWORD }

/** 코드 안 [start, end) 조각. */
data class CodeToken(val start: Int, val end: Int, val kind: TokenKind)

/**
 * 코드 블록 간단 색칠. 언어별 주석 문법과 예약어만 알아보고 나머지는 기본 색으로 둔다.
 * (웹 highlight.js 만큼 정확하지 않아도 읽기 편할 정도면 된다)
 *
 * @author 길태형
 * @version 1.0, 마크다운 렌더러
 */
object CodeHighlight {
    private val C_LIKE = setOf(
        "abstract", "as", "async", "await", "boolean", "break", "byte", "case", "catch", "char", "class", "const",
        "continue", "data", "default", "do", "double", "else", "enum", "export", "extends", "false", "final", "finally",
        "float", "for", "from", "fun", "function", "if", "implements", "import", "in", "int", "interface", "internal",
        "is", "lateinit", "let", "long", "new", "null", "object", "override", "package", "private", "protected",
        "public", "return", "sealed", "short", "static", "super", "suspend", "switch", "synchronized", "this", "throw",
        "throws", "true", "try", "typeof", "val", "var", "void", "volatile", "when", "while", "yield",
    )
    private val PYTHON = setOf(
        "and", "as", "async", "await", "break", "class", "continue", "def", "elif", "else", "except", "False",
        "finally", "for", "from", "if", "import", "in", "is", "lambda", "None", "not", "or", "pass", "raise",
        "return", "self", "True", "try", "while", "with", "yield",
    )
    private val SHELL = setOf(
        "case", "do", "done", "echo", "elif", "else", "esac", "export", "fi", "for", "function", "if", "in",
        "local", "return", "then", "while",
    )
    private val SQL = setOf(
        "all", "alter", "and", "as", "asc", "begin", "between", "by", "case", "commit", "committed", "count",
        "create", "default", "delete", "desc", "distinct", "drop", "else", "end", "exists", "for", "foreign", "from",
        "group", "having", "in", "index", "inner", "insert", "into", "is", "isolation", "join", "key", "left",
        "level", "like", "limit", "lock", "not", "null", "offset", "on", "or", "order", "outer", "primary", "read",
        "references", "repeatable", "right", "rollback", "select", "serializable", "set", "share", "table",
        "then", "transaction", "uncommitted", "union", "unique", "update", "values", "when", "where",
    )

    private const val STRINGS = """"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|`(?:\\.|[^`\\])*`"""
    private const val REST = """|(?<num>\b\d+(?:\.\d+)?[fFlLdD]?\b)|(?<word>\b[A-Za-z_][A-Za-z0-9_]*\b)"""

    private fun commentPattern(lang: String): String = when (lang) {
        "sql" -> """--[^\n]*|/\*[\s\S]*?\*/"""
        "python", "py", "bash", "sh", "shell", "zsh", "yaml", "yml", "ruby", "rb", "toml", "properties", "dockerfile" -> """#[^\n]*"""
        "css", "scss" -> """/\*[\s\S]*?\*/"""
        else -> """//[^\n]*|/\*[\s\S]*?\*/"""
    }

    private fun keywords(lang: String): Set<String> = when (lang) {
        "sql" -> SQL
        "python", "py" -> PYTHON
        "bash", "sh", "shell", "zsh" -> SHELL
        "css", "scss", "yaml", "yml", "json", "toml", "properties", "text", "txt", "plaintext", "md", "markdown" -> emptySet()
        else -> C_LIKE
    }

    /** 코드를 색칠할 조각으로 나눈다(겹치지 않고 앞에서부터). */
    fun tokenize(code: String, language: String): List<CodeToken> {
        val lang = language.lowercase(Locale.ROOT)
        val words = keywords(lang)
        val ignoreCase = lang == "sql"
        val regex = Regex("(?<comment>${commentPattern(lang)})|(?<str>$STRINGS)$REST")
        return regex.findAll(code).mapNotNull { m ->
            val g = m.groups
            val kind = when {
                g["comment"] != null -> TokenKind.COMMENT
                g["str"] != null -> TokenKind.STRING
                g["num"] != null -> TokenKind.NUMBER
                else -> {
                    val w = m.value
                    if ((if (ignoreCase) w.lowercase(Locale.ROOT) else w) in words) TokenKind.KEYWORD else null
                }
            }
            kind?.let { CodeToken(m.range.first, m.range.last + 1, it) }
        }.toList()
    }
}
