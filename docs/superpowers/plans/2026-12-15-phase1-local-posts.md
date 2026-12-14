# 1단계: 앱 뼈대 + 로컬 글 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 서버 없이 폰 안에서 글 목록·카테고리·읽기·쓰기·수정·삭제·상태 변경·검색이 되는 안드로이드 앱 뼈대를 만든다.

**Architecture:** 슬개 오디세이 앱과 같은 단일 `:app` 모듈, 수동 의존성 컨테이너(`AppContainer`), 기능별 `data`/`ui` 패키지. 로컬 DB는 Room이고, 행마다 나중 동기화를 위한 `uid`·`serverVersion`·`dirty`·`deletedAt`를 처음부터 둔다(2단계 이후 마이그레이션을 피함). 마크다운 렌더러는 2단계라 이번 글 상세는 본문을 그대로 보여 준다.

**Tech Stack:** Kotlin 2.5, AGP 9.5, Compose BOM 2026.12, Material 3, Room 2.8(+FTS4), DataStore, kotlinx.serialization, JUnit4 + Robolectric. 버전은 `C:\IdeaProjects\seulgae-odyssey-app\gradle\libs.versions.toml`과 같게.

**Spec:** `docs/superpowers/specs/2026-12-15-android-app-design.md` (+ `docs/requirements.md`)

## Global Constraints
- 패키지·applicationId: `com.seulgae.techlab.app`. 앱 이름: `슬개 연구소`.
- compileSdk 37.2, targetSdk 36, minSdk 26, JDK 17. `local.properties`(`sdk.dir=C\:\\Users\\r1605\\Android\\Sdk`)는 커밋하지 않는다.
- 서버 주소는 커밋 금지: `local.properties`의 `lab.serverUrl` → `BuildConfig.SERVER_URL`(없으면 빈 문자열). 1단계는 네트워크를 쓰지 않지만 값 통로만 만든다.
- 서명은 오디세이와 같은 `keystore.properties` 방식(키·비밀번호 커밋 금지, `.gitignore`).
- 입력 규칙은 웹과 같다: slug `^[a-z0-9]+(?:-[a-z0-9]+)*$`, 제목 1~200자, 요약 ≤500, 카테고리 이름 ≤80, 태그 ≤20개·각 ≤40자(쉼표 분리, 공백 제거, 중복 제거), 본문 필수. 오류 문구도 웹(`frontend/src/pages/WritePage.jsx` validate)과 같게.
- 상태: `draft`(정리 중) / `done`(정리 완료). 새 글 기본 `draft`. `done`으로 바꾸면 `doneAt`=지금.
- 삭제는 `deletedAt`만 채운다(목록·검색에서 제외). 삭제된 글의 slug도 다시 쓸 수 없다(웹과 같음).
- 모든 화면 문구는 한국어, 다크 테마 기본. 코드 주석은 한국어, 클래스·메서드 KDoc에 `@author 길태형`.
- 시간은 `Clock` 주입(테스트에서 고정).

## Review Focus
1. 같은 slug 저장 시도(살아 있는 글·삭제된 글 모두) → 거절하고 웹과 같은 문구.
2. 카테고리 이름을 새로 입력 → 카테고리 자동 생성, 같은 이름(대소문자·앞뒤 공백 차이)은 하나로.
3. 수정 중 slug 변경 시도 → 막힘(slug 입력칸 비활성).
4. 검색어에 특수문자(`"`, `*`, `-`)가 있어도 FTS 쿼리가 터지지 않음.
5. 저장할 때마다 `dirty=true`, `updatedAt` 갱신 — 나중 동기화가 바뀐 행을 찾을 수 있어야 함.

---

### Task 1: Gradle 뼈대와 빈 앱

