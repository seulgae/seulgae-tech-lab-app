package com.seulgae.techlab.app.study

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/**
 * 저장할 문제 한 개(웹 저장 요청 모양). 다른 유형의 칸은 null 이다.
 *
 * @author 길태형
 * @version 1.0, 학습실
 */
data class QuestionDraft(
    val type: String,
    val difficulty: String,
    val question: String,
    val choices: List<String>? = null,
    val answerIndex: Int? = null,
    val choiceExplanations: List<String>? = null,
    val acceptedAnswers: List<String>? = null,
    val modelAnswer: String? = null,
    val rubric: List<String>? = null,
    val explanation: String,
    val sourceQuote: String? = null,
    val sourceBlockIndex: Int? = null,
)

/** 붙여 넣은 답변에서 읽은 문제 하나(no 는 1부터, 형식이 아니면 value 가 null). */
data class ParsedItem(val no: Int, val value: QuestionDraft?, val errors: List<String>)

/** 답변 읽기 결과. JSON 자체를 못 읽으면 error 만 있다. */
data class ParseResult(val error: String?, val items: List<ParsedItem>)

/** JSON 을 못 읽었을 때 문구 */
const val PARSE_ERROR = "JSON 을 읽지 못했습니다. AI 답변의 JSON 부분을 그대로 붙여 넣어 주세요."

private val TYPES = listOf("choice", "short", "essay")
private val DIFFICULTIES = listOf("basic", "interview", "advanced")

/** 보기 최소·최대 개수 */
const val MIN_CHOICES = 2
const val MAX_CHOICES = 6

/**
 * 문제 하나를 검사한다. 문구·조건은 서버 QuestionValidator·웹 validateQuestion 과 같다.
 *
 * @return 오류 문구(비었으면 정상)
 */
fun validateQuestion(q: QuestionDraft): List<String> {
    val errors = mutableListOf<String>()
    if (q.type !in TYPES) errors += "유형은 choice, short, essay 중 하나여야 합니다."
    if (q.difficulty !in DIFFICULTIES) errors += "난이도는 basic, interview, advanced 중 하나여야 합니다."
    if (q.question.isBlank()) errors += "문제가 비었습니다."
    if (q.explanation.isBlank()) errors += "해설이 비었습니다."
    when (q.type) {
        "choice" -> {
            val n = q.choices?.size ?: 0
            if (n < MIN_CHOICES || n > MAX_CHOICES) {
                errors += "보기는 $MIN_CHOICES~${MAX_CHOICES}개여야 합니다."
            } else {
                if (q.choices!!.any { it.isBlank() }) errors += "빈 보기가 있습니다."
                if (q.answerIndex == null || q.answerIndex < 0 || q.answerIndex >= n) errors += "정답 번호가 보기 범위를 벗어났습니다."
                if (q.choiceExplanations != null && q.choiceExplanations.size != n) errors += "보기별 해설 수가 보기 수와 다릅니다."
            }
        }
        "short" -> if (q.acceptedAnswers.isNullOrEmpty()) errors += "인정 답이 1개 이상 있어야 합니다."
        "essay" -> {
            if (q.modelAnswer.isNullOrBlank()) errors += "모범 답안이 비었습니다."
            if (q.rubric.isNullOrEmpty()) errors += "채점 기준이 1개 이상 있어야 합니다."
        }
    }
    return errors
}

/**
 * 붙여 넣은 AI 답변을 읽는다(웹 parseQuestions 이식). 문제마다 따로 검사해 한 문제가 틀려도 나머지는 저장할 수 있다.
 * 예외를 던지지 않는다.
 */
fun parseQuestions(input: String?): ParseResult {
    val root = extract(input ?: "") ?: return ParseResult(PARSE_ERROR, emptyList())
    val raws = when {
        root is JsonArray -> root
        root is JsonObject && root["questions"] is JsonArray -> root["questions"] as JsonArray
        else -> return ParseResult(PARSE_ERROR, emptyList())
    }
    val items = raws.mapIndexed { i, raw ->
        if (raw !is JsonObject) {
            ParsedItem(i + 1, null, listOf("문제 형식이 아닙니다."))
        } else {
            val value = toDraft(raw)
            ParsedItem(i + 1, value, validateQuestion(value))
        }
    }
    return ParseResult(null, items)
}

/* ---------- JSON 꺼내기 ---------- */

