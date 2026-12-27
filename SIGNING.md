# Signing Valera releases

## Persistent signing identity (public info only)

- Format: PKCS12 keystore
- Alias: `valera`
- Key: RSA 2048, SHA-256
- Valid: 2026-12-27 — 2054-05-14
- Certificate SHA-256 fingerprint:
  `EB:13:20:3B:12:36:A7:8C:EF:1B:57:84:12:5F:91:D8:23:EE:56:B9:44:8B:DA:AD:C0:15:92:17:27:61:F3:F2`

The fingerprint is public: use it to verify that a downloaded APK was signed
with this key, e.g. `apksigner verify --print-certs app-release.apk`.

## Where the private key lives — NOT in this repository

This is a public repository, so the private key and its passwords must never
be committed (see `.gitignore`: `*.p12`, `*.key`, `valera-release*`, ...).
They are stored only as encrypted GitHub Actions secrets:

`Settings → Secrets and variables → Actions → New repository secret`

| Secret name           | Value source (local, git-ignored files) |
|-----------------------|-----------------------------------------|
| `SIGNING_KEYSTORE`    | contents of `valera-release.b64` (base64 of the `.p12`) |
| `KEY_ALIAS`           | `KEY_ALIAS` in `valera-release-creds.txt` |
| `KEY_STORE_PASSWORD`  | `KEY_STORE_PASSWORD` in `valera-release-creds.txt` |
| `KEY_PASSWORD`        | `KEY_PASSWORD` in `valera-release-creds.txt` |

A combined copy-paste file `valera-release-secrets.txt` (same four
`NAME=value` lines) is generated locally next to the keystore. None of these
files are tracked by git.

When all four secrets are present, CI decodes the keystore, signs the release
APK with it, verifies the signature, and publishes a GitHub Release (releases
are published only from `main`). Without them CI falls back to a temporary
per-run key and does not publish a release.

## Backup — critical

Save the `.p12` file together with its passwords (e.g. in an encrypted
password manager / offline backup) **outside** this repository. Android only
allows updating an installed app with the same signing key: if the key or its
password is lost, existing installs can never be updated in place and users
must uninstall and reinstall a differently-signed build.
