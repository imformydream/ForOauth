# ForOauth for Android

**하나의 계정, 모든 AI를 연결.** — Forge 로봇 아이덴티티를 가진 네이티브 Android 멀티 AI 콘솔.

![ForOauth Forge banner](docs/forge-banner.png)

> 독립적인 커뮤니티 오픈소스 프로젝트입니다. CoralBricks, OpenCode, OpenRouter, Hugging Face, Poe, OpenAI, ChatGPT, NanoGPT 또는 기타 제공자와 제휴·공식 인증 관계가 없습니다.

---

## 한국어

### 소개

ForOauth는 좋아하는 AI를 한 앱에서 연결해 대화하기 위한 **네이티브 Android(Java + framework Views)** 클라이언트입니다. Kotlin/Compose, WebView, React Native, Flutter가 아니라 전통적인 Android View와 Java로 작성했으며 Gradle 없이 `aapt2 → javac → R8 → zipalign → apksigner`로 재현 가능하게 빌드합니다.

앱의 시각적 정체성은 **Forge**입니다. 코발트빛 금속 머리, 딥 네이비 바이저, 라임 안테나·픽셀 눈, 시안 디지털 보이스 바와 기하학 볼트를 가진 오리지널 로봇이며, 런처 아이콘과 앱 내 마스코트가 같은 기하학을 공유합니다. UI는 쿨 화이트·잉크 네이비·코발트 블루·라임 포인트의 테크니컬 스튜디오 스타일입니다.

### 실제 실행 화면

아래 이미지는 모두 제작 환경에서 **ForOauth 1.2.x release APK를 Android 13(API 31) 공식 에뮬레이터에 클린 설치해 직접 실행하고 캡처한 실제 화면**입니다. 로그인·OAuth 토큰·대화 기록·이메일·전화번호·조직 ID가 없는 새 설치 상태에서 촬영했으며, 합성 UI 목업이 아닙니다.

| 실제 홈 화면 | 실시간 제공자 탐색 | 첨부 시트 |
|---|---|---|
| ![Forge home on Android](docs/actual-forge-home.png) | ![Provider directory](docs/actual-provider-directory.png) | ![Attachment options](docs/actual-attachments.png) |

실제 캡처에는 `연결 0개`에 해당하는 기본 상태만 보이며 계정 정보는 포함되지 않습니다. 상단 배너는 프로젝트를 위해 제공된 오리지널 Forge 아트워크입니다.

### 주요 기능

- **공식 OAuth / 계정 연결**
  - CoralBricks: 브라우저 승인 핸드오프, 일회용 키 협상, 기기 봉인 키
  - OpenCode GO: RFC 8628 device OAuth, 동적 공개 클라이언트, 단일 사용 refresh token 회전
  - OpenRouter: 공식 OAuth PKCE + loopback 콜백, 사용자 소유 키 교환
  - Hugging Face: 공개 CLI device OAuth, refresh token
  - Poe: Authorization Code + 필수 PKCE S256, 사용자가 자신의 Poe Client ID 등록
  - Sign in with ChatGPT: 공개 토큰 공유 플로우, 동적 사용자 소유 에이전트 클라이언트, OpenAI JWKS `kid` 기반 RS256 서명 및 issuer/audience/nonce/expiry 검증
  - NanoGPT: 공식 CLI device login, 앱 전용 `sk-nano-…` 키
- **API 키**
  - CoralBricks, OpenRouter, Hugging Face, Poe, OpenAI 및 실시간 `models.dev` 디렉터리의 API 키 제공자
  - OpenAI-compatible Chat Completions, OpenAI Responses, Anthropic Messages 라우팅
  - 디렉터리는 앱 업데이트 없이 새로 나타난 제공자를 검색
- **모델별 Reasoning effort**
  - 모델이 실제 지원하는 `none/minimal/low/medium/high/xhigh/max` 값만 표시
  - 제공자·프로토콜별 필드로 변환해 전송
- **이미지·문서 첨부**
  - 앨범 이미지 최대 3장: EXIF 회전 보정, 최대 1280px JPEG 압축, 입력창 미리보기·삭제
  - 사진 촬영, 시스템 음성 인식, 클립보드 텍스트/이미지
  - 이미지 탭 시 전체 화면 뷰어
  - **PDF**: `PdfRenderer` 고해상도 페이지 이미지 + PDFBox-Android 텍스트 레이어 추출, 문서 타일/칩 탭 시 페이지 뷰어
  - **DOCX/XLSX/PPTX**: 본문·표·시트·슬라이드 텍스트 로컬 추출
  - ODT/ODS/ODP/Flat ODF, EPUB, RTF
  - TXT/Markdown/CSV/JSON/XML/YAML/HTML/CSS/JS/TS/Java/Kotlin/Python/C/C++/C#/Go/Rust/Ruby/PHP/Swift/Dart/Lua/Shell/SQL 등
