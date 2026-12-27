# Contributing

Thank you for helping improve ForOauth.

1. Open an issue describing the bug or proposed change. Never include API keys, OAuth tokens, authorization codes, signing keys or personal screenshots.
2. Fork the repository and create a topic branch.
3. Keep changes focused. The app intentionally uses Java and Android framework Views without Gradle, AndroidX, Compose or WebView.
4. Build locally with `powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1`. The script can fetch PDFBox-Android classes from Maven when `tools/pdfbox-android.jar` is absent.
5. Set signing credentials through the `FOROAUTH_*` environment variables. Never commit a keystore, password, mapping file or signed binary to a pull request.
6. Test on an Android emulator or device: provider selection after login, normal and scanned PDFs, large attachments, streaming stop, Back-button cleanup and notification permission states.
7. Submit a pull request using the template. CI builds and verifies APK/AAB with an ephemeral CI-only key; CI artifacts are not maintainer release signatures.

By contributing, you agree that your code is licensed under the MIT License.
