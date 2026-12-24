# Security Policy

## Supported Versions

Security fixes are provided for the latest release on the `main` / `production` branches.

| Version | Supported |
| :--- | :--- |
| Latest (`1.0.x`) | Yes |
| Older releases | No (please upgrade to the latest signed APK) |

## Offline Privacy & Attack Surface

ChopChop Search declares **zero `INTERNET` permission** (`android.permission.INTERNET` is absent from `AndroidManifest.xml`), sets `android:allowBackup="false"`, and uses scoped `<queries>` instead of `QUERY_ALL_PACKAGES`. All search indexing, ranking, and motion gesture detection run strictly on-device with no analytics, trackers, or remote endpoints.

## Verifying Official Releases

1. Download both `chopchop-search-vX.Y.Z.apk` and `chopchop-search-vX.Y.Z.apk.sha256` from [GitHub Releases](https://github.com/SrcsticSamy/chopchop-search/releases).
2. Verify the APK checksum before installing:
   ```bash
   sha256sum -c chopchop-search-vX.Y.Z.apk.sha256
   ```
3. Verify the APK signing certificate SHA-256 fingerprint using `apksigner`:
   ```bash
   apksigner verify --print-certs chopchop-search-vX.Y.Z.apk
   ```
   Official releases are signed with SHA-256 certificate fingerprint:
   ```
   c91ee32508d831a48a2a93bed2a85974456a0f59acb95203c9ace346c0f56a03
   ```

## Reporting a Vulnerability

If you discover a security or privacy vulnerability (for example, an exported component leak, intent injection, or permission bypass):

- **Private disclosure (preferred):** Open a private report via [GitHub Security Advisories](https://github.com/SrcsticSamy/chopchop-search/security/advisories/new).
- **Non-sensitive issues:** If private advisories are unavailable or the issue is already public, open a [GitHub Issue](https://github.com/SrcsticSamy/chopchop-search/issues).

Please include steps to reproduce, the affected ChopChop Search version, and Android version/device details if applicable.