- **Markdown**
  - GFM 표를 문자 그림이 아닌 **네이티브 `TableLayout` 셀**로 렌더링: 한글 줄바꿈, 열 정렬, 긴 셀 자동 높이
  - 제목, 굵게·기울임·취소선, 인라인 코드, 여러 백틱, fenced code + 언어 라벨 + 복사 버튼
  - 불릿·번호·작업 목록(`☐/☑`), 인용, 수평선, 링크·오토링크·일반 URL
  - 완료된 사고 과정 요약에도 Markdown 적용
- **스트리밍 UX**
  - 증분 append 렌더링, 48ms 펄스, 프레임 단위 자동 스크롤
  - 사용자가 위로 스크롤하면 추적 중지, 우하단 `↓` 버튼으로 복귀
  - 본문·사고 과정이 아직 없는 순수 초기 연결 실패는 1.4초 후 1회 자동 재시도
  - 부분 응답이 이미 온 뒤에는 중복 과금을 막기 위해 자동 재시도하지 않음
  - 긴 추론을 위해 연결 30초, 읽기 20분 타임아웃
- **백그라운드 응답**
  - 동의 안내 후 Foreground Service `dataSync` + 지속 알림 + 최대 6시간 PARTIAL_WAKE_LOCK
  - `[ForOauth] … 응답 생성 중` · `작업하는 중` · 진행 바 · `[ForOauth] 중지` 액션
  - `ForOauth 연결` 별도 유지 알림
  - Android 13+ 알림 권한 및 채널 차단 여부를 확인해 설정 이동 안내
  - 앱 전환·홈·화면 끄기 중 스트림 유지. 강제 종료·프로세스 제거 시 중단될 수 있으며 서버 resumable streaming은 지원하지 않음
- **대화 기록**
  - 제공자·대화별 메시지·첨부 암호화 저장
  - 여러 채팅 목록, 제목·미리보기·시간, 다시 열기, 확인 후 삭제
  - 새 대화가 이전 방을 덮어쓰지 않음
  - 기존 단일 기록 자동 이행

### 보안·개인정보 설계

- Android Keystore 기반 AES-256-GCM `SecureVault`로 자격 증명·대화·첨부 메타데이터 암호화
- `android:allowBackup="false"` 및 데이터 추출 규칙으로 클라우드 백업 차단
- 평문 HTTP 금지, `INTERNET` 외 권한은 백그라운드 알림·서비스용도로만 사용
- 분석 SDK, 광고 SDK, 추적 SDK, 개발자 백엔드 없음
- 카메라·마이크·전체 저장소·연락처 권한을 직접 요청하지 않음
- 파일은 시스템 문서 선택기를 통해 **사용자가 고른 파일만** 읽음
- PDF/Office 처리와 Markdown 렌더링은 전부 로컬
- OAuth 승인은 외부 브라우저에서 수행하며 비밀번호를 수집하지 않음
- API 키는 검증 후 암호화 저장되며 로그에 남기지 않음
- 디버그 전용 `DebugSeedActivity`는 release manifest/DEX에 포함되지 않음
- R8 full-mode 축소·난독화, 소스 파일명 제거

### 설치

1. [Releases](../../releases)에서 서명된 `ForOauth-1.2.1.apk`를 다운로드합니다.
2. Android 8.0(API 26) 이상 기기에서 설치합니다.
3. “출처를 알 수 없는 앱 설치”를 허용합니다.
4. 상단 제공자 검색에서 OAuth 제공자를 고르거나 API 키 제공자를 검색해 연결합니다.
5. 백그라운드 유지가 필요하면 Android 알림 권한을 허용합니다.

### 소스에서 빌드

필요 도구: Windows PowerShell, JDK 17, Android SDK build-tools 35.0.0, platform `android-35`. AAB는 bundletool 1.18.2.

