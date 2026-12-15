# seulgae-tech-lab-app

슬개 기술 연구소(블로그·학습실)의 안드로이드 앱이에요. 서버(PC)가 꺼져 있어도 폰 안의 데이터로 모든 기능이 동작하고, 서버가 켜져 있으면 웹과 같은 데이터로 맞추는 것이 목표예요. (Kotlin + Jetpack Compose, 단일 `:app` 모듈)

- 요구사항: [docs/requirements.md](docs/requirements.md)
- 설계: [docs/superpowers/specs/2026-12-15-android-app-design.md](docs/superpowers/specs/2026-12-15-android-app-design.md)

## 지금 되는 것 (1~3단계)

- **홈**: 정리 완료 / 정리 중 탭, 카테고리 칩(글 수), 최신 글 순 목록
- **글 상세**: 카테고리·제목·날짜·태그·요약·본문. 더보기에서 상태 변경, 수정, 필기 보이기/숨기기, 반영한 필기 보기, 삭제
  - **마크다운**: 제목·문단·굵게/기울임/취소선·인라인 코드·링크·목록·할 일·인용·콜아웃(`> [!NOTE|TIP|WARNING]`)·접기(`<details>`)·표·코드 색칠. 상단 목차 버튼으로 제목 이동
  - **링크**: `#제목`과 `/posts/글주소`는 앱 안에서, 그 밖은 브라우저로 열어요. 그림은 아직 대체 글자(alt)로만 보여요.
  - **필기**: 상단 연필 버튼 → S Pen으로 쓰기(펜·형광펜·지우개, 색·굵기, 되돌리기·다시 실행). 손가락은 스크롤이고, "손가락으로도 쓰기"를 켜면 손가락도 써요. 자동 저장돼요.
  - 필기는 웹과 같은 블록 기준점(번호·해시)에 붙어서, 동기화 뒤에는 웹에서 쓴 필기와 같은 자리에 놓여요. 글이 바뀌어 자리를 잃은 필기는 흐리게 보이고 "다시 고정"이나 "삭제"를 고를 수 있어요.
- **글쓰기·수정**: 주소(slug)·제목·요약·카테고리·태그·본문·상태. 입력 규칙과 오류 문구는 웹과 같아요. 수정할 때 주소는 바꿀 수 없어요.
- **검색**: 제목·요약·본문 부분 일치(웹 서버와 같은 방식), 최근 검색어(지우기·전체 삭제·끄기)

- **학습실** (홈 상단 "학습실"): 서버·API 키 없이 폰에서 끝까지 돼요.
  - **홈**: 오늘 복습·오답 노트·새 문제·확인 필요 숫자와 풀기 버튼, 이번 주 기록(문제 수·정답률·연속 학습일), 카테고리로 좁히기, 글별 문제집(선택 삭제)
  - **문제 만들기** (글 상세 → 더보기): 조건(문제 수·유형·난이도) → 프롬프트 복사 → ChatGPT·Claude 답변 붙여 넣기 → 문제 읽기 → 미리보기에서 골라 저장. 깨진 JSON(굽은 따옴표·끝 쉼표)도 웹과 같이 고쳐 읽고, 근거 문장이 글의 어느 블록인지 찾아 둬요.
  - **풀이**: 객관식·단답형은 바로 채점(단답은 대소문자·띄어쓰기·문장부호 무시, "내 답도 맞음으로 처리"), 서술형은 채점 프롬프트 복사 뒤 ○△× 직접 선택. 끝나면 결과와 "틀린 것만 다시"
  - **복습 일정**: 맞히면 1·3·7·30일 뒤, 틀리거나 일부 맞으면 내일 + 오답 노트(연속 2번 맞히면 빠짐). "오늘"은 폰 시간대와 상관없이 한국 날짜예요.
  - **문제집·오답 노트**: 글이 바뀐 문제는 "확인 필요", 숨기기·지우기, 오답 노트는 내 답·정답·틀린 횟수와 빼기
- 글 상세 더보기에 **AI 검토 프롬프트 복사**도 있어요.

아직 안 되는 것: 서버 동기화와 로그인(4~5단계), "필기 보며 수정"(반영함 표시), 문제 "고치기" 양식(오류 난 문제는 AI 에게 다시 받아 붙여 넣기). 지금은 데이터가 폰에만 저장돼요.

## 빌드

- JDK 17이 필요해요.
- Android SDK **platform 37(android-37.2)** 와 build-tools 36.0.0이 필요해요(오디세이 앱과 같아요). `compileSdk`는 37.2, `targetSdk`는 36, `minSdk`는 26이에요.
- 루트에 `local.properties`를 만들어요(커밋하지 않아요).

  ```
  sdk.dir=C\:\\Users\\<사용자>\\Android\\Sdk
  lab.serverUrl=https://<블로그 서버 주소>
  ```

  `lab.serverUrl`은 동기화할 서버 주소예요. 공개 저장소라 주소는 이 파일에만 적어요. 비워 두면 빈 값으로 빌드돼요(1단계는 서버를 쓰지 않아요).

Windows 명령:

```
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
.\gradlew.bat :app:assembleRelease
```

- 디버그 APK: `app/build/outputs/apk/debug/app-debug.apk`
- 릴리스 APK: `app/build/outputs/apk/release/`

## 릴리스 서명

릴리스 APK는 직접 만든 키로 서명해요. 키는 한 번만 만들어서 계속 써요.

1. 키 만들기(JDK의 `keytool`):

   ```
   keytool -genkeypair -v -keystore techlab-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias techlab
   ```

2. `keystore.properties.example`을 `keystore.properties`로 복사하고 비밀번호를 채워요. `storeFile`은 프로젝트 루트 기준 경로예요.
3. `.\gradlew.bat :app:assembleRelease`를 실행하면 서명된 `app-release.apk`가 나와요.

`keystore.properties`, `*.jks`, `*.keystore`, `local.properties`는 커밋하지 않아요(`.gitignore`). `keystore.properties`가 없거나 비었으면 설치할 수 없는 `app-release-unsigned.apk`가 만들어져요.

**키 파일과 비밀번호를 잃어버리면 같은 앱으로 업데이트 설치를 할 수 없어요. 따로 안전하게 보관해 주세요.**

## 폰에 설치

1. APK 파일을 폰으로 옮겨요(USB, 클라우드, 메신저 등).
2. 파일을 열고 "출처를 알 수 없는 앱" 설치를 허용한 뒤 설치해요.
3. 또는 USB 디버깅을 켠 폰을 연결하고 `adb install -r app-release.apk`를 실행해요.

업데이트는 **같은 키로 서명한 APK를 덮어쓰기 설치**해야 폰 데이터가 유지돼요. 디버그 APK 위에 릴리스 APK는 서명이 달라 설치되지 않아요.
