# ForOauth for Android

Native Android (Java + framework Views) multi-provider AI chat client with OAuth, user-supplied API keys, model-specific reasoning effort, image/document attachments, Markdown rendering, conversation history and background streaming keep-alive.

> Independent community project. Not affiliated with or endorsed by CoralBricks, OpenCode, OpenRouter, Hugging Face, Poe, OpenAI or NanoGPT.

## Identity

ForOauth uses its own **Forge** identity: a geometric cobalt robot with a dark visor, lime pixel eyes and a cyan digital voice meter. The UI is a cool white-and-ink technical console with cobalt actions, lime signal accents and system sans-serif typography. It intentionally does not use soft pastel mascots, animals, blobs, blush, floppy ears or the original dental-inspired theme. The adaptive launcher icon is drawn from the same robot geometry and contains no third-party artwork.

## Features

- **OAuth / account connections:** CoralBricks browser handoff, OpenCode GO device OAuth with rotating refresh tokens, OpenRouter OAuth PKCE, Hugging Face device OAuth, Poe Authorization Code + PKCE, Sign in with ChatGPT token sharing with JWKS/RS256 validation, NanoGPT device login.
- **API keys:** CoralBricks, OpenRouter, Hugging Face, Poe, OpenAI and a live models.dev directory for API-key providers using OpenAI-compatible Chat Completions, OpenAI Responses or Anthropic Messages.
- **Reasoning effort:** per-model supported values shown only when available; mapped to each provider wire protocol.
- **Attachments:** gallery images, camera capture, files, voice input via the system recognizer, clipboard.
  - Images: EXIF rotation, resize, JPEG encoding, tap-to-view fullscreen.
  - PDF: high-resolution page rendering plus PDFBox-Android text-layer extraction; click the document tile/chip to view pages.
  - DOCX, XLSX, PPTX, ODF, EPUB, RTF and common text/code formats: local extraction into conversation context.
  - Text/code documents open in a scrollable extracted-text viewer.
- **Chat history:** multiple conversations per provider, titles/previews, reopen and delete.
- **Markdown:** headings, bold/italic/strikethrough, inline code, fenced code blocks with copy, lists, task checkboxes, quotes, links, and native GFM table blocks.
- **Streaming:** incremental SSE rendering, reasoning preview, stop control, network timeouts and one safe retry before any output.
- **Background streaming:** consent-guided foreground service with progress notification, stop action, connection-keeper notification and optional wake lock while a response is in flight.
- **Privacy:** credentials and conversations are encrypted locally with Android Keystore AES-256-GCM; `allowBackup=false`; no analytics, ads or tracking SDKs.

## Requirements

- Windows with PowerShell
- JDK 17
- Android SDK build-tools 35.0.0 and platform `android-35`
- bundletool 1.18.2 (AAB only)
- Python 3 is not required to build.

Set environment variables or place paths under `tools/` as used by the scripts:

```text
tools/jdk/jdk-17.0.21.1+2
tools/android-sdk/build-tools/35.0.0
tools/android-sdk/platforms/android-35/android.jar
tools/bundletool-all-1.18.2.jar
```

`app/assets` already contains the PDFBox-Android resources. Typography uses the device's system sans-serif font. No Gradle, AndroidX or network dependency resolution is needed at build time.

## Signing (not included)

Never commit a signing keystore or passwords. The build scripts read local signing configuration from environment variables:

```powershell
$env:FOROAUTH_KEYSTORE_PATH = 'C:\secure\your-upload-key.jks'
$env:FOROAUTH_STORE_PASSWORD = '...'
$env:FOROAUTH_KEY_PASSWORD = '...'   # optional; defaults to store password
$env:FOROAUTH_KEY_ALIAS = 'upload'
$env:FOROAUTH_DNAME = 'CN=Your Name, OU=Mobile, O=Your Org, C=KR'  # only used when generating a new key
```

Alternatively create an untracked `signing/local-signing.ps1` defining `$LocalKeystore`, `$LocalStorePass`, `$LocalKeyPass`, `$LocalAlias`. Both are ignored by `.gitignore`.

For a public fork, generate your own key and use GitHub Secrets/CI for signed releases. Never reuse the original author's key.

## Build

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File .\build-aab.ps1 -VersionCode 115 -VersionName '1.1.4'
```

Outputs go to `dist/ForOauth.apk` and `dist/ForOauth.aab` (ignored by git).

Release build uses R8 full-mode shrinking/obfuscation with mapping retained under `dist/mapping`. Do not publish an R8 mapping unless you intend to.

## Package / permissions

- Application ID: `ai.foroauth.mobile`
- minSdk 26, targetSdk 35
- Permissions: `INTERNET`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `WAKE_LOCK`, `POST_NOTIFICATIONS`
- The app reads only user-picked files, uses the system camera/voice-recognizer pickers and stores its own configuration in app-private storage.

## Security notes

- This repository contains no API keys, OAuth client secrets, signing keys or maintainer credentials.
- OAuth client IDs present in source are public client identifiers intended for native/public clients.
- Debug-only `app/src-debug` is excluded from release builds. Never distribute a debug build containing `DebugSeedActivity`.
- Please report vulnerabilities privately to the repository maintainer rather than opening a public issue with tokens or personal data.

## Third-party components

See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Source is available under the MIT License in [LICENSE](LICENSE).