```text
tools/jdk/jdk-17.0.21.1+2
tools/android-sdk/build-tools/35.0.0
tools/android-sdk/platforms/android-35/android.jar
tools/bundletool-all-1.18.2.jar
```

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File .\build-aab.ps1 -VersionCode 117 -VersionName '1.2.1'
```

### 서명 키 — 저장소에 없음

서명키·비밀번호·mapping·APK/AAB는 커밋하지 않습니다. 빌드 스크립트는 다음 환경변수를 읽습니다.

```powershell
$env:FOROAUTH_KEYSTORE_PATH = 'C:\secure\your-upload-key.jks'
$env:FOROAUTH_STORE_PASSWORD = '...'
$env:FOROAUTH_KEY_PASSWORD = '...'   # 선택, 기본값은 store 비밀번호
$env:FOROAUTH_KEY_ALIAS = 'upload'
```

또는 `.gitignore`된 `signing/local-signing.ps1`에 `$LocalKeystore`, `$LocalStorePass`, `$LocalKeyPass`, `$LocalAlias`를 정의합니다. 포크는 반드시 자신의 키를 생성하세요.

### 패키지·권한

- Application ID `ai.foroauth.mobile`
- `versionName 1.2.1`, `versionCode 117`
- `minSdk 26`, `targetSdk 35`
- `INTERNET`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `WAKE_LOCK`, `POST_NOTIFICATIONS`

### 알려진 한계

- 구형 바이너리 `.doc/.xls/.ppt`, 암호화 PDF, 손상된 PDF는 안내 후 거부
- PDF 페이지 이미지는 최대 3페이지, 텍스트 레이어는 최대 200,000자 범위
- LaTeX 수식, Mermaid 다이어그램, 원격 이미지 임베드 렌더링은 미지원
- 백그라운드 스트림은 Android foreground-service 정책 내 best-effort이며 강제 종료 후 자동 재개 없음
- 일부 제공자의 OAuth는 사용자 자신의 Client ID 등록이나 유료 구독을 요구할 수 있음

---

## English

### Overview

ForOauth is a native Android client for connecting multiple AI providers in one place. It is written in **Java with traditional framework Views** — no Kotlin UI, Compose, WebView, React Native, Flutter, AndroidX or Gradle. Builds are manually reproducible with `aapt2 → javac → R8 → zipalign → apksigner`.

The visual identity is **Forge**, an original geometric cobalt robot with a deep-navy visor, lime pixel eyes and beacon, cyan digital voice bars and brass/blue fasteners. The adaptive launcher icon uses the same geometry. The interface is a cool-white, ink-navy, cobalt-blue and lime technical studio design with system sans-serif typography.

### Real app screenshots

Every screenshot below is a real capture of the signed ForOauth release APK running on a clean official Android 13 (API 31) emulator during development. No account was connected, no conversation history existed, and no email address, token, organization ID, phone number or other personal data is present. These are actual application captures, not synthetic UI mockups.

| Home | Live provider discovery | Attachment sheet |
|---|---|---|
| ![Real Forge home screen](docs/actual-forge-home.png) | ![Real provider directory](docs/actual-provider-directory.png) | ![Real attachment options](docs/actual-attachments.png) |

The top banner is the original Forge artwork supplied for the project.

### Feature summary

- Public-client OAuth flows for CoralBricks, OpenCode GO, OpenRouter, Hugging Face, Poe, Sign in with ChatGPT and NanoGPT
- Direct API keys for major hubs plus a live `models.dev` provider directory
- Chat Completions, OpenAI Responses and Anthropic Messages adapters
- Per-model reasoning effort mapped to each wire protocol
- Image, camera, voice, clipboard, PDF, modern Office, ODF, EPUB, RTF and text/code attachments
- Local PDFBox-Android text extraction and high-resolution page rendering
- Native Android `TableLayout` GFM tables, headings, emphasis, strike, tasks, quotes, links, syntax-labelled fenced code and copy action
- Streaming with incremental text updates, reasoning preview, cancel, scroll following and jump-to-bottom button
- Conversation list, restore and delete
- Foreground-service background streaming with explicit consent, progress/stop and connection-keeper notifications
- Keystore AES-256-GCM encrypted local credentials, chats and attachments; no analytics, ads, tracking or developer backend

### Verification and build

The project builds on Windows PowerShell with JDK 17 and Android SDK build-tools 35.0.0. PDFBox-Android 2.0.27.0 and its character-map resources are bundled locally; no dependency download happens during build. See the Korean build and signing sections above for commands and required environment variables.

### Security policy

Never post API keys, OAuth tokens, authorization codes, private keys or personal screenshots in issues. Signing material, `dist/`, `artifacts/`, `tools/` and temporary authentication files are ignored. For a fork, generate a new signing key and configure it through environment variables or GitHub Actions Secrets.

### License

Original source is released under the [MIT License](LICENSE). Third-party components are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Provider names and trademarks belong to their respective owners.
