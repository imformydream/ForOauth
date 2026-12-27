# CoralCode 개인정보 처리방침 / Privacy Policy

시행일: 2026-12-27 · 앱: CoralCode (`ai.coralcode.mobile`)

## 수집하는 정보

CoralCode는 개발자 서버를 운영하지 않으며, 계정·대화·토큰을 개발자에게 전송하거나 판매하지 않습니다.

- **기기 내 저장:** OAuth 액세스·리프레시 토큰, 사용자가 직접 입력한 제공자 API 키, 제공자별 Client ID(예: Poe), 대화 기록·첨부 이미지(EXIF 회전 보정 후 1280px 이하 JPEG로 축소), 선택한 모델·reasoning effort 설정은 Android Keystore의 AES-256-GCM 키로 암호화되어 사용자 기기에만 저장됩니다. 개발자는 이를 받지 않습니다.
- **이미지·문서·음성 처리:** 사용자가 선택한 이미지는 앱 내부에서만 디코딩·축소·재인코딩되며, 원본 파일 경로나 갤러리 목록을 개발자가 수집하지 않습니다. 첨부 이미지는 사용자가 메시지를 보낼 때 선택한 제공자의 공식 API로만 전송됩니다. 파일 첨부는 사용자가 고른 이미지 또는 최대 200,000자의 UTF-8 텍스트/코드 문서만 읽어 대화 컨텍스트로 전송하며 PDF·압축·바이너리 파일은 저장하거나 업로드하지 않습니다. 사진 촬영은 시스템 카메라 앱으로 촬영한 사진을 앱 전용 임시 항목으로 읽은 뒤 삭제합니다. 음성 입력은 시스템 음성 인식 화면을 이용하고 녹음 파일을 앱이 저장하지 않습니다. 클립보드는 사용자가 `＋ → 클립보드`를 명시적으로 선택할 때만 읽습니다. 카메라·마이크·저장소·연락처 권한을 앱이 직접 요청하지 않습니다.
- **제공자로 직접 전송:** 사용자가 입력한 프롬프트와 대화 기록, OAuth 토큰 또는 API 키는 사용자가 선택한 제공자(CoralBricks, OpenCode, OpenRouter, Hugging Face, Poe, OpenAI 및 models.dev에서 선택한 제공자)의 공식 HTTPS 엔드포인트로만 전송됩니다. 해당 제공자의 개인정보 처리방침·이용약관이 적용됩니다.
- **OAuth 공개 메타데이터:** OpenCode 동적 클라이언트 등록 시 앱 이름과 loopback 콜백 주소를 전송합니다. OpenRouter·Poe·Hugging Face·ChatGPT는 PKCE 공개 코드 챌린지·상태값·공개 클라이언트 ID를 전송하며, Poe Client ID는 사용자가 Poe 개발자 콘솔에서 발급한 값을 사용합니다. ChatGPT는 OpenAI가 발급한 사용자 소유 에이전트 클라이언트 ID와 JWKS 공개키로 ID 토큰을 검증합니다.
- **API 키 선택:** OpenRouter·Poe·Hugging Face·CoralBricks 및 실시간 디렉터리의 제공자는 사용자가 원할 경우 API 키 직접 입력을 선택할 수 있습니다. 키는 입력 즉시 해당 제공자 공식 HTTPS API로만 검증 요청되며 기기 밖 개발자 서버로 전송되지 않습니다.
- **수집하지 않음:** 개발자는 이름·이메일·연락처·위치·연락처 주소록·광고 ID·기기 식별자를 수집하지 않습니다. 분석 SDK, 광고 SDK, 추적 SDK가 없습니다.

## 보관 및 삭제

- OAuth 토큰·API 키·대화는 로그아웃 또는 앱 데이터 삭제 시 기기에서 제거됩니다. 앱은 자체 계정을 만들지 않으므로 개발자 서버에 보관된 사용자 데이터가 없습니다.
- OpenCode·Hugging Face·ChatGPT 등 토큰 해지·갱신 엔드포인트를 제공하는 제공자는 로그아웃 시 토큰을 해지하거나 로컬 자격 증명을 삭제합니다. CoralBricks 기기 키는 제공자 콘솔에서, OpenRouter·Poe·Hugging Face·OpenAI API 키는 각 제공자 콘솔에서도 폐기할 수 있습니다.
- OAuth로 발급된 OpenRouter/Poe 키와 일반 API 키는 openrouter.ai·poe.com·각 제공자 콘솔에서 언제든지 폐기할 수 있습니다.
- 클라우드 백업은 비활성화(`allowBackup=false`)되어 있습니다.

## 권한과 보안

- 사용 권한: `INTERNET`만 사용합니다.
- 평문 HTTP는 허용하지 않습니다. OAuth 콜백은 `127.0.0.1`의 일회용 루프백 소켓만 사용합니다.
- 릴리스는 R8 최적화·난독화로 빌드되며 디버그 로그와 테스트 진입점을 포함하지 않습니다.

## 아동

본 앱은 만 13세 미만 아동을 대상으로 하지 않으며 아동의 개인정보를 의도적으로 수집하지 않습니다.

## 문의

개인정보 문의: `[DEVELOPER_EMAIL]` · 시행일로부터 30일 내 변경 시 앱/store listing에 고지합니다.

---
This app does not operate a developer backend and does not collect or sell personal data. OAuth tokens, user-supplied provider API keys, conversations and settings stay encrypted on-device with Android Keystore. Prompts, tokens and API keys are sent only over HTTPS to the provider selected by the user, under that provider's own privacy policy. The app contains no analytics, ads, tracking, or crash-reporting SDK that transmits data to the developer.
