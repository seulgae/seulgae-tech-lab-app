package com.seulgae.techlab.app.study

/*
 * 학습실·AI 검토 프롬프트(웹 studyPrompt.js·reviewPrompt.js 이식). 복사해서 ChatGPT·Claude 대화창에 붙여 넣는 용도이고
 * API 를 부르지 않는다. 본문은 markdown 원문 그대로 넣고, 원문 안의 ``` 와 섞이지 않게 바깥 울타리를 ~~~~ 로 둔다.
 */

/* 이미 저장된 문제를 프롬프트에 넣는 최대 개수 */
private const val MAX_EXISTING = 50

private val DIFFICULTY_GUIDE = mapOf(
    "basic" to "기초 — 핵심 개념과 용어를 정확히 아는지 확인하는 문제",
    "interview" to "면접 — 면접관이 실제로 묻는 수준. 외운 정의보다 \"왜\" 그런지, 언제 쓰는지를 묻는 문제",
    "advanced" to "심화 — 꼬리 질문, 트레이드오프, 실무 상황 판단. 글 바깥 지식도 일부 허용",
)

private val EXAMPLES = mapOf(
    "choice" to """    { "type": "choice", "difficulty": "interview",
      "question": "…", "choices": ["…", "…", "…", "…"], "answer": 2,
      "choiceExplanations": ["…", "…", "…", "…"],
      "explanation": "…", "source": "글 속 문장 그대로" }""",
    "short" to """    { "type": "short", "difficulty": "basic",
      "question": "…", "answers": ["MVCC", "다중 버전 동시성 제어"],
      "explanation": "…", "source": "글 속 문장 그대로" }""",
    "essay" to """    { "type": "essay", "difficulty": "interview",
      "question": "…", "modelAnswer": "…", "rubric": ["꼭 들어가야 할 점", "…"],
      "explanation": "…", "source": "글 속 문장 그대로" }""",
)

/** 글 내용으로 문제를 만들어 달라는 프롬프트. */
fun buildQuestionPrompt(
    title: String,
    summary: String?,
    bodyMd: String,
    count: Int,
    types: Set<String>,
    difficulty: String,
    existing: List<String>,
): String {
    val allowed = listOf("choice", "short", "essay").filter { it in types }
    val prior = existing.take(MAX_EXISTING)
    val priorSection = if (prior.isEmpty()) "" else "\n## 이미 있는 문제 (이것과 겹치지 않게 내 주세요)\n${prior.joinToString("\n") { "- $it" }}\n"
    val summaryLine = if (summary.isNullOrEmpty()) "" else "\n요약: $summary"
    return """당신은 기술 면접 대비 문제를 내는 선생님입니다. 아래 글을 읽고 한국어로 문제를 만들어 주세요.

## 조건
- 문제 수: ${count}개
- 허용 유형: ${allowed.joinToString(", ") { TYPE_LABEL.getValue(it) }} (type 값: ${allowed.joinToString(", ")})
- 난이도: ${DIFFICULTY_GUIDE[difficulty]} (difficulty 값: $difficulty)

## 규칙
- 기초·면접 문제는 글 내용만으로 답할 수 있어야 합니다.
- 모든 문제에 "source" 로 근거가 된 문장 하나를 글에서 그대로 복사해 넣어 주세요(고치거나 요약하지 말 것).
- 객관식 오답 보기는 그럴듯하게 만들고, 정답 위치가 한쪽에 몰리지 않게 고르게 섞어 주세요.
- 객관식 "answer" 는 1부터 센 정답 보기 번호입니다(첫 보기 = 1).
- 단답형 "answers" 에는 정답으로 인정할 표현을 모두 넣어 주세요.
- 서술형 "rubric" 에는 답에 꼭 들어가야 할 점을 나눠 적어 주세요.
$priorSection
## 답변 형식
아래 모양의 ```json 코드 블록 하나로만 답해 주세요. 다른 설명은 붙이지 마세요.

```json
{
  "questions": [
${allowed.joinToString(",\n") { EXAMPLES.getValue(it) }}
  ]
}
```

## 글 정보
제목: $title$summaryLine

## 본문 (markdown)
~~~~markdown
$bodyMd
~~~~
"""
}

