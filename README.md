# ForOauth for Android

**하나의 계정, 모든 AI를 연결.** — OAuth와 API 키로 여러 AI 제공자를 한 앱에서 사용하는 네이티브 Android 클라이언트.

![ForOauth](docs/forge-banner.png)

> 독립적인 커뮤니티 오픈소스 프로젝트이며 각 AI 제공자와 제휴·공식 인증 관계가 없습니다.

## 한국어

### 앱 소개

ForOauth는 Android 기기에서 여러 AI 제공자를 연결해 대화할 수 있는 클라이언트입니다. Java와 Android framework Views로 작성했으며 Gradle 없이 `aapt2 → javac → R8 → zipalign → apksigner`로 빌드합니다.

### 실제 실행 화면

Android 13 공식 에뮬레이터에 release APK를 설치해 직접 실행한 화면입니다. 로그인하지 않은 기본 상태에서 캡처했으며 계정 정보나 대화 내용은 없습니다.

| 홈 화면 | 제공자 탐색 | 첨부 선택 |
|---|---|---|
| ![홈 화면](docs/actual-forge-home.png) | ![제공자 탐색](docs/actual-provider-directory.png) | ![첨부 선택](docs/actual-attachments.png) |

### 현재 제공하는 기능

**제공자 연결**

- CoralBricks: OAuth 또는 API 키
- OpenCode GO: OAuth
- OpenRouter: OAuth 또는 API 키
- NanoGPT: OAuth 또는 API 키
- Hugging Face: OAuth 또는 API 키
- Poe: OAuth 또는 API 키
- OpenAI: API 키
- Sign in with ChatGPT: ChatGPT 계정 로그인
- `models.dev` 기반 실시간 제공자 검색: 검색된 API 키 제공자 연결

**모델과 대화**

- 연결한 제공자의 사용 가능한 모델 목록 조회
- 모델이 지원하는 경우 Reasoning effort(`자동`, `최대` 등) 선택
- OpenAI-compatible Chat Completions, OpenAI Responses, Anthropic Messages 형식의 스트리밍 대화
- 답변 생성 중 중지 버튼으로 취소
- 사고 과정 미리보기와 최종 답변 표시
- 응답이 길어지면 자동 스크롤하며, 사용자가 위로 올리면 자동 추적을 멈추고 우측 하단 `↓` 버튼으로 맨 아래 이동
- 연결 직후 응답이 시작되기 전 끊긴 경우 1회 자동 재시도

**첨부**

- 앨범에서 이미지 선택, 카메라 촬영, 파일 선택, 음성 입력, 클립보드 붙여넣기
- 이미지 최대 3장, 회전 보정·리사이즈 후 전송, 전체 화면으로 보기
- PDF 페이지 이미지 변환과 텍스트 추출, 첨부 문서를 탭해 문서 내용 보기
- DOCX·XLSX·PPTX·ODF·EPUB·RTF 및 텍스트·코드 파일에서 내용 추출
- 첨부한 문서를 탭하면 추출 텍스트 또는 PDF 페이지를 스크롤해서 조회

**Markdown 표시**

- 제목, 굵게, 기울임, 취소선, 인라인 코드, 코드블록과 코드 복사 버튼
- 불릿·번호·작업 목록, 인용문, 수평선, 링크·이미지 링크·자동 URL 링크
- GFM 표를 Android 네이티브 표로 표시: 열 정렬, 한글 줄바꿈, 긴 셀 높이 자동 조정

**대화 기록**

- 실행 중인 사고 과정과 최종 답변 저장
- 제공자별 여러 대화 보관, 이전 대화 다시 열기, 대화 삭제
- 새 대화를 시작해도 기존 대화는 유지

**백그라운드 응답**

- 응답 중 앱을 나가도 계속 받을지 안내하고, 동의한 경우에만 포그라운드 서비스 실행
- 알림에 `작업하는 중`, 진행 바, `[ForOauth] 중지` 버튼 표시
- `ForOauth 연결` 유지 알림 표시
- 응답이 완료되거나 취소되면 알림과 서비스 종료
- `계정` 화면에서 백그라운드 응답 켜기·끄기 설정

### 개인정보와 보안

- 자격 증명·대화 내용·첨부 정보를 Android Keystore 기반 AES-256-GCM으로 기기에 암호화 저장
- `allowBackup=false`로 앱 데이터 클라우드 백업 비활성화
- 분석 SDK, 광고 SDK, 추적 SDK 없음
- OAuth 승인은 외부 브라우저에서 진행하며 비밀번호를 수집하지 않음
- 이미지·PDF·문서 변환과 Markdown 렌더링은 기기에서 로컬 처리
- 파일 첨부는 Android 시스템 문서 선택기로 사용자가 선택한 파일만 읽음
- 요청 권한: `INTERNET`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `WAKE_LOCK`, `POST_NOTIFICATIONS`
- 카메라 촬영은 시스템 카메라 앱, 음성 입력은 시스템 음성 인식기를 사용하므로 카메라·마이크·전체 저장소 권한을 직접 요청하지 않음

