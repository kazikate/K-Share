# Code Signing Policy

## Current Status
Windows desktop binaries (`K-Share-<version>.exe` and the launcher inside `K-Share-<version>-Windows-Portable.zip`) are currently **unsigned**. K-Share is preparing an application to the [SignPath Foundation](https://signpath.org/) free open-source code-signing program. Acceptance is not guaranteed; this document will be updated once code signing is active.

Until Windows code signing is enabled, users can verify the integrity of all release artifacts using the `SHA256SUMS.txt` file published alongside each GitHub Release.

## Intended Scope
When code signing is enabled:
* Only reproducible release artifacts built directly from public source code in this repository via GitHub Actions (`.github/workflows/release.yml`) will be submitted for signing.
* Signed binaries will be limited to K-Share's own Windows installer and executable artifacts. Third-party runtime libraries bundled by `jpackage` are not re-signed.
* Android and Wear OS APKs continue to be signed independently using the project's dedicated release keystore stored in GitHub Actions Secrets.

## Team & Roles
K-Share is maintained as a solo open-source project with GitHub two-factor authentication (2FA) enabled:
* **Authors / Committers:** [@kazikate](https://github.com/kazikate)
* **Reviewers:** [@kazikate](https://github.com/kazikate)
* **Approvers:** [@kazikate](https://github.com/kazikate)

## Privacy Policy
K-Share does not collect, store, or transmit personal data, analytics, or telemetry to any external network system unless explicitly requested by the user (optional public GitHub Releases API check for updates). Full details are available in [PRIVACY.md](PRIVACY.md).

## License
K-Share is licensed under the [GNU General Public License v3.0 (GPLv3)](LICENSE).
