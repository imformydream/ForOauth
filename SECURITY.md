# Security Policy

## Reporting a vulnerability

Please report security issues privately using GitHub's **Security → Report a vulnerability** advisory feature for this repository. Do not open a public issue containing API keys, OAuth access or refresh tokens, authorization codes, signing material, conversation data or other personal information.

Include the affected version, Android version and device, reproduction steps and the security impact. Allow time for investigation and a coordinated fix before public disclosure.

## Supported versions

Security fixes target the latest published release. Older releases may not receive patches.

## Release integrity

- Release signing keys and passwords are never stored in the repository.
- Maintainer release APKs are signed with a dedicated ForOauth release key.
- CI builds use throwaway CI-only keys and are not official maintainer-signed releases.
- Verify downloaded releases against the SHA-256 checksum in the corresponding GitHub Release.

## Scope

The app processes untrusted model output, documents and network responses. Relevant areas include encrypted local storage, OAuth token handling, Markdown/link handling, PDF and Office parsers, exported Android components, permission use and background-service lifecycle. Reports must be based on this repository's code or official release artifacts.
