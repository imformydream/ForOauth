# Changelog

All notable changes are documented here and in GitHub Releases.

## 1.8.6 — 2026-12-28

### Manual update check only
- Removed automatic GitHub release lookup on app startup.
- Added standalone home-header Update check button; Account-sheet button uses the same label and manual action.
- README highlights local Tool Calling for PDF crop/create across three protocols.

## 1.8.5 — 2026-12-28

### Tool Calling completion and PDF rendering polish
- Chat Completions, Responses and Anthropic streaming tool loops connected through LocalToolRegistry and LocalToolAccumulator.
- Conditional tools/system instructions, maximum six rounds, cancellation, progress notifications, generated PDF auto-attachment and 400 fallback.
- Generated PDF file paths persisted; tiles open Android system save picker to download PDF.
- PDF export renders fenced code, headings, quotes, task lists and real bordered tables with wrapped cells, alternating rows and alignment.
- GitHub update checker downloads signed APK with progress.

## 1.7.1 — 2026-12-28

### Local PDF asset and tool engines (checkpoint)
- Embedded PDF image extraction into app-private JPEG assets with validated asset IDs.
- Native Markdown local:// image blocks with fullscreen preview and missing-image fallback.
- A4 PDF export inserts local images with aspect ratio, page-break handling and bitmap recycling.
- Added LocalPdfTools crop_pdf_region (normalized coordinates, clamp, cache asset) and create_pdf (local generated PDF).
- Protocol-level tool-call loops are not yet connected; these engines are not exposed to models yet.

## 1.6.0 — 2026-12-28

### In-app GitHub update checker
- Checks the public Releases API at startup and via Account → GitHub 업데이트 확인.
- Shows current/new version and release notes; downloads the APK with progress and opens the Android installer through a read-only FileProvider-style ContentProvider.
- Added REQUEST_INSTALL_PACKAGES and R8 keep rule for UpdateManager.ApkProvider.
- README Korean/English feature sections and version metadata synchronized.

## 1.5.0 — 2026-12-28

### On-device assistant document generation
- Added PDF and Word DOCX export buttons under completed assistant answers.
- PDF uses Android PdfDocument with A4 pagination, wrapped Korean text, heading styles, lists, tables as text and page numbers.
- DOCX is a real Office Open XML package generated natively with styled heading/body paragraphs and UTF-8 Korean text.
- Documents are written through Android's system save picker; no server upload or external office SDK is required.
- Repairs literal `` 
`` artifacts in README and restores Markdown line breaks.

## 1.4.4 — 2026-12-28

### Adaptive multi-PDF budget under provider 64MiB limit
- Before sending, totals all file-backed internal PDF page bytes. When over budget, progressively recompresses transport JPEG resolution and quality until raw page bytes fit within 24MiB.
- Base64 wire size remains below roughly 32MiB, leaving headroom for JSON and extracted text under OpenCode's 64MiB body limit.
- Only transport files are recompressed; high-resolution local PDF viewer files remain unchanged.

## 1.4.3 — 2026-12-28

### Multi-PDF memory and 64MiB request limit
- PDF pages now produce two files: a high-resolution local viewer JPEG and a lightweight 1280px/quality-60 transport JPEG.
- OpenCode streaming JSON writer encodes transport pages directly from files into Base64 on the network output stream. No full Base64 string or giant request byte array is retained per page.
- Request body stays chunked under provider limits for substantially larger multi-PDF selections while local viewer fidelity is preserved.

## 1.4.2 — 2026-12-28

### Multi-PDF upload stability and loading UI
- Stream JSON request bodies directly to the network connection with chunked UTF-8 output instead of building giant intermediate toString()/byte[] copies.
- Keeps PDF page payloads file-backed until request construction.
- Shows an indeterminate spinner, loading title and file count in the attachment strip while PDFs/documents or images are processed.
- Disables input and send/attach actions while processing to prevent races.

## 1.4.1 — 2026-12-28

### Large PDF memory stability
- PDF pages are rendered sequentially into app-private JPEG files instead of accumulating Base64 strings in memory and encrypted preferences.
- Loaded PDF page references are file-backed and encoded only when a network payload needs them.
- PDF viewer shows one page at a time with prev/next controls and recycles the previous bitmap instead of decoding every page simultaneously.
- Internal PDF page images remain stored once under the owning document.

## 1.4.0 — 2026-12-28

### Release engineering and polish
- New dedicated ForOauth release signing key; APK signing block and certificate DN no longer contain the old development alias/brand.
- OpenRouter HTTP-Referer now uses the project's GitHub URL instead of a placeholder domain.
- Internal PDF page images are stored once under the owning document and reconstructed for vision transport on load.
- Build scripts honor `JAVA_HOME`, `ANDROID_SDK_ROOT`/`ANDROID_HOME` and fetch PDFBox-Android classes from Maven when absent, enabling clean public builds.
- Added Windows GitHub Actions CI that builds APK/AAB with an ephemeral CI key and records SHA-256 checksums.
- Added CONTRIBUTING.md, SECURITY.md, issue/PR templates, demo GIF, README CI/release badges and release integrity guidance.

## 1.3.4
- Fixed R8 obfuscating `StreamKeepAliveService` so Android could not find or start it.
- Added persistent `ForOauth 연결` notification and working-state progress/stop card.
- Closing with Back or removing from Recents cancels streaming and removes notifications.
- Finishing a response in the background removes the connection notification.
- Provider switches immediately after successful CoralBricks/OpenCode/OpenRouter login.
- Removed three-page PDF and 200,000-character limits; expanded visible attachments to 24 images/24 documents, image input to 2048px and 6MB output, Office/text input to 64MB.
- PDF displays as one document tile. Digital text is extracted; scanned pages are hidden transport images only for vision-capable models.

## 1.3.0 – 1.3.3
- Extended foreground-service diagnostics and lifecycle handling.
- Introduced hidden internal image transport for scanned PDFs.

## 1.2.x
- Rebranded fully to ForOauth; removed legacy development names from packages, classes, preferences, docs and binary DEX.
- Replaced synthetic documentation previews with real emulator captures.
- Expanded factual Korean/English README and removed branding prose.

## Earlier releases
- OAuth/API-key multi-provider client, encrypted history/vault, native Markdown table rendering, PDF/Office extraction, attachments, background streaming and Forge launcher identity.