### 설치

1. [Releases](../../releases)에서 `ForOauth-1.2.1.apk` 다운로드
2. Android 8.0(API 26) 이상 기기에 설치
3. 상단 제공자 영역을 탭해 OAuth 또는 API 키로 제공자 연결
4. 백그라운드 응답 알림을 받으려면 Android 알림 권한 허용

### 소스 빌드

필요 도구: Windows PowerShell, JDK 17, Android SDK build-tools 35.0.0, platform `android-35`.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File .\build-aab.ps1 -VersionCode 117 -VersionName '1.2.1'
```

서명키와 비밀번호는 저장소에 포함되지 않습니다.

```powershell
$env:FOROAUTH_KEYSTORE_PATH = 'C:\secure\your-upload-key.jks'
$env:FOROAUTH_STORE_PASSWORD = '...'
$env:FOROAUTH_KEY_PASSWORD = '...'
$env:FOROAUTH_KEY_ALIAS = 'upload'
```

### 패키지 정보

- Application ID `ai.foroauth.mobile`
- Java 패키지 `ai.foroauth.mobile`
- `versionName 1.2.1`, `versionCode 117`
- `minSdk 26`, `targetSdk 35`
- MIT License

---

## English

### About

ForOauth is a native Android client for chatting with multiple AI providers through OAuth or API keys. It is written in Java using Android framework Views and builds with `aapt2 → javac → R8 → zipalign → apksigner` without Gradle.

### Actual app screenshots

Captured from the release APK running on a clean Android 13 emulator. No account is signed in and no personal data is shown.

| Home | Provider discovery | Attachments |
|---|---|---|
| ![Home](docs/actual-forge-home.png) | ![Provider discovery](docs/actual-provider-directory.png) | ![Attachments](docs/actual-attachments.png) |

### Available features

**Provider connections**

- CoralBricks: OAuth or API key
- OpenCode GO: OAuth
- OpenRouter: OAuth or API key
- NanoGPT: OAuth or API key
- Hugging Face: OAuth or API key
- Poe: OAuth or API key
- OpenAI: API key
- Sign in with ChatGPT: account login
- Live provider discovery through `models.dev` for API-key providers

**Models and chat**

- Fetches available models for connected providers
- Per-model reasoning effort controls where the model supports them
- Streaming chat using OpenAI-compatible Chat Completions, OpenAI Responses or Anthropic Messages formats
- Stop control while a response is being generated
- Reasoning preview and final answer display
- Automatic scroll following, a jump-to-bottom `↓` button after scrolling up, and one automatic retry when the initial connection fails before any output

**Attachments**

- Gallery images, camera capture, documents, voice input and clipboard
- Up to three images, with rotation correction and resizing before upload; tap to view fullscreen
- PDF page rendering and text extraction
- DOCX, XLSX, PPTX, ODF, EPUB, RTF, text and code extraction
- Tap an attached document to read its extracted text or rendered PDF pages

**Markdown**

- Headings, bold, italic, strikethrough, inline code, fenced code blocks and copy button
- Bullet, numbered and task lists, blockquotes, horizontal rules and links
- GFM tables rendered with native Android table cells, including column alignment, Korean wrapping and automatic row height

**Conversation history**

- Saves reasoning previews and final answers
- Keeps multiple conversations per provider; reopen or delete a selected conversation
- Starting a new chat does not overwrite an existing one

**Background responses**

- Asks before enabling background keep-alive, then runs a foreground service only when enabled
- Shows working status, progress bar and `[ForOauth] 중지` stop action
- Shows a separate `ForOauth 연결` ongoing notification
- Removes notifications and stops the service when generation finishes or is cancelled
- Background response can be turned on or off from the Account screen

### Privacy and security

- Credentials, conversation content and attachment metadata are encrypted at rest with AES-256-GCM using Android Keystore
- Cloud backup disabled through `allowBackup=false`
- No analytics, advertising or tracking SDKs
- OAuth authorization opens in an external browser; passwords are not collected
- PDF, document and Markdown processing runs locally on the device
- File attachments use the Android system document picker and only read files selected by the user
- Declared permissions: `INTERNET`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `WAKE_LOCK`, `POST_NOTIFICATIONS`
- Camera capture and speech input use system intents; the app does not request broad camera, microphone or storage permissions

### Install

Download `ForOauth-1.2.1.apk` from [Releases](../../releases), install on Android 8.0 (API 26) or later, then choose a provider at the top of the home screen.

### Build and package

Requirements: Windows PowerShell, JDK 17, Android SDK build-tools 35.0.0 and platform `android-35`. See the Korean build section for commands and signing environment variables. Signing keys and passwords are not included in the repository.

- Application ID: `ai.foroauth.mobile`
- Java package: `ai.foroauth.mobile`
- Version: `1.2.1` (versionCode `117`)
- minSdk `26`, targetSdk `35`
- License: MIT

Third-party components are described in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
