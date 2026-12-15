# 2단계: 마크다운 렌더러와 필기 구현 계획

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 글 상세에서 본문을 웹처럼 마크다운으로 그리고(목차·콜아웃·접기·표·코드 색칠), 웹과 같은 블록 기준점으로 S Pen 필기를 쓰고 지우고 폰에 저장한다.

**Architecture:** commonmark-java(+GFM 확장)로 파싱해 앱의 블록 모델(`MdDocument`)로 바꾼다. 이때 웹 `rehypeBlockAnchors`와 같은 순서로 블록 번호(`blockIndex`)와 FNV-1a 해시(`blockHash`)를 붙인다. Compose 렌더러는 블록마다 화면 사각형을 기록하고, 필기 층은 그 사각형으로 웹 `geometry.js`와 같은 계산을 한다. 필기 상태·되돌리기는 웹 `noteState.js`를 그대로 옮긴 순수 Kotlin이고, Room `tb` 대신 `NoteEntity`(동기화 열 포함)에 0.7초 뒤 자동 저장한다.

**Tech Stack:** Kotlin, Compose, commonmark-java 0.33.0(core, ext-gfm-tables, ext-gfm-strikethrough, ext-task-list-items, ext-autolink), Room 2.8.5(AutoMigration 1→2), DataStore.

**Spec:** `docs/superpowers/specs/2026-12-15-android-app-design.md` (§2 마크다운, §5 공통 규칙 `blockAnchors`, §8 단계 2)

## Global Constraints

- 패키지 `com.seulgae.techlab.app`, KDoc `@author 길태형`·`@version`, 주석은 한국어.
- 블록 번호·해시는 웹과 **완전히 같아야** 한다: 대상 태그 h1~h6·p·li·pre·table·blockquote, 문서 순서(앞순회), 해시 = 공백을 한 칸으로 줄이고 앞뒤를 자른 글자의 FNV-1a 32비트(UTF-16 단위) 16진수 8자리. 날 HTML 은 해시 글자에서 빠진다.
- 필기 좌표는 웹과 같은 형식: `strokes` = `[[[x, y, 필압], ...], ...]`, x·y 는 기준점에서의 거리(refWidth 기준 단위). 앱은 dp 를 CSS px 처럼 쓴다(배율 = 현재 폭 / refWidth 라 단위가 달라도 맞는다).
- 도구·색·굵기 목록은 웹 `NoteToolbar.jsx`와 같은 값, 같은 묶음 규칙(같은 블록·같은 도구/색/굵기로 3초 안에 이어 쓰면 한 묶음), 지우개 반경 12.
- 공개 저장소: 서버 주소·키를 커밋하지 않는다.

## Review Focus

1. 웹에서 쓴 필기가 앱에서 같은 블록에 붙는지 — 블록 번호·해시가 웹과 다르면 모든 필기가 "위치 확인 필요"로 뜬다(샘플 글로 웹 값과 비교하는 테스트).
2. 손가락 스크롤이 필기 모드에서도 되는지(펜만 쓰기, "손가락으로도 쓰기"를 켜면 손가락도 쓰기).
3. 글이 바뀐 뒤의 필기: 같은 해시 블록으로 옮기기, 없으면 stale 로 흐리게 + 다시 고정·삭제.
4. 1단계 APK 를 깔아 둔 폰에서 DB 버전이 올라가도 글이 지워지지 않는지(AutoMigration).
5. 되돌리기 뒤 저장: 지운 묶음은 표시 삭제(deletedAt), 되살린 묶음은 다시 살아나는지.

---

### Task 1: 마크다운 블록 모델과 웹 같은 기준점

**Files:** Create `markdown/MdModel.kt`, `markdown/MdParser.kt`, `markdown/BlockHash.kt`, `markdown/Slugger.kt`; Test `markdown/MdParserTest.kt`; Modify `gradle/libs.versions.toml`, `app/build.gradle.kts`.

**Interfaces — Produces:**
- `fun hashText(text: String): String` (웹 `hashText`와 같은 값)
- `object MdParser { fun parse(source: String): MdDocument }`
- `data class MdDocument(val blocks: List<MdBlock>, val headings: List<MdHeading>)`, `MdHeading(id, text, depth, blockIndex)`
- `sealed interface MdBlock` — `Heading(level, inlines, id, anchor)`, `Paragraph(inlines, anchor)`, `BulletList/OrderedList(items, tight, start)`, `ListItem(children, task: Boolean?, anchor)`, `CodeBlock(lang, code, anchor)`, `Table(header, rows, aligns, anchor)`, `Quote(children, anchor)`, `Callout(kind, label, titleAnchor, children)`, `Details(title, children)`, `Rule`, `RawHtml(text)`; `BlockAnchor(index, hash)`
- `sealed interface MdInline` — Text, Code, Bold, Italic, Strike, Link(url, children), Image(alt), Break(hard), RawHtml

