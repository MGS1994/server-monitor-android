# Changelog

All notable changes to **Server Monitor** are documented here.

## [2.2.0] - 2026-11-30
### Added
- **Permanent Release Signing + `SHA256SUMS.txt`**: Signed with a dedicated release keystore (no longer debug-signed) with verifiable SHA-256 checksums attached to releases.
- **Automatic In-App Update Pop-Up**: Silently checks GitHub `releases/latest` on launch (every 12h in the `github` flavor) and pops up a **What's New** dialog with **Download & Install** and **Later**.
- **More Overview Bento Tiles**: Added **Containers** (`up / total`, connection mode, clickable `N updates` pill) and **Top Consumer** (highest CPU/RAM container) tiles.
- **Google Play Store Prep (`play` flavor + `PRIVACY_POLICY.md`)**: Dedicated `play` flavor stripping `REQUEST_INSTALL_PACKAGES` and GitHub self-update, plus a full Privacy Policy.
- **Widget Polish & Lock Screen (`keyguard`) Support**: Added `home_screen|keyguard` widget category and threshold color-coding on widget CPU/RAM/Disk metrics.

### Fixed
- **Saved Server Profile Editing**: Editing an existing profile's name, URL, fallback URL, or token now updates that profile in-place instead of creating duplicates or ignoring changes.

## [2.1.0] - 2026-11-29
### Added
- **Responsive Bento Home Screen Widget (`4×1`, `4×2` Default, `4×3`)**: Homelab Dark widget with live CPU + temp, RAM, Disk mini progress bars, Network RX/TX, running/updates pills, pinned services strip (`4×3`), and 1-tap Refresh (`↻`).
- **Smart LAN-to-Tailscale Auto-Failover**: Configure an optional Fallback URL per server profile (e.g. Tailscale `100.x.x.x:8085`) for seamless switching when leaving home Wi-Fi.
- **OOMKilled & Exit Code Badges**: Highlights containers killed by the Linux OOM killer (`OOM Killed`) or exiting with non-zero exit codes directly on service cards.
- **Lifecycle-Aware SSE**: Automatically pauses the `/api/events` SSE stream when the app goes to the background and resumes on foreground.
- **`HOST` Interface Binding & `docker` Group Pre-Flight**: Bind `server_agent.py` to a specific interface (`HOST=100.x.x.x` or `127.0.0.1`), and warn in `install.sh` if the user is not yet in the `docker` group.
- **Safer Agent Self-Update**: Saves `server_agent.py.bak` before atomic `os.replace` and exits cleanly under `systemd` (`Restart=always`).

## [2.0.0] - 2026-11-29
### Added
- **Homelab Dark Bento UI & 4-Tab Navigation**: Dedicated **Overview**, **Services**, **Docker**, and **Host** tabs, circular CPU/Memory arc gauges, and tabular numerals (`tnum`).
- **Compact Service Cards + 1-Tap Inline Action Pills**: Service monogram badges, 2-line telemetry, ★ Pin & `↑`/`↓` reorder, and slim `30dp` inline action pills.
- **Top-Bar Server Switcher Pill** & **Terminal / Live-Tail Log Upgrades**.
- **SSH Private Key Auth** (Ed25519 / RSA + passphrase) in Agentless SSH mode.
- **1-Tap Agent Self-Update (`POST /api/agent/self-update`)** & **Token-Safe `install.sh`**.

## [1.5.0] - 2026-11-29
- Pin / Favorite & Sort Filter for services, Docker Resources Manager (Images/Volumes/Networks + `docker rm`), Interactive Container Shell (`docker exec`), and Agentless SSH Mode.

## [1.4.0] - 2026-11-28
- Adaptive App Icon, Pinned-Tag Version Checking (with writable Compose tag bumping), and Configurable Refresh Interval (`2s`–`1m`).

## [1.3.0] - 2026-11-28
- Stop button (`docker stop`), Per-Service Network I/O, Combined Multi-Drive Disk Bar (tap to expand), System & CPU Info, Redesigned Host Tools, Pre-Update Backup & Restore, and In-App APK Self-Update.
