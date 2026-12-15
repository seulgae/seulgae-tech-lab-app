# 3단계: 학습실(로컬) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 웹 학습실(문제 만들기·풀이·채점·복습 일정·오답 노트·문제집)을 서버 없이 폰에서 끝까지 쓰게 한다.

**Architecture:** 채점·복습 일정·통계·문제 JSON 읽기·프롬프트·근거 블록 찾기는 웹/서버 코드를 그대로 옮긴 순수 Kotlin(`study/`)으로 두고 JVM 테스트로 고정한다. 문제·풀이 기록은 Room v3(`question`, `question_attempt`, 2→3 자동 이전)에 동기화 열과 함께 저장한다. 화면은 학습실 홈·풀이·문제집·오답 노트·문제 만들기 5개.

**Tech Stack:** Kotlin, Compose Material3, Room 2.8 + KSP, kotlinx.serialization(JsonElement), Robolectric.

**Spec:** `docs/superpowers/specs/2026-12-15-android-app-design.md`(3단계 "학습실 전체(서버 없이)"), `docs/requirements.md` F3. 웹 원본: 블로그 저장소 `backend/.../study/service/{ReviewSchedule,StudyStats,QuestionValidator}.java`, `frontend/src/study/{gradeShort,parseQuestions,studyPrompt,sourceBlock}.js`, `frontend/src/components/reviewPrompt.js`, `frontend/src/pages/study/*`.

## Global Constraints

- 문구·조건·숫자는 웹과 같게: 복습 간격 0·1·3·7·30일, 최고 단계 4, 오답 노트는 연속 2번 맞히면 빠짐, "오늘"은 Asia/Seoul, 정답률은 일부 맞음 0.5, 주 시작 월요일, 한 번에 최대 20문제, 문제 수 선택 3·5·10·15, 보기 2~6개, 오류 문구는 `QuestionValidator`/`parseQuestions.js`와 글자까지 같게.
- 동기화 대비: 문제 행에 `uid`(UUID)·`serverId`·`serverVersion`·`dirty`·`deletedAt`(지우면 표시만), 풀이 기록은 추가만(`uid`, `dirty`).
- 공개 저장소: 서버 주소·토큰·키를 커밋하지 않는다.
- 주석·문서는 한국어, 작성자 길태형. 커밋 메시지 `[20261215]…` 한국어.

## Review Focus

