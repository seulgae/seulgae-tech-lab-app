package com.seulgae.techlab.app.study

import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

/**
 * 문제 한 번 풀이의 결과(○ 맞음, △ 일부, × 틀림). 저장·서버에는 소문자 코드로 둔다.
 *
 * @author 길태형
 * @version 1.0, 학습실
 */
enum class AttemptResult(val code: String, val label: String, val mark: String) {
    /** 맞음 */
    CORRECT("correct", "○ 맞음", "○"),

    /** 일부 맞음 */
    PARTIAL("partial", "△ 일부", "△"),

    /** 틀림 */
    WRONG("wrong", "× 틀림", "×"),
    ;

    companion object {
        /** 코드로 결과를 찾는다(모르는 코드면 예외). */
        fun from(code: String): AttemptResult =
            entries.firstOrNull { it.code == code } ?: throw IllegalArgumentException("결과는 correct, partial, wrong 중 하나여야 합니다.")
    }
}

/**
 * 한 문제의 복습 상태.
 *
 * @param stage 복습 단계(0 아직 안 풂, 1~4)
 * @param nextReviewOn 다음 복습일(안 풀었으면 null)
 * @param inWrongNote 오답 노트에 있음
 * @param correctStreak 연속 정답 수
 */
data class ReviewState(val stage: Int, val nextReviewOn: LocalDate?, val inWrongNote: Boolean, val correctStreak: Int)

/**
 * 복습 규칙(서버 ReviewSchedule 이식). 맞히면 단계가 올라 1·3·7·30일 뒤에 다시 나오고, 틀리거나 일부 맞으면
 * 1단계(내일)로 돌아가 오답 노트에 들어간다. 오답 노트는 연속 두 번 맞히면 빠진다.
 *
 * @author 길태형
 * @version 1.0, 학습실
 */
object ReviewSchedule {
    /** "오늘"을 정하는 시간대(한국). 기기 시간대와 상관없이 웹과 같은 날짜를 쓴다. */
    val ZONE: ZoneId = ZoneId.of("Asia/Seoul")

    /** 가장 높은 복습 단계 */
    const val MAX_STAGE = 4

    /* 단계 번호로 바로 꺼내는 다음 복습까지의 날 수(0단계는 쓰지 않음) */
    private val INTERVAL_DAYS = intArrayOf(0, 1, 3, 7, 30)

    /* 오답 노트에서 빼는 연속 정답 수 */
    private const val STREAK_TO_LEAVE_WRONG_NOTE = 2

    /** 풀이 결과 하나를 반영한 새 복습 상태. */
    fun apply(current: ReviewState, result: AttemptResult, today: LocalDate): ReviewState {
        if (result != AttemptResult.CORRECT) return ReviewState(1, today.plusDays(INTERVAL_DAYS[1].toLong()), true, 0)
        val stage = minOf(current.stage + 1, MAX_STAGE)
        val streak = current.correctStreak + 1
        val inWrongNote = current.inWrongNote && streak < STREAK_TO_LEAVE_WRONG_NOTE
        return ReviewState(stage, today.plusDays(INTERVAL_DAYS[stage].toLong()), inWrongNote, streak)
    }

    /** 시계 기준 한국 날짜로 오늘. */
    fun today(clock: Clock): LocalDate = LocalDate.now(clock.withZone(ZONE))

    /** 어떤 시각의 한국 날짜. */
    fun dayOf(instant: Instant): LocalDate = instant.atZone(ZONE).toLocalDate()
}

/**
 * 학습실 홈의 기록 숫자(서버 StudyStats 이식).
 *
 * @author 길태형
 * @version 1.0, 학습실
 */
object StudyStats {
    /** 오늘(오늘 아직 안 풀었으면 어제)부터 거꾸로 하루도 빠짐없이 기록이 있는 날 수. */
    fun streak(daysWithAttempts: Collection<LocalDate>, today: LocalDate): Int {
        val days = daysWithAttempts.toHashSet()
        var day = if (today in days) today else today.minusDays(1)
        var count = 0
        while (day in days) {
            count++
            day = day.minusDays(1)
        }
        return count
    }

    /** 0~1 정답률(일부 맞음은 0.5), 기록이 없으면 null. */
    fun accuracy(correct: Int, partial: Int, total: Int): Double? =
        if (total == 0) null else (correct + 0.5 * partial) / total

    /** 그 날이 속한 주의 월요일. */
    fun weekStart(today: LocalDate): LocalDate = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
}

/** 0~1 정답률을 "76%" 로, 없으면 "—" 로 쓴다. */
fun formatAccuracy(ratio: Double?): String = if (ratio == null) "—" else "${(ratio * 100).roundToInt()}%"

/* 단답 비교에서 지우는 글자: 공백과 .,!?'"“”‘’() */
private val ANSWER_NOISE = Regex("[\\s.,!?'\"“”‘’()]")

/** 비교용으로 답을 정리한다(웹 gradeShort 와 같음): 소문자, 공백·문장부호·따옴표·괄호 제거. */
fun normalizeAnswer(s: String?): String = (s ?: "").lowercase().replace(ANSWER_NOISE, "")

/** 인정 답 중 하나와 정리한 글자가 같으면 맞음. */
fun isShortCorrect(answer: String?, acceptedAnswers: List<String>?): Boolean {
    val mine = normalizeAnswer(answer)
    if (mine.isEmpty() || acceptedAnswers == null) return false
    return acceptedAnswers.any { normalizeAnswer(it) == mine }
}

/** 문제 유형 이름 */
val TYPE_LABEL = linkedMapOf("choice" to "객관식", "short" to "단답형", "essay" to "서술형")

/** 난이도 이름 */
val DIFFICULTY_LABEL = linkedMapOf("basic" to "기초", "interview" to "면접", "advanced" to "심화")
