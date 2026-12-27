# ForOauth for Android

**하나의 계정, 모든 AI를 연결.** — OAuth와 API 키로 여러 AI 제공자를 한 앱에서 사용하는 네이티브 Android 클라이언트.

![ForOauth](docs/forge-banner.png)

[![Android CI](https://github.com/imformydream/ForOauth/actions/workflows/android-ci.yml/badge.svg)](https://github.com/imformydream/ForOauth/actions/workflows/android-ci.yml) [![Latest release](https://img.shields.io/github/v/release/imformydream/ForOauth)](https://github.com/imformydream/ForOauth/releases/latest) [![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

![ForOauth actual app screens](docs/demo.gif)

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
- 이미지 최대 24장, 회전 보정·리사이즈 후 전송, 전체 화면으로 보기
- PDF는 문서 타일 하나로만 표시됩니다. 디지털 PDF는 텍스트를 추출하고, 스캔 PDF는 이미지 입력을 지원하는 모델에 한해 페이지 이미지를 화면에 노출하지 않고 내부 전송해 내용을 읽습니다. 문서를 탭하면 기기에서 페이지를 미리 볼 수 있습니다.
- DOCX·XLSX·PPTX·ODF·EPUB·RTF 및 텍스트·코드 파일에서 내용 추출
- 첨부한 문서를 탭하면 추출 텍스트 또는 PDF 페이지를 스크롤해서 조회

**로딩 표시**

- PDF·문서·이미지를 처리하는 동안 첨부 영역에 회전형 스피너와 처리 상태·파일 개수를 표시
- 처리 중에는 입력창 안내가 로딩 상태로 바뀌고 전송·첨부 버튼이 비활성화

**Markdown 표시**

- 제목, 굵게, 기울임, 취소선, 인라인 코드, 코드블록과 코드 복사 버튼
- 불릿·번호·작업 목록, 인용문, 수평선, 링크·이미지 링크·자동 URL 링크
- GFM 표를 Android 네이티브 표로 표시: 열 정렬, 한글 줄바꿈, 긴 셀 높이 자동 조정

**문서 생성·내보내기**

- 완료된 AI 답변 하단의 `PDF로 저장`·`Word로 저장` 버튼으로 실제 문서 파일 생성
- PDF: Android PdfDocument 기반 다중 페이지 A4, 한글 글꼴, 제목·문단·목록·표 텍스트 줄바꿈과 페이지 번호
- Word: Office Open XML `.docx` 생성, 제목·본문 서식과 UTF-8 한글 지원
- 시스템 저장 화면에서 사용자가 파일 이름과 위치를 선택해 저장
- PDF·Markdown·표 등 모델이 작성한 요약 결과를 로컬에서 문서로 렌더링하며 클라우드 업로드 없음

**대화 기록**

- 실행 중인 사고 과정과 최종 답변 저장
- 제공자별 여러 대화 보관, 이전 대화 다시 열기, 대화 삭제
- 새 대화를 시작해도 기존 대화는 유지

**백그라운드 응답**

- 응답 중 앱을 나가도 계속 받을지 안내하고, 동의한 경우에만 포그라운드 서비스 실행
- 알림에 `작업하는 중`, 진행 바, `[ForOauth] 중지` 버튼 표시
- 기능을 켜 두면 응답 중이 아닐 때도 `ForOauth 연결` 유지 알림 표시
- 응답이 완료되거나 취소되면 알림과 서비스 종료
- `계정` 화면에서 백그라운드 응답 켜기·끄기 설정

**GitHub 자동 업데이트 확인**

- 앱 시작 시 공개 GitHub Releases에서 최신 버전 확인
- 새 버전이 있으면 현재 버전·버전 코드·변경 사항을 안내하고 `업데이트 다운로드` 제공
- APK 다운로드 진행률·용량 표시 후 Android 시스템 설치 화면으로 연결
- `계정` 화면의 `GitHub 업데이트 확인` 버튼으로 수동 확인 가능
- GitHub API 오류·네트워크 오류 시 일반 대화 기능은 영향받지 않음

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

1. [Releases](../../releases)에서 `ForOauth-1.8.5.apk` 다운로드
2. Android 8.0(API 26) 이상 기기에 설치
3. 상단 제공자 영역을 탭해 OAuth 또는 API 키로 제공자 연결
4. 백그라운드 응답 알림을 받으려면 Android 알림 권한 허용

### 소스 빌드

필요 도구: Windows PowerShell, JDK 17, Android SDK build-tools 35.0.0, platform `android-35`.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File .\build-aab.ps1 -VersionCode 140 -VersionName '1.8.5'
```

서명키와 비밀번호는 저장소에 포함되지 않습니다.

```powershell
$env:FOROAUTH_KEYSTORE_PATH = 'C:\secure\your-upload-key.jks'
$env:FOROAUTH_STORE_PASSWORD = '...'
$env:FOROAUTH_KEY_PASSWORD = '...'
$env:FOROAUTH_KEY_ALIAS = 'upload'
```

### 이번 버전 `1.8.5` 변경 사항

**릴리스·공개 품질**

- 전용 ForOauth 릴리스 서명키로 새로 서명하고 APK 서명 블록·인증서의 옛 개발 별칭 제거
- OpenRouter Referer를 실제 GitHub 저장소 URL로 교체
- 대용량 PDF 안정화: 페이지를 Base64로 메모리에 동시 보관하지 않고 앱 전용 JPEG 파일로 한 장씩 저장
- PDF 문서 뷰어를 페이지 1장씩 읽고 이전 비트맵을 재활용하는 방식으로 변경
- PDF 내부 전송 이미지는 문서 페이지에 한 번만 저장하고 불러올 때 복원해 중복 저장 감소
- `JAVA_HOME`·`ANDROID_SDK_ROOT` 환경변수와 자동 PDFBox 의존성 다운로드를 지원해 공개 소스만으로 CI 빌드 가능
- Windows GitHub Actions CI에서 APK/AAB 빌드·체크섬 생성, 보안·기여·이슈·PR 문서와 데모 GIF 추가

**알림·백그라운드 응답**

- R8 난독화가 `StreamKeepAliveService`를 `c.R5`로 바꿔 매니페스트의 서비스 이름과 어긋나던 문제를 수정했습니다. 이전에는 Android가 서비스를 찾지 못해 알림이 표시되지 않았습니다.
- 백그라운드 응답이 켜져 있으면 응답하지 않을 때도 **`ForOauth 연결`** 알림을 지속 표시합니다.
- 응답 중에는 **`[ForOauth] … 작업하는 중`**, 진행 바, **`[ForOauth] 중지`** 액션이 포함된 작업 카드를 표시하고, 응답이 끝나면 연결 알림으로 돌아갑니다.
- `계정` 화면에서 서비스 상태·알림 권한·시스템 알림·채널 중요도·마지막 오류를 확인할 수 있습니다.
- 뒤로가기로 앱을 종료하거나 최근 앱 목록에서 제거하면 서비스·연결 알림·작업 알림을 즉시 제거합니다. 앱을 나가 응답이 완료된 경우에도 연결 알림을 남기지 않습니다.

**로그인 후 제공자 선택**

- CoralBricks·OpenCode GO·OpenRouter 로그인 성공 후 해당 제공자로 즉시 전환하도록 수정했습니다. 더 이상 CoralBricks에 고정된 채 다시 검색해야 하지 않습니다.

**첨부 용량·개수**

- PDF 3페이지 제한을 제거해 모든 페이지를 처리합니다.
- 문서 추출 텍스트의 200,000자 제한과 추가 텍스트 잘라내기를 제거했습니다.
- 첨부 이미지를 최대 24장, 첨부 문서를 최대 24개까지 허용합니다.
- 이미지 최대 해상도 2048px, 압축 결과 최대 6MB로 확대했습니다.
- 텍스트·RTF 입력과 DOCX/XLSX/PPTX 내부 XML 한도를 64MB로 확대했습니다.

**PDF 첨부와 스캔 PDF**

- PDF는 채팅에 문서 타일 하나로만 표시됩니다. 페이지 이미지가 사진 첨부나 썸네일처럼 추가되지 않습니다.
- 디지털 PDF는 텍스트를 추출해 모델에 전달합니다.
- 스캔 이미지 PDF는 페이지 이미지를 화면에 표시하지 않고, 이미지 입력을 지원하는 모델에만 내부 전송합니다. 따라서 채팅 첨부는 PDF 하나만 보이면서 스캔본 내용도 읽을 수 있습니다.
- 텍스트·이미지 입력을 모두 지원하지 않는 모델에서는 스캔 PDF 첨부 시 안내를 표시합니다.
- 첨부한 PDF 문서를 탭하면 기기에서 페이지 미리보기와 추출 내용을 확인할 수 있습니다.

### 패키지 정보

- Application ID `ai.foroauth.mobile`
- Java 패키지 `ai.foroauth.mobile`
- `versionName 1.8.5`, `versionCode 140`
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
- Up to 24 images, with rotation correction and resizing before upload; tap to view fullscreen
- PDF is displayed only as one document tile. Digital PDFs provide extracted text; for scanned PDFs, page images are sent internally only to image-capable models without appearing as chat attachments. Tap the document to view rendered pages locally
- DOCX, XLSX, PPTX, ODF, EPUB, RTF, text and code extraction
- Tap an attached document to read its extracted text or rendered PDF pages

**Document generation and export**

- Save any completed answer as a real PDF or Word document through Android's system save picker
- Native A4 multi-page PDF with Korean system font, headings, wrapped body text, lists, table text and page numbers
- Standard Office Open XML DOCX with styled headings/body paragraphs and UTF-8 Korean
- Processing happens locally without a document-generation server or external Office SDK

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
- While enabled, keeps the separate `ForOauth 연결` connection notification visible even when no response is running
- Removes notifications and stops the service when generation finishes or is cancelled
- Background response can be turned on or off from the Account screen

**Automatic GitHub update checks**

- Checks the public GitHub Releases feed when the app starts
- Shows the installed version, latest release tag and release notes when an update exists
- `Download update` streams the APK with progress and size, then opens Android's system installation screen
- Manual `Check GitHub updates` action in the Account sheet
- Rate-limit or network failures never block normal chat usage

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

Download `ForOauth-1.8.5.apk` from [Releases](../../releases), install on Android 8.0 (API 26) or later, then choose a provider at the top of the home screen.

### Build and package

Requirements: Windows PowerShell, JDK 17, Android SDK build-tools 35.0.0 and platform `android-35`. See the Korean build section for commands and signing environment variables. Signing keys and passwords are not included in the repository.

### What changed in `1.8.5`

**Release and repository quality**

- Re-signed with a dedicated ForOauth release key; old development alias removed from signing block and certificate DN
- OpenRouter Referer now points to the project GitHub repository
- Large PDF stability: pages are rendered into app-private JPEG files one at a time instead of retaining every page as Base64 in memory
- Document viewer reads one page at a time and recycles the previous bitmap
- PDF internal vision images are stored once with the owning document and reconstructed on load
- Build scripts honor JAVA_HOME, ANDROID_SDK_ROOT/ANDROID_HOME and fetch PDFBox-Android classes when absent
- Added Windows GitHub Actions CI for APK/AAB builds and checksums, security/contribution/issue/PR docs, and a demo GIF made from real captures

**Notifications and background responses**

- Fixed R8 renaming `StreamKeepAliveService` to `c.R5` while the manifest still referenced the original class, which prevented Android from starting the service and showing notifications.
- When background responses are enabled, the `ForOauth 연결` notification now remains visible even while no response is running.
- During generation, a `[ForOauth] … 작업하는 중` card shows a progress bar and a working `[ForOauth] 중지` action. It returns to the connection notification when generation ends.
- Added service state, notification permission, system notification status, channel importance and last-error diagnostics to the Account sheet.
- Closing the app with Back or removing it from Recents immediately stops the service and removes both notifications. If a response finishes after leaving the app, the connection notification is removed as well.

**Provider selection after login**

- CoralBricks, OpenCode GO and OpenRouter now become the active provider immediately after a successful login instead of leaving the app on CoralBricks and requiring another provider search.

**Attachment capacity**

- Removed the three-page PDF cap: all pages are processed.
- Removed the 200,000-character document limit and remaining text truncation.
- Expanded visible attachments to up to 24 images and 24 documents.
- Increased image processing to a maximum 2048px dimension and up to 6MB compressed output.
- Increased text/RTF input and DOCX/XLSX/PPTX XML entry limits to 64MB.

**PDF and scanned documents**

- A PDF is shown as one document tile only. Page renderings are no longer added as visible image attachments or thumbnails.
- Digital PDFs send extracted text to the model.
- Scanned PDF pages are sent internally only to models that support image input, without appearing in chat. The attachment stays visually PDF-only while the model can read the scanned pages.
- Models without the required text or image input show an explanatory message for scanned PDFs.
- Tapping the attached PDF opens local page previews and extracted content on the device.

### Package information

- Application ID `ai.foroauth.mobile`
- Java package: `ai.foroauth.mobile`
- Version: `1.8.5` (versionCode `129`)
- minSdk `26`, targetSdk `35`
- License: MIT

Third-party components are described in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
