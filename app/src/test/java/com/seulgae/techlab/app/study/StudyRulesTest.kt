package com.seulgae.techlab.app.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * 복습 일정·기록 숫자·단답 채점. 사례는 서버 ReviewScheduleTest·StudyStatsTest, 웹 gradeShort.test.js 와 같다.
 *
 * @author 길태형
 * @version 1.0, 학습실
 */
class StudyRulesTest {
    private val today = LocalDate.of(2026, 12, 13)

    private fun state(stage: Int, wrong: Boolean, streak: Int) = ReviewState(stage, null, wrong, streak)

    private fun day(d: Int) = LocalDate.of(2026, 12, d)

    @Test
    fun reviewIntervalsAndStages() {
        assertEquals(ReviewState(1, day(14), false, 1), ReviewSchedule.apply(state(0, false, 0), AttemptResult.CORRECT, today))
        assertEquals(day(16), ReviewSchedule.apply(state(1, false, 1), AttemptResult.CORRECT, today).nextReviewOn)
        assertEquals(day(20), ReviewSchedule.apply(state(2, false, 2), AttemptResult.CORRECT, today).nextReviewOn)
        assertEquals(LocalDate.of(2027, 1, 12), ReviewSchedule.apply(state(3, false, 3), AttemptResult.CORRECT, today).nextReviewOn)
        assertEquals(
            ReviewState(4, LocalDate.of(2027, 1, 12), false, 6),
            ReviewSchedule.apply(state(4, false, 5), AttemptResult.CORRECT, today),
        )
    }

    @Test
    fun wrongOrPartialGoesBackToStageOneAndWrongNote() {
        assertEquals(ReviewState(1, day(14), true, 0), ReviewSchedule.apply(state(3, false, 2), AttemptResult.WRONG, today))
        assertEquals(ReviewState(1, day(14), true, 0), ReviewSchedule.apply(state(2, false, 1), AttemptResult.PARTIAL, today))
        val once = ReviewSchedule.apply(state(1, true, 0), AttemptResult.CORRECT, today)
        assertTrue(once.inWrongNote)
        val twice = ReviewSchedule.apply(once, AttemptResult.CORRECT, today)
        assertFalse(twice.inWrongNote)
        assertEquals(2, twice.correctStreak)
    }

    @Test
    fun todayIsKoreanDateWhateverTheClockZone() {
        val clock = Clock.fixed(Instant.parse("2026-12-13T15:30:00Z"), ZoneOffset.UTC)
        assertEquals(day(14), ReviewSchedule.today(clock))
        assertEquals(day(14), ReviewSchedule.dayOf(Instant.parse("2026-12-13T15:00:00Z")))
        assertEquals(day(13), ReviewSchedule.dayOf(Instant.parse("2026-12-13T14:59:59Z")))
        assertEquals(AttemptResult.PARTIAL, AttemptResult.from("partial"))
        assertEquals("correct", AttemptResult.CORRECT.code)
    }

    @Test
    fun streakAccuracyWeekStart() {
        assertEquals(3, StudyStats.streak(listOf(day(11), day(13), day(12)), today))
        assertEquals(2, StudyStats.streak(listOf(day(12), day(11)), today))
        assertEquals(0, StudyStats.streak(listOf(day(11)), today))
        assertEquals(0, StudyStats.streak(emptyList(), today))
        assertEquals(2, StudyStats.streak(listOf(day(13), day(12), day(10)), today))
        assertEquals(0.8, StudyStats.accuracy(3, 2, 5)!!, 1e-9)
        assertNull(StudyStats.accuracy(0, 0, 0))
        assertEquals(day(7), StudyStats.weekStart(today))
        assertEquals(day(7), StudyStats.weekStart(day(7)))
        assertEquals("80%", formatAccuracy(0.8))
        assertEquals("—", formatAccuracy(null))
    }

    @Test
    fun shortAnswerIgnoresCaseSpacesAndPunctuation() {
        assertEquals("mvcc", normalizeAnswer(" M V.C(C)? "))
        assertTrue(isShortCorrect(" mvcc. ", listOf("MVCC")))
        assertTrue(isShortCorrect("다중 버전동시성 제어", listOf("다중 버전 동시성 제어")))
        assertTrue(isShortCorrect("“MVCC”", listOf("MVCC")))
        assertFalse(isShortCorrect("MVC", listOf("MVCC")))
        assertFalse(isShortCorrect("", listOf("MVCC")))
        assertFalse(isShortCorrect("MVCC", null))
    }
}
