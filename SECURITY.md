# Security Policy

## Supported Versions

Security fixes are applied to the `main` branch and shipped in the latest released `android-v*` build.

## Reporting a Vulnerability

Do **not** open a public GitHub issue. Report privately via [GitHub Private Vulnerability Reporting](https://github.com/413d/skolko-app/security/advisories/new).

Please include:

- Steps to reproduce
- The affected version or commit
- The impact (what an attacker could gain)

## Security Properties

- **Local-only data**: rates and UI state are stored in the app's private, offline-first DataStore; no user data is uploaded.
- **HTTPS only**: rate fetching uses `usesCleartextTraffic="false"`; cleartext traffic is blocked by the manifest.
- **Minimal permissions**: only `INTERNET` is requested.
- **Zero telemetry**: no analytics, crash-reporting, ads, or third-party trackers.
- **Verifiable releases**: release APKs are signed and published with `SHA256SUMS.txt` and GitHub SLSA Build Provenance attestations.