private val JSON = Json { allowTrailingComma = false }
private val JSON_BLOCK = Regex("```json\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
private const val CURLY = "“”„‟"
private val OPEN_QUOTE = Regex("([{\\[,:]\\s*)[$CURLY]")
private val CLOSE_QUOTE = Regex("[$CURLY](\\s*[:,}\\]])")
private val TRAILING_COMMA = Regex(",\\s*([\\]}])")

/* 답변 글에서 JSON 값을 꺼낸다(```json 블록이 있으면 그 안). 원문으로 먼저, 안 되면 고쳐서 다시 */
private fun extract(input: String): JsonElement? {
    val raw = (JSON_BLOCK.find(input)?.groupValues?.get(1) ?: input).trim()
    return parseSource(raw) ?: parseSource(repair(raw))
}

/*
 * 깨진 JSON 을 고친다. 굽은 따옴표는 구조 자리(괄호·쉼표·콜론 바로 뒤의 여는 따옴표, 콜론·쉼표·닫는 괄호 바로 앞의
 * 닫는 따옴표)에 있을 때만 곧은 따옴표로 바꾸고, 닫는 괄호 앞의 끝 쉼표를 지운다.
 */
private fun repair(text: String): String = text
    .replace(OPEN_QUOTE, "$1\"")
    .replace(CLOSE_QUOTE, "\"$1")
    .replace(TRAILING_COMMA, "$1")

private fun tryParse(text: String): JsonElement? = try {
    JSON.parseToJsonElement(text)
} catch (_: Exception) {
    null
}

/* 통째로 → 첫 [ 또는 { 부터 짝 괄호까지 → 첫 { 부터 짝 } 까지 */
private fun parseSource(source: String): JsonElement? {
    tryParse(source)?.let { return it }
    val start = source.indexOfFirst { it == '[' || it == '{' }
    if (start < 0) return null
    balanced(source, start)?.let { sliced -> tryParse(sliced)?.let { return it } }
    val brace = source.indexOf('{')
    if (brace >= 0 && brace != start) balanced(source, brace)?.let { return tryParse(it) }
    return null
}

/* open 위치의 괄호와 짝이 맞는 닫는 괄호까지 잘라 낸다(문자열 안 괄호는 세지 않음) */
private fun balanced(text: String, open: Int): String? {
    val stack = ArrayDeque<Char>()
    var inString = false
    var i = open
    while (i < text.length) {
        val c = text[i]
        if (inString) {
            if (c == '\\') i++ else if (c == '"') inString = false
        } else {
            when (c) {
                '"' -> inString = true
                '{' -> stack.addLast('}')
                '[' -> stack.addLast(']')
                '}', ']' -> {
                    if (stack.removeLastOrNull() != c) return null
                    if (stack.isEmpty()) return text.substring(open, i + 1)
                }
            }
        }
        i++
    }
    return null
}

/* ---------- AI 키 → 저장 요청 ---------- */

/* JS String(v).trim() 과 같게: 문자열은 그대로, null·없음은 "" */
private fun text(v: JsonElement?): String = when (v) {
    null, JsonNull -> ""
    is JsonPrimitive -> v.content.trim()
    else -> v.toString().trim()
}

private fun list(v: JsonElement?, dropEmpty: Boolean = true): List<String>? {
    if (v !is JsonArray) return null
    val items = v.map { text(it) }
    return if (dropEmpty) items.filter { it.isNotEmpty() } else items
}

/* JS Number.isInteger 와 같게 */
private fun integer(v: JsonElement?): Int? {
    val p = v as? JsonPrimitive ?: return null
    if (p.isString) return null
    val d = p.doubleOrNull ?: return null
    return if (d % 1.0 == 0.0) d.toInt() else null
}

/* null 이나 JsonNull 이 아니면 그 값(JS ?? 와 같음) */
private fun JsonObject.pick(vararg keys: String): JsonElement? =
    keys.firstNotNullOfOrNull { k -> this[k]?.takeUnless { it is JsonNull } }

private fun toDraft(raw: JsonObject): QuestionDraft {
    val type = text(raw["type"])
    val quote = text(raw.pick("source", "sourceQuote"))
    var choices: List<String>? = null
    var answerIndex: Int? = null
    var explanations: List<String>? = null
    if (type == "choice") {
        val all = (raw["choices"] as? JsonArray)?.map { text(it) }
        val original = integer(raw["answer"])?.minus(1) ?: integer(raw["answerIndex"])
        if (all == null) {
            answerIndex = original
            explanations = list(raw["choiceExplanations"], dropEmpty = false)
        } else {
            /* 빈 보기를 빼고, 정답 번호(AI 는 1부터)와 보기별 해설을 남은 보기에 맞춰 옮긴다. 빈 보기를 가리키면 -1 */
            val kept = all.indices.filter { all[it].isNotEmpty() }
            choices = kept.map { all[it] }
            if (original != null) {
                answerIndex = if (original >= 0 && original < all.size && all[original].isNotEmpty()) kept.indexOf(original) else -1
            }
            val rawExplanations = (raw["choiceExplanations"] as? JsonArray)?.map { text(it) }
            explanations = if (rawExplanations != null && rawExplanations.size == all.size) kept.map { rawExplanations[it] } else rawExplanations
        }
    }
    return QuestionDraft(
        type = type,
        difficulty = text(raw["difficulty"]),
        question = text(raw["question"]),
        choices = choices,
        answerIndex = answerIndex,
        choiceExplanations = explanations,
        acceptedAnswers = if (type == "short") list(raw.pick("answers", "acceptedAnswers")) else null,
        modelAnswer = if (type == "essay") text(raw["modelAnswer"]) else null,
        rubric = if (type == "essay") list(raw["rubric"]) else null,
        explanation = text(raw["explanation"]),
        sourceQuote = quote.ifEmpty { null },
        sourceBlockIndex = null,
    )
}
