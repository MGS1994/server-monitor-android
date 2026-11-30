# Privacy Policy — Server Monitor

**Last updated:** November 30, 2026

**Server Monitor** is an open-source, self-hosted server and Docker monitoring app. Your privacy is respected by design:

## 1. Data Collection & Storage
- **No developer servers or analytics:** Server Monitor does **not** collect, transmit, or sell any telemetry, analytics, crash reports, or personal data to the developer or any third party.
- **Local-only storage:** Your server URLs, bearer tokens, SSH credentials (username, password, or private keys), saved profiles, pinned services, and metrics history are stored **strictly locally** on your Android device (encrypted using Android `EncryptedSharedPreferences` / AES-256-GCM and a local Room SQLite database).

## 2. Network Connections
- **Your Server:** The app connects **only** to the server IP/URL or SSH host that you explicitly configure.
- **GitHub Releases (GitHub APK flavor only):** The non-Play-Store GitHub release build optionally checks `api.github.com/repos/MGS1994/server-monitor-android/releases/latest` to notify you of newer open-source releases. The Google Play Store build does not include self-update checks.

## 3. Permissions
- `INTERNET`: Required to connect to your self-hosted server agent or SSH host.
- `POST_NOTIFICATIONS` *(optional)*: Used solely for local alerts when a container stops or host CPU/disk usage crosses thresholds.

## 4. Contact
For questions or issues, please open an issue at:  
https://github.com/MGS1994/server-monitor-android/issues