/** 서술형 답을 채점해 달라는 프롬프트. */
fun buildGradingPrompt(question: String, rubric: List<String>?, modelAnswer: String?, answer: String): String =
    """당신은 기술 면접관입니다. 아래 서술형 문제에 대한 제 답을 채점해 주세요.

## 문제
$question

## 채점 기준 (꼭 들어가야 할 점)
${(rubric ?: emptyList()).joinToString("\n") { "- $it" }}

## 모범 답안
${modelAnswer ?: ""}

## 제 답
~~~~
$answer
~~~~

## 답변 형식
- 첫 줄에 ○(맞음), △(일부 맞음), ×(틀림) 중 하나만 적어 주세요.
- 채점 기준마다 들어갔는지 빠졌는지 알려 주세요.
- 틀린 설명이 있으면 무엇이 틀렸는지, 어떻게 고치면 되는지 알려 주세요.
"""

/** 글 AI 검토(오탈자·사실 오류·문장) 요청 프롬프트. */
fun buildReviewPrompt(title: String, summary: String?, tags: List<String>, bodyMd: String): String {
    val meta = listOfNotNull(
        "제목: $title",
        summary?.takeIf { it.isNotEmpty() }?.let { "요약: $it" },
        tags.takeIf { it.isNotEmpty() }?.let { "태그: ${it.joinToString(", ")}" },
    ).joinToString("\n")
    return """당신은 한국어 기술 블로그의 꼼꼼한 교정·검수 편집자입니다. 아래 글을 검토해 주세요.

## 검토 항목
1. 오탈자·맞춤법·띄어쓰기
2. 사실 또는 기술적으로 잘못된 내용 (명령어, 설정값, 개념 설명, 버전, 코드)
3. 앞뒤가 맞지 않거나 모호한 문장, 빠진 설명
4. 문장 다듬기 (뜻은 그대로, 더 읽기 쉽게)

## 답변 형식
- 항목별로 표로 정리: | 위치(문장 일부 인용) | 문제 | 고친 문장 | 이유 |
- 확실하지 않은 기술 지적은 "확인 필요"로 표시하고 근거를 적어 주세요.
- 문제가 없는 항목은 "없음"이라고 적어 주세요.
- 마지막에 전체 총평을 3줄 이내로 적어 주세요.
- 원문 전체를 다시 쓰지 말고 고칠 곳만 알려 주세요.

## 글 정보
$meta

## 본문 (markdown)
~~~~markdown
$bodyMd
~~~~
"""
}

/** 근거 찾기용 본문 블록(웹 data-block-index 와 같은 번호). */
data class SourceBlock(val index: Int, val text: String)

/* 공백과 마크다운 기호(* ` _ # >)를 빼고 비교한다 */
private val SOURCE_NOISE = Regex("[\\s*`_#>]")

/* 문장 글자 기준으로 근거로 인정하는 최소 겹침 비율 */
private const val MIN_OVERLAP = 0.6

private fun strip(s: String?): String = (s ?: "").replace(SOURCE_NOISE, "")

/* 두 글자열의 가장 긴 공통 부분 문자열 길이 */
private fun longestCommon(a: String, b: String): Int {
    var best = 0
    var prev = IntArray(b.length + 1)
    for (i in 1..a.length) {
        val row = IntArray(b.length + 1)
        for (j in 1..b.length) {
            if (a[i - 1] == b[j - 1]) {
                row[j] = prev[j - 1] + 1
                if (row[j] > best) best = row[j]
            }
        }
        prev = row
    }
    return best
}

/**
 * 근거 문장이 들어 있는 블록 번호(웹 findSourceBlock 이식). 그대로 들어 있는 블록이 먼저이고, 없으면
 * 가장 긴 공통 부분이 문장의 60% 이상인 블록 중 가장 많이 겹치는 블록. 못 찾으면 null.
 */
fun findSourceBlock(quote: String?, blocks: List<SourceBlock>): Int? {
    val q = strip(quote)
    if (q.isEmpty()) return null
    blocks.firstOrNull { strip(it.text).contains(q) }?.let { return it.index }
    var best: Int? = null
    var bestRatio = MIN_OVERLAP
    for (b in blocks) {
        val ratio = longestCommon(q, strip(b.text)).toDouble() / q.length
        if (ratio >= bestRatio && (best == null || ratio > bestRatio)) {
            best = b.index
            bestRatio = ratio
        }
    }
    return best
}