**Files:** Create `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`, `gradle/wrapper/*`, `gradlew`, `gradlew.bat`, `.gitignore`, `keystore.properties.example`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/src/main/java/com/seulgae/techlab/app/{TechLabApp.kt, MainActivity.kt, AppContainer.kt}`, `app/src/main/java/com/seulgae/techlab/app/ui/theme/{Theme.kt, Tokens.kt, Type.kt}`, 리소스(앱 이름, 런처 아이콘 — 웹 `frontend/public/icon-512.png` 기반), `app/src/test/.../BuildConfigTest.kt`

**Interfaces:**
- Produces: `class AppContainer(context: Context, clock: Clock = Clock.systemDefaultZone())`, `TechLabApp.container`, 테마 `TechLabTheme { }`.

- [ ] Step 1: 오디세이 파일을 기준으로 위 파일 작성(패키지·이름 교체, `lab.serverUrl`→`buildConfigField("String","SERVER_URL", ...)`). Manifest에 `INTERNET` 권한(2단계 이후 동기화용) 선언.
- [ ] Step 2: 테스트 `BuildConfigTest.serverUrlIsString()` — `assertNotNull(BuildConfig.SERVER_URL)`.
- [ ] Step 3: Run `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug` — Expected: BUILD SUCCESSFUL.
- [ ] Step 4: Commit `[YYYYMMDD]앱 뼈대(Compose·Room·서명 설정)`.

### Task 2: 글 입력 규칙 (순수 Kotlin)

**Files:** Create `post/PostRules.kt`; Test `post/PostRulesTest.kt`

**Interfaces:**
- Produces: `object PostRules { val SLUG: Regex; fun parseTags(input: String): List<String>; fun validate(form: PostForm): String? }`, `data class PostForm(slug, title, summary, categoryName, tagsText, bodyMd, status: PostStatus)`, `enum class PostStatus(val code: String) { DRAFT("draft"), DONE("done") }`.

- [ ] Step 1: 실패 테스트 — 웹의 `validate` 각 분기와 같은 입력·문구(예: slug `"Hello"` → `"주소(slug)는 영문 소문자·숫자와 하이픈(-)만 쓸 수 있습니다."`, 제목 201자 → `"제목은 200자 이하여야 합니다."`, 정상 → `null`), `parseTags(" a, b ,a,, ")` → `["a","b"]`.
- [ ] Step 2: Run `.\gradlew.bat :app:testDebugUnitTest --tests "*PostRulesTest"` — Expected: FAIL(미정의).
- [ ] Step 3: 구현. Step 4: 같은 명령 PASS. Step 5: Commit.

### Task 3: Room 글·카테고리 저장소

**Files:** Create `data/AppDatabase.kt`, `data/Converters.kt`, `post/data/{PostEntity.kt, CategoryEntity.kt, PostDao.kt, PostRepository.kt}`, `post/Post.kt`; Test `post/data/PostRepositoryTest.kt`(Robolectric, in-memory DB)

**Interfaces:**
- Produces:
  - `PostEntity(uid: String PK, slug: String unique, title, summary, bodyMd, categoryUid: String?, tags: List<String>, status: String, createdAt: Instant, updatedAt: Instant, doneAt: Instant?, deletedAt: Instant?, serverVersion: Long?, dirty: Boolean)`
  - `CategoryEntity(uid PK, serverId: String?, label: String, normalized: String unique, createdAt, updatedAt, deletedAt, serverVersion, dirty)` — `normalized` = 앞뒤 공백 제거 + 소문자.
  - `data class Post(...)`(화면용, 카테고리 이름 포함)
  - `PostRepository(dao, db, clock)`: `fun observeList(status: PostStatus?, categoryUid: String?): Flow<List<Post>>`(최신 `createdAt` 먼저, 삭제 제외), `fun observeCategories(status: PostStatus?): Flow<List<CategoryCount>>`, `suspend fun get(slug): Post?`, `suspend fun create(form): Result<Post>`, `suspend fun update(slug, form): Result<Post>`, `suspend fun setStatus(slug, status)`, `suspend fun delete(slug)`.
  - 실패는 `Result.failure(PostError(message))`, 메시지: 겹침 `"이미 있는 주소(slug)입니다: {slug}"`, 수정 중 slug 변경 `"주소(slug)는 바꿀 수 없습니다."`, 규칙 위반은 `PostRules.validate` 문구.
- [ ] Step 1: 실패 테스트 — 생성 후 목록·조회, 같은 slug 재생성 거절(삭제된 글 포함), 새 카테고리 이름 자동 생성·`" Spring "`과 `"spring"`은 하나, 저장마다 `dirty=true`·`updatedAt`=clock, `done` 변경 시 `doneAt` 설정, 삭제 후 목록 제외.
- [ ] Step 2: Run `--tests "*PostRepositoryTest"` FAIL. Step 3: 구현(`room.schemaDirectory`). Step 4: PASS. Step 5: Commit.

### Task 4: 검색과 최근 검색어

**Files:** Create `post/data/PostFts.kt`(FTS4 `content=` 외부 콘텐츠, title·summary·bodyMd), `search/SearchQuery.kt`, `search/RecentSearchStore.kt`(DataStore); Test `search/SearchQueryTest.kt`, `search/RecentSearchStoreTest.kt`, `PostRepositoryTest`에 검색 사례 추가

**Interfaces:**
- Produces: `object SearchQuery { fun toFts(input: String): String? }`(단어마다 `"단어"*`로 감싸고 `"`는 제거, 빈 입력 → null), `PostRepository.search(input: String): List<Post>`, `RecentSearchStore`: `val items: Flow<List<String>>`, `val off: Flow<Boolean>`, `suspend fun add(term)`(최대 10, 최신 먼저, 중복은 앞으로, off면 저장 안 함), `remove(term)`, `clear()`, `setOff(Boolean)` — 웹 `recentSearches.js`와 같은 규칙.
- [ ] Step 1: 실패 테스트 — `toFts("a \"b* -c")`가 예외 없는 쿼리, 제목·본문 일치 검색, 삭제 글 제외, 최근 검색어 규칙 5가지.
- [ ] Step 2: FAIL 확인. Step 3: 구현. Step 4: PASS. Step 5: Commit.