1. AI 답변이 ```json 블록 없이 앞뒤 설명과 섞이거나, 굽은 따옴표·끝 쉼표가 있을 때도 읽힌다(웹 `repair`/`balanced`와 같은 결과). → Task 1 `ParseQuestionsTest`.
2. 객관식 보기 중 빈 보기가 있으면 빼고 정답 번호를 남은 보기에 맞춰 옮기며, 정답이 빈 보기를 가리키면 "정답 번호가 보기 범위를 벗어났습니다." → Task 1.
3. 숨긴 문제·지운 문제·지운 글의 문제는 오늘 복습·새 문제·오답·섞어 풀기·요약 숫자 어디에도 나오지 않는다. → Task 2 `StudyRepositoryTest`.
4. 자정 직전/직후(한국 시각) 풀이가 연속 학습일·복습일에 맞는 날짜로 들어간다(기기 시간대가 한국이 아니어도). → Task 1 `ReviewScheduleTest`, Task 2.
5. 1·2단계 APK를 깐 폰의 글·필기가 v3 이전 뒤에도 남는다. → Task 2 `MigrationTest`.

---

### Task 1: 학습 규칙(순수 Kotlin)

**Files:**
- Create: `app/src/main/java/com/seulgae/techlab/app/study/StudyRules.kt` — `AttemptResult(code)`, `ReviewState(stage, nextReviewOn: LocalDate?, inWrongNote, correctStreak)`, `object ReviewSchedule { ZONE; MAX_STAGE=4; apply(state, result, today); today(clock) }`, `object StudyStats { streak(days, today); accuracy(correct, partial, total): Double?; weekStart(today) }`, `normalizeAnswer`, `isShortCorrect`, `formatAccuracy`, 라벨(`TYPE_LABEL`, `DIFFICULTY_LABEL`, `RESULT_LABEL`).
- Create: `study/QuestionDraft.kt` — `QuestionDraft`(저장 요청 모양), `validateQuestion(q): List<String>`, `tidyQuestion(q)`, `parseQuestions(input): ParseResult(error: String?, items: List<ParsedItem(no, value: QuestionDraft?, errors)>)`, `PARSE_ERROR`.
- Create: `study/StudyPrompts.kt` — `buildQuestionPrompt(title, summary, bodyMd, count, types, difficulty, existing)`, `buildGradingPrompt(question, rubric, modelAnswer, answer)`, `buildReviewPrompt(title, summary, tags, bodyMd)`, `findSourceBlock(quote, blocks: List<SourceBlock(index, text)>): Int?`.
- Modify: `markdown/MdModel.kt` `AnchorEntry`에 `text`(해시를 낸 글자) 추가 — 근거 블록 찾기용.
- Test: `ReviewScheduleTest`, `StudyStatsTest`(웹 서버 테스트 사례 그대로), `GradeShortTest`, `ParseQuestionsTest`, `StudyPromptsTest`.

- [ ] 서버 `ReviewScheduleTest`·`StudyStatsTest`·`QuestionValidatorTest` 사례와 웹 `parseQuestions` 규칙(Review Focus 1·2)으로 실패하는 테스트 작성 → 실행해 컴파일 실패 확인
- [ ] 구현 → 통과 → 커밋

### Task 2: 문제·풀이 저장소(Room v3)

**Files:**
- Create: `study/data/QuestionEntity.kt`(`question` 표: uid PK, serverId, postUid(색인), 내용 칸들(목록은 JSON), postCheckedAt, hidden, reviewStage, nextReviewOn(epochDay Long?), inWrongNote, correctStreak, lastResult, lastAttemptedAt, createdAt, updatedAt, deletedAt, serverVersion, dirty), `AttemptEntity`(`question_attempt`: uid PK, questionUid(색인), result, answer, attemptedAt, dirty).
- Create: `study/data/StudyDao.kt`, `study/data/StudyRepository.kt`:
  - `createAll(postUid, drafts)`, `listForPost(postUid)`(숨김 포함, 지운 것 제외), `setHidden`, `markChecked`, `removeFromWrongNote`, `delete(uid)`(표시만), `deleteAllForPost(postUid)`
  - `queue(mode: SolveMode, postUid?, categoryUid?): List<StudyQuestion>`(due·wrong·new·mix·post, 최대 20; post 는 전부)
  - `recordAttempt(questionUid, result, answer)` — 규칙 적용 + 기록 추가를 한 트랜잭션
  - `summary(categoryUid?): StudySummary(due, wrong, fresh, stale, weekCount, weekAccuracy, streakDays, sets)`, `wrongNote(): List<WrongItem(question, lastAnswer, wrongCount)>`
  - `StudyQuestion` = 문제 + 글 slug·제목 + `stale`(글 contentChangedAt > postCheckedAt)
- Modify: `AppDatabase` v3, `AutoMigration(2→3)`, `AppContainer.studyRepository`.
- Test: `StudyRepositoryTest`(Review Focus 3·4), `MigrationTest`에 2→3 추가.

- [ ] 실패하는 저장소 테스트 → 구현 → 통과 → 커밋

### Task 3: 학습실 화면

**Files:**
- Create: `study/ui/StudyHomeScreen.kt`+VM(오늘 할 것 3줄+확인 필요, 이번 주 기록, 카테고리, 문제집 목록·선택 삭제, 섞어 풀기, 오답 노트 이동)
- Create: `study/ui/SolveScreen.kt`+`SolveViewModel`(객관식·단답 즉시 채점, 서술형 채점 프롬프트 복사→○△× 선택, 단답 "내 답도 맞음으로 처리", 다음/그만 풀기 때 기록, 결과 화면·틀린 것만 다시·더 풀기)
- Create: `study/ui/StudySetScreen.kt`(확인 필요 위로, 지금 글과 맞음·숨기기/보이기·지우기, 이 글 풀기·문제 더 만들기)
- Create: `study/ui/WrongNoteScreen.kt`(글별 묶음, 내 답·정답·틀린 횟수, 빼기)
- Create: `study/ui/QuestionGeneratorScreen.kt`+VM(조건→프롬프트 복사→붙여 넣기→읽기→미리보기 선택→저장)
- Modify: 홈 상단에 학습실 버튼, 글 상세 더보기에 "문제 만들기"·"AI 검토 프롬프트 복사", NavHost 경로.
- Test: `SolveViewModelTest`(채점·기록·결과), `GeneratorViewModelTest`(읽기→선택→저장).

- [ ] 실패하는 VM 테스트 → 구현 → 통과 → 전체 `testDebugUnitTest lintDebug assembleDebug` → 커밋

## 정한 것(웹과 다름)

- 문제 "고치기" 양식은 이번에 빼고, 오류 난 문제는 선택할 수 없게만 한다(AI 에게 다시 받아 붙여 넣기). 숨기기·지우기·확인은 있다.
- 복습 상태는 웹처럼 문제 행에 둔다. "풀이 기록에서 다시 계산"은 동기화(4~5단계) 때 병합 규칙으로 처리한다.
