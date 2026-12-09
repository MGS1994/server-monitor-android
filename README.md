# Server Monitor (Android + Docker Agent)

[![Release](https://img.shields.io/github/v/release/MGS1994/server-monitor-android)](https://github.com/MGS1994/server-monitor-android/releases/latest)
[![License](https://img.shields.io/github/license/MGS1994/server-monitor-android)](LICENSE)
![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-3DDC84)
![Python](https://img.shields.io/badge/Agent-Python%203.8%2B%20(Zero%20Deps)-3776AB)

A Material 3 Jetpack Compose Android app and zero-dependency Python Docker agent to monitor your Linux/Docker homelab server in real time and control containers from your phone.

## Download

Grab the latest pre-built Android APK (`server-monitor-v*.apk`) and `server_agent.py` from **[GitHub Releases](https://github.com/MGS1994/server-monitor-android/releases/latest)**.

## Privacy & Security

Read the full **[Privacy Policy](PRIVACY_POLICY.md)**. Before installing, here is exactly what **Server Monitor** does with your data:

- **Zero Telemetry or Tracking:** The app contains **no** analytics, ads, crash trackers, or developer-hosted servers.
- **100% Local Encrypted Storage:** Server URLs, bearer tokens, SSH passwords/private keys, profiles, and metrics history stay strictly on your phone (encrypted via Android `EncryptedSharedPreferences` AES-256-GCM and a local Room SQLite database).
- **Direct Connections Only:** The app communicates **only** with the server IP/URL or SSH host you configure (plus optional read-only checks to `api.github.com` in the GitHub APK build for new releases).
- **Verifiable Releases:** Official GitHub APKs are signed with a dedicated release keystore and ship with `SHA256SUMS.txt`.

## Requirements

- **Android:** Android 8.0+ (API 26+)
- **Linux Docker Host:** Python 3.8+, Docker CLI, and your user in the `docker` group (`sudo usermod -aG docker $USER`)
- **Why does `server_agent.py` run natively on the host?** Running directly on the host lets the agent read `/proc` CPU/RAM/network stats, mounted local/cloud drives, `tailscale status`, and `docker compose` files without extra container privileges (or you can skip the agent completely and use **Agentless SSH Mode**).

## Choose Your Connection Mode

| Feature | Server Agent (`server_agent.py`) | Agentless SSH |
| --- | :---: | :---: |
| Live Dashboard, CPU/RAM/Disk & Controls | Yes | Yes |
| Container Logs, Inspector, `docker exec` & Resources | Yes | Yes |
| Real-Time SSE Streaming | Yes | Polling (`2s`–`1m`) |
| `1h` / `24h` / `7d` SQLite History Charts | Yes | Live sparklines only |
| Pre-Update `/config` Backup & Restore | Yes | — |
| Pinned-Tag & `:latest` Update Detection | Yes | — |
| `READ_ONLY` / `DISABLE_EXEC` Guardrails | Yes | Host SSH user permissions |

## Screenshots

| Overview (Bento Gauges & Network) | Services (Hybrid Cards & Sort) | Docker Resources |
| :---: | :---: | :---: |
| <img src="docs/screenshots/dashboard.jpg" width="210" alt="Overview Dashboard" /> | <img src="docs/screenshots/services.jpg" width="210" alt="Services" /> | <img src="docs/screenshots/docker-resources.jpg" width="210" alt="Docker Resources" /> |

| Host Processes | SMART & Systemd | Connection, SSH & Updates |
| :---: | :---: | :---: |
| <img src="docs/screenshots/host-processes.jpg" width="210" alt="Host Processes" /> | <img src="docs/screenshots/host-tools.jpg" width="210" alt="Host System & Tools" /> | <img src="docs/screenshots/connection-settings.jpg" width="210" alt="Server Connection & Settings" /> |

## Features

- **iOS-Inspired Obsidian Bento UI & 4-Tab Floating Navigation**: Deep `#07090F` obsidian theme with frosted glass cards (`1dp` hairline borders), glowing Activity-ring CPU/Memory gauges, expandable multi-drive storage, a floating frosted pill bottom bar (**Overview**, **Services**, **Docker**, **Host**), and a 1-tap top-bar **Server Switcher** pill.
- **Real-Time Updates (SSE) & Configurable Refresh**: Streams live host metrics and container states over Server-Sent Events (`GET /api/events`), or poll at a configurable interval (`2s`, `5s`, `10s`, `30s`, `1m`) in **Settings → Refresh Interval**.
- **Agentless SSH Mode with Connection Pooling & TOFU Verification**: Connect directly to your Linux/Docker host over SSH (`host`, `user`, `port`, password or Ed25519/RSA private key + passphrase) without installing `server_agent.py`. Reuses a persistent pooled SSH session to avoid repeated handshake CPU spikes, verifies host keys via **Trust-On-First-Use (TOFU)** in `EncryptedSharedPreferences`, and caches metrics in Room for `1h`/`24h`/`7d` charts.
- **Background Health & OOM Alerts (`WorkManager`) + Mute & Test Mode**: Optional 15- or 30-minute background checks (including opt-in lightweight SSH checks) notify you on **High CPU (≥ 90%)**, **High RAM (≥ 90%)**, **Disk (≥ 85%)**, **OOM-kills (`ExitCode 137`)**, or **unhealthy/stopped** containers, with a **1h / 4h / 24h Mute** toggle and **Test Alert** button.
- **Incident Timeline & Root-Cause Capture**: Automatically saves an Incident Record in Room whenever an alert fires (timestamp, service, exit code/OOM flag, host CPU/RAM/Disk, and recent log lines) so you can inspect crashes even after auto-restart.
- **Safe Mode Previews, Biometric Lock & Backup Integrity Verification**: Automatically verifies `/config` backups with `tar -tzf` (`Verified • N entries`), and shows clear confirmation previews (with optional **Biometric / PIN lock**) before **Disk Cleanup** (including selectable backup files), **Cascade Restarts**, **Remove Container**, **Delete Image/Volume/Network**, and **Restore Backup**.
- **Whole-Stack Compose Actions & OOM Risk Warnings**: Start, Stop, Restart, or Update an entire Compose stack in 1 tap from its stack header, and spot containers exceeding `85%` of their memory limit with an **OOM RISK** badge before `ExitCode 137` strikes.
- **Wake-on-LAN (WoL), QR Onboarding & Profile Export/Import**: Wake sleeping servers from the offline card (`Wake (WoL)`) or via an always-on agent relay, scan `server_agent.py --qr` to auto-fill URL & token, and export/import profiles as JSON.
- **S.M.A.R.T. Drive Health, Systemd Services & 1-Tap Host Quick Actions**: Inspect physical drive health/temps (`smartctl`), manage host `systemd` units + `journalctl` logs, and run preset or custom host commands from the **Host** tab.
- **Live, 1h, 24h & 7d Metrics History**: `server_agent.py` records 60-second byte-delta RX/TX averages and host metrics in SQLite (`metrics_history.db`, 7-day retention) with SQL `AVG`/`MAX` bucket downsampling, and the Android app caches history in **Room** with **Live / 1h / 24h / 7d** sparkline charts.
- **Pin / Favorite & Sort Services**: Star/pin favorite containers (`jellyfin`, `sonarr`, etc.) to the top with `↑` / `↓` custom ordering, and sort by **Pinned**, **Name A–Z**, **Running**, **CPU ↓**, or **Memory ↓**.
- **Hybrid Service Cards & Expandable Action Dock**: Status-ring monograms, inline CPU bars, `UI ↗` glass pills, a 1-tap primary action icon (`Pause` / `Start` / `Update`), and a tap-to-expand dock (**Pause**, **Stop**, **Start**, **Restart**, **Update**) on every service card, plus **Remove Container (`docker rm`)** in the detail sheet:
  - Uses `docker compose pull && up -d` for writable Compose stacks (automatically bumping pinned tags when a newer version is available).
  - Automatically falls back to **Watchtower one-shot** (`containrrr/watchtower --run-once --cleanup`) for **CasaOS** apps and standalone containers.
- **Pinned-Tag, `:latest` & Major-Version Tag Detection**: Checks `:latest` digests, newer minor/patch tags, and major-version tag shifts (e.g. `uptime-kuma:latest` → `:2`) with a confirmed **Backup & Switch Tag** flow.
- **Versioned Pre-Update Backup, Restore & `compose.yaml` Safe Editor**: Keeps timestamped `/config` backups (default `BACKUP_RETENTION_COUNT=5`) with snapshot selection on restore, plus an in-app **`compose.yaml` Viewer & Safe Editor** (`docker compose config -q` validation + `.bak` backup before saving/applying).
- **Interactive Container Shell (`docker exec`) & Live Streaming Logs (`docker logs -f`)**: Run confirmed quick commands (`ls -la`, `ps aux`, `df -h`, `env`) with command history chips & Copy output, plus a dark terminal log viewer with live SSE streaming (`● Live`), search, **Errors & Warnings** filter, **Tail** auto-scroll, **Copy**, **Share**, and color-coded `ERROR`/`WARN` lines.
- **Per-Service Network I/O & Multi-Drive Disk Bar**: Live RX/TX Mbps speeds (`NetIO`) per container, and combined local physical storage on the main **Disk** row (excluding cloud/FUSE mounts from local %) that expands inline to show every drive.
- **System & CPU Info + Redesigned Host Tools**: Displays CPU model, core/thread count, architecture, and temperature, alongside Material 3 cards for **Memory & Swap**, **Mounted Drives**, **Tailscale** status/peers, and **Top Processes**.
- **Docker Resources Manager & Prune**: Inspect and delete individual unused **Images**, **Volumes**, and **Networks**, or prune all unused images (`docker image prune -a -f`).
- **In-App Self-Update Pop-Up & Adaptive App Icon**: Automatically checks GitHub Releases on launch (in the `github` build) and shows a **What's New** pop-up with 1-tap **Download & Install** — plus a Google Play-compliant `play` flavor (`PRIVACY_POLICY.md`).
- **1-Tap Agent Self-Update**: Detects outdated `server_agent.py` versions and lets you update the server agent in 1 tap (`POST /api/agent/self-update`) with ECDSA SHA-256 signature verification.
- **Security & Guardrails**: Fail-closed Bearer token auth (`hmac.compare_digest` + per-IP `429` rate limiting + 1-tap token rotation + startup guard), `systemd` service with `chmod 600` env file, `READ_ONLY=true` / `ALLOW_EXEC=false` (opt-in container shell) / `ALLOW_HOST_SHELL=false` flags, transactional Tar-Slip-safe backup restore, secret-redacted audit logs, OkHttp LAN/Tailscale-only cleartext enforcement, HTTPS self-signed **Trust-On-First-Use (TOFU)** cert pinning in `EncryptedSharedPreferences` (`AES256_GCM`), and TLS 1.2+ (`TLS_CERT` / `TLS_KEY` or `ENABLE_TLS=true`). Note: adding a user to the `docker` group grants root-equivalent privileges on the host.
- **Android Home Screen Widget**: View server status, CPU/RAM, and running container count from your home screen.

---

## 1. Server Setup (`server_agent.py`)

`server_agent.py` uses only the Python 3 standard library and the `docker` CLI (no `pip install` needed).

### Quick 1-Line Install (Recommended — `systemd` + token-safe updates)
Run this on your Linux Docker host — it downloads `server_agent.py`, generates a secure `API_TOKEN` in `/etc/server-monitor/agent.env` (`chmod 600`), sets up a `systemd` service (`Restart=always`), and preserves your existing token on re-runs:
```bash
curl -fsSL https://raw.githubusercontent.com/MGS1994/server-monitor-android/main/server-agent/install.sh | bash
```
*(Or inspect first: `curl -fsSLO https://raw.githubusercontent.com/MGS1994/server-monitor-android/main/server-agent/install.sh && less install.sh && bash install.sh`)*
*(Optional env flags: `HOST=127.0.0.1 PORT=8085 API_TOKEN=... READ_ONLY=true DISABLE_EXEC=true ENABLE_TLS=true` — `install.sh` auto-detects your Tailscale/LAN IP while manual runs default to `127.0.0.1`)*

### Manual Setup
1. Download or copy `server-agent/server_agent.py` to your Linux Docker host.
2. Start the agent:
   ```bash
   PORT=8085 API_TOKEN=your-secret-token python3 server_agent.py
   ```
   *(Optional TLS: add `TLS_CERT=/path/to/cert.pem TLS_KEY=/path/to/key.pem` to serve HTTPS.)*
3. If you use `ufw`, allow port `8085`:
   ```bash
   sudo ufw allow 8085/tcp
   ```

### Uninstall Agent
```bash
sudo systemctl disable --now server-monitor-agent 2>/dev/null || pkill -f server_agent.py || true
sudo rm -rf /etc/systemd/system/server-monitor-agent.service /etc/server-monitor ~/server-monitor
sudo systemctl daemon-reload 2>/dev/null || true
```

---

## 2. Android App Installation

### Option A: Install Pre-built APK (or use In-App Updater / Obtainium)
1. Download `server-monitor-v2.11.0.apk` (and optionally `SHA256SUMS.txt` to verify the checksum) from **[Releases](https://github.com/MGS1994/server-monitor-android/releases/latest)** onto your Android phone (or use **Settings → App Updates → Check for Update** in-app, or **Obtainium**).
2. Open it in your phone's **Files** app and allow **Install unknown apps** if prompted.
   - *Upgrading from `v2.1.0` or earlier:* Starting with `v2.2.0`, APKs are signed with a permanent release keystore instead of a debug key, so please **uninstall the older debug build once** before installing `v2.2.0` (all future updates from `v2.2.0+` will install in-place).
   - *Note on Google Play Protect:* Because GitHub APKs are sideloaded outside the Play Store, Android may still show *"Unrecognized developer"*. Tap **More details → Install anyway** (or build directly from source below).

### Option B: Build from Source
Requirements: JDK 17 and Android SDK (API 35).

```bash
./gradlew testDebugUnitTest assembleDebug
```

The APK will be generated at:
`app/build/outputs/apk/github/release/server-monitor-v<versionName>.apk`

---

## 3. Connecting the App

### Option A: Server Agent Mode (Recommended)
1. Open **Server Monitor** on your phone and tap the **Settings (gear)** icon in the top-right bar.
2. Keep **Server Agent** selected and enter your **Server IP or URL** (e.g. `http://192.168.1.100:8085` or your Tailscale IP `http://100.x.x.x:8085`).
3. Enter the **Bearer Token** matching your `API_TOKEN`.
4. *(Optional)* Enter a **Profile Name** (e.g. `Home Wi-Fi`) and tap **Save Profile**.
5. Tap **Connect**.

### Option B: Agentless SSH Mode (No Server Install Needed)
1. Open **Settings (gear)** and switch the top chip to **Agentless SSH**.
2. Enter your **SSH Host / IP**, **SSH User**, **Port** (default `22`), and either your **SSH Password** or paste an **Ed25519 / RSA Private Key** (with optional passphrase).
3. Tap **Connect**.

---

## Agent API Endpoints

| Method | Endpoint | Description |
| --- | --- | --- |
| `GET` | `/api/status` | Cached host metrics and container list |
| `GET` | `/api/events` | SSE real-time snapshot stream (`text/event-stream`) |
| `GET` | `/api/history?range=1h\|24h\|7d` | Historical host metrics from SQLite |
| `GET` | `/api/services/{id}/logs?tail=200` | Fetch container logs |
| `GET` | `/api/services/{id}/inspect` | Inspect container networks, mounts & masked env |
| `GET` | `/api/services/{id}/backup-info` | Estimate `/config` backup size, free disk space & archive verification |
| `GET` | `/api/services/{id}/backup-verify` | Verify `/config` backup archive integrity (`tar -tzf`) & entry count |
| `GET` | `/api/docker/resources` | List Docker images, volumes, and networks |
| `GET` | `/api/disk-cleanup/preview` | Inspect cleanable Docker, journal & backup items (in-use vs unused) |
| `GET` | `/api/host/processes` | Top 15 host processes by CPU |
| `GET` | `/api/host/tools` | `df -h`, memory/swap, and `tailscale status` |
| `GET` | `/api/host/smart` | S.M.A.R.T. drive health & temperatures (`smartctl`) |
| `GET` | `/api/systemd` | List configured host `systemd` units & states |
| `GET` | `/api/systemd/{unit}/logs` | Fetch `journalctl` logs for a `systemd` unit |
| `POST` | `/api/host/wake` | Send a Wake-on-LAN UDP magic packet on LAN |
| `POST` | `/api/host/quick-command` | Run a quick host command |
| `POST` | `/api/systemd/{unit}/{action}` | `start`, `stop`, or `restart` a host `systemd` unit |
| `POST` | `/api/stacks/{project}/{action}` | `start`, `stop`, `restart`, or `update` a Compose stack |
| `POST` | `/api/services/{id}/start` | Start or unpause container |
| `POST` | `/api/services/{id}/pause` | Pause container |
| `POST` | `/api/services/{id}/stop` | Stop container |
| `POST` | `/api/services/{id}/restart` | Restart container |
| `POST` | `/api/services/{id}/update?backup=true\|false` | Optional `/config` backup + update container |
| `POST` | `/api/services/{id}/restore` | Restore latest `/config` backup |
| `POST` | `/api/services/{id}/remove` | Remove container (`docker rm -f`) |
| `POST` | `/api/services/{id}/exec` | Run a shell command inside container (`docker exec`) |
| `POST` | `/api/agent/self-update` | Download latest `server_agent.py`, verify syntax & restart |
| `POST` | `/api/docker/prune` | Run `docker image prune -a -f` |
| `POST` | `/api/docker/check-updates` | Force-refresh container image update checks |
| `POST` | `/api/disk-cleanup/execute` | Execute selected disk cleanup & backup removal items |
| `POST` | `/api/docker/images/delete?id=...` | Delete an unused Docker image |
| `POST` | `/api/docker/volumes/delete?name=...` | Delete an unused Docker volume |
| `POST` | `/api/docker/networks/delete?id=...` | Delete an unused Docker network |