- [ ] 테스트: `sample.md`(콜아웃·같은 줄 [!WARNING]·느슨한/빽빽한 목록·할 일·인용·코드·표·접기·날 HTML·같은 제목 두 번)의 (번호, 태그, 해시, 제목 id) 가 웹 파이프라인 출력과 같다. `hashText("")`, `hashText("  a \n b ")==hashText("a b")`.
- [ ] 실패 확인 → 구현 → 통과 → 커밋.

### Task 2: 필기 순수 계산(웹 geometry·strokes·noteState 이식)

**Files:** Create `note/NoteGeometry.kt`, `note/NoteStrokes.kt`, `note/NoteHistory.kt`, `note/PenSettings.kt`; Test `note/NoteGeometryTest.kt`, `note/NoteHistoryTest.kt`.

**Produces:** `BlockRect(index, hash, left, top, width, height)`, `findBlockAt`, `toAnchor`, `resolveBlock`, `estimateShift`, `layoutNote`, `toLocal`, `toScreen`, `boundsOf`; `appendPoint`, `hitStroke`, `normalizePressure`; `NoteGroup`(key=uid, …), `NoteHistory`(addStroke, eraseStrokes, removeGroup, patchGroup, undo, redo, 100개 제한); `PenSettings`(tool,color,width,allowTouch)+`switchTool`, 색·굵기 상수.

- [ ] 웹 테스트와 같은 경우: 해시 같은 블록으로 이동(moved), 없으면 stale + shift, 지우개가 모든 획을 지우면 묶음 제거, 되돌리기/다시 실행, patch 가 기록 전체에 적용.

### Task 3: 필기 저장소

**Files:** Create `note/data/NoteEntity.kt`, `NoteDao.kt`, `NoteRepository.kt`, `note/PenSettingsStore.kt`; Modify `AppDatabase`(version 2, AutoMigration 1→2), `AppContainer`; Test `note/data/NoteRepositoryTest.kt`.

**Produces:** `NoteRepository.load(postUid): List<NoteGroup>`, `save(postUid, groups, saved: Map<String,String>): Map<String,String>`(바뀐 것만 쓰고 없어진 것은 deletedAt, dirty=true, 반환은 새 저장 모양), `PenSettingsStore.pen: Flow<PenSettings>`, `set(PenSettings)`.

### Task 4: 마크다운 화면과 목차

**Files:** Create `markdown/ui/MarkdownView.kt`, `markdown/ui/CodeHighlight.kt`, `markdown/ui/MdTable.kt`; Modify `PostDetailScreen.kt`; Test `markdown/CodeHighlightTest.kt`.

- 블록마다 `onGloballyPositioned`로 필기 층 기준 사각형을 `BlockRect`로 보고한다. 링크: http(s) 는 브라우저, `#id` 는 그 제목으로 스크롤, `/posts/{slug}` 는 앱 글 상세. 이미지는 alt 글자로 표시(네트워크 이미지 불러오기는 동기화 단계 뒤).
- 상단 바 목차 버튼(제목이 있을 때) → 누르면 그 제목으로 스크롤.

### Task 5: 필기 층·도구·ViewModel

**Files:** Create `note/ui/NoteLayer.kt`, `note/ui/NoteToolbar.kt`, `note/ui/NoteViewModel.kt`; Modify `PostDetailScreen.kt`, `TechLabNavHost.kt`; Test `note/ui/NoteViewModelTest.kt`.

- read: 그리기만. draw: 펜(Stylus)·지우개 끝(Eraser)·"손가락으로도 쓰기" 켠 손가락만 소비, 나머지 터치는 스크롤. 저장은 마지막 변경 0.7초 뒤와 "필기 끝"·화면 떠날 때.
- 더보기: 필기 숨기기/보이기, 반영한 필기 보기(n). stale 묶음 위에 "글이 바뀌어 위치 확인 필요" → 여기에 다시 고정 / 필기 삭제.
- 하단 도구 막대(웹의 끌어 옮기는 동그라미 대신 폰 화면에 맞춘 고정 막대).

### Task 6: 검증·README·PR

- [ ] `.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` 성공, README "지금 되는 것" 갱신, PR 만들고 머지.