### Task 5: 화면 — 목록·상세·쓰기·검색

**Files:** Create `ui/TechLabNavHost.kt`, `post/ui/{HomeScreen.kt, HomeViewModel.kt, PostDetailScreen.kt, PostDetailViewModel.kt, WriteScreen.kt, WriteViewModel.kt}`, `search/ui/{SearchScreen.kt, SearchViewModel.kt}`; Test `post/ui/WriteViewModelTest.kt`, `post/ui/HomeViewModelTest.kt`

**Interfaces:**
- Consumes: Task 2·3·4.
- Produces: 경로 `home`, `post/{slug}`, `write`, `write/{slug}`, `search`.
- 화면(웹 모바일 기준): 홈 — 상단 한 줄(앱 이름, 🔍, ⋮), 탭 `정리 완료`/`정리 중`, 카테고리 칩(개수), 글 행(제목·카테고리·날짜), 글쓰기 FAB. 상세 — 카테고리·제목·날짜·태그·본문(1단계는 선택 가능한 텍스트), 더보기(정리 중으로/정리 완료, 수정, 삭제 확인 대화상자). 쓰기 — slug(수정 땐 비활성)·제목·요약·카테고리(기존 이름 제안)·태그·본문·상태, 저장 시 오류 문구 표시, 저장 안 하고 나가면 확인. 검색 — 웹 `/search`와 같음(뒤로, 입력, 최근 검색어 목록·×·전체 삭제·끄기/켜기, 결과 목록).
- [ ] Step 1: 실패 테스트 — `WriteViewModel`: 잘못된 입력이면 `error` 문구·저장 안 됨, 정상 저장 후 `saved=slug`, 수정 모드 slug 고정. `HomeViewModel`: 탭·카테고리 바꾸면 목록이 걸러짐.
- [ ] Step 2: FAIL. Step 3: 구현. Step 4: PASS. Step 5: Commit.

### Task 6: 마무리 검증과 문서

**Files:** Modify `README.md`(빌드·서명·설치·`lab.serverUrl` 안내, 오디세이 README 형식)

- [ ] Step 1: Run `.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` — Expected: BUILD SUCCESSFUL, lint 오류 0.
- [ ] Step 2: 에뮬레이터·폰이 있으면 `adb install -r app/build/outputs/apk/debug/app-debug.apk` 후 글 쓰기→목록→검색→상태 변경→삭제를 직접 확인. 없으면 "실기기 확인 안 함"으로 보고.
- [ ] Step 3: Commit, PR, merge.
