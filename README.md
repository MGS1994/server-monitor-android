# Server Monitor (Android + Docker Agent)

A Material 3 Jetpack Compose Android app and zero-dependency Python Docker agent to monitor your Linux/Docker homelab server in real time and control containers from your phone.

## Download

Grab the latest pre-built Android APK (`server-monitor-v*.apk`) and `server_agent.py` from **[GitHub Releases](https://github.com/MGS1994/server-monitor-android/releases/latest)**.

## Screenshots

| Overview (Bento Gauges) | Services (Pin, Sort & 1-Tap Pills) | Docker Resources |
| :---: | :---: | :---: |
| <img src="docs/screenshots/dashboard.jpg" width="210" alt="Overview Dashboard" /> | <img src="docs/screenshots/services.jpg" width="210" alt="Services" /> | <img src="docs/screenshots/docker-resources.jpg" width="210" alt="Docker Resources" /> |

| Host Processes | System, Drives & Tailscale | Connection, SSH & Updates |
| :---: | :---: | :---: |
| <img src="docs/screenshots/host-processes.jpg" width="210" alt="Host Processes" /> | <img src="docs/screenshots/host-tools.jpg" width="210" alt="Host System & Tools" /> | <img src="docs/screenshots/connection-settings.jpg" width="210" alt="Server Connection & Settings" /> |

## Features

- **Homelab Dark Bento UI & 4-Tab Navigation**: OLED-friendly Midnight Slate theme with tabular numerals (`tnum`), circular CPU/Memory arc gauges, expandable multi-drive storage, and dedicated **Overview**, **Services**, **Docker**, and **Host** tabs, plus a 1-tap top-bar **Server Switcher** pill.
- **Real-Time Updates (SSE) & Configurable Refresh**: Streams live host metrics and container states over Server-Sent Events (`GET /api/events`), or poll at a configurable interval (`2s`, `5s`, `10s`, `30s`, `1m`) in **Settings → Refresh Interval**.
- **Agentless SSH Mode (Password + Private Key)**: Connect directly to your Linux/Docker host over SSH (`host`, `user`, `port`, password or Ed25519/RSA private key + passphrase) without installing `server_agent.py`.
- **Live, 1h, 24h & 7d Metrics History**: `server_agent.py` records 1 sample/minute in SQLite (`metrics_history.db`, 7-day retention) and the Android app caches history in **Room** with **Live / 1h / 24h / 7d** sparkline charts.
- **Pin / Favorite & Sort Services**: Star/pin favorite containers (`jellyfin`, `sonarr`, etc.) to the top with `↑` / `↓` custom ordering, and sort by **Pinned**, **Name A–Z**, **Running**, **CPU ↓**, or **Memory ↓**.
- **1-Tap Inline Service Controls**: Compact `30dp` action pills (**Pause**, **Stop**, **Start**, **Restart**, **Update**) right on every service card, plus **Remove Container (`docker rm`)** in the detail sheet:
  - Uses `docker compose pull && up -d` for writable Compose stacks (automatically bumping pinned tags when a newer version is available).
  - Automatically falls back to **Watchtower one-shot** (`containrrr/watchtower --run-once --cleanup`) for **CasaOS** apps and standalone containers.
- **Pinned-Tag & `:latest` Update Detection**: Checks both `:latest` manifest digests and newer stable Docker Hub tags for pinned images.
- **On-Demand Pre-Update Backup & Restore**: Checks `/config` size and free disk space before updating, with **Backup & Update**, **Update Only**, and confirmed **Restore Backup** in the Service Detail sheet.
- **Interactive Container Shell (`docker exec`) & Terminal Logs**: Run quick commands (`ls -la`, `ps aux`, `df -h`, `env`) with command history chips & Copy output, plus a dark terminal log viewer with **Tail** auto-scroll, Copy, and color-coded `ERROR`/`WARN` lines.
- **Per-Service Network I/O & Multi-Drive Disk Bar**: Live RX/TX Mbps speeds (`NetIO`) per container, and combined local physical storage on the main **Disk** row (excluding cloud/FUSE mounts from local %) that expands inline to show every drive.
- **System & CPU Info + Redesigned Host Tools**: Displays CPU model, core/thread count, architecture, and temperature, alongside Material 3 cards for **Memory & Swap**, **Mounted Drives**, **Tailscale** status/peers, and **Top Processes**.
- **Docker Resources Manager & Prune**: Inspect and delete individual unused **Images**, **Volumes**, and **Networks**, or prune all unused images (`docker image prune -a -f`).
- **1-Tap Agent Self-Update & In-App APK Updates**: Detects outdated `server_agent.py` versions and lets you update the server agent in 1 tap (`POST /api/agent/self-update`) or check GitHub Releases for new APKs in-place.
- **Security & Guardrails**: `systemd` service with `chmod 600` env file, `READ_ONLY=true` / `DISABLE_EXEC=true` flags, client-IP audit logging, `EncryptedSharedPreferences` (`AES256_GCM`), and optional HTTPS/TLS (`TLS_CERT` / `TLS_KEY`).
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
*(Optional env flags: `API_TOKEN=... PORT=8085 READ_ONLY=true DISABLE_EXEC=true`)*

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

---

## 2. Android App Installation

### Option A: Install Pre-built APK (or use In-App Updater / Obtainium)
1. Download `server-monitor-v2.0.0.apk` from **[Releases](https://github.com/MGS1994/server-monitor-android/releases/latest)** onto your Android phone (or use **Settings → App Updates → Check for Update** in-app, or **Obtainium**).
2. Open it in your phone's **Files** app and allow **Install unknown apps** if prompted.

### Option B: Build from Source
Requirements: JDK 17 and Android SDK (API 35).

```bash
./gradlew testDebugUnitTest assembleDebug
```

The APK will be generated at:
`app/build/outputs/apk/debug/server-monitor-v<versionName>.apk`

---

## 3. Connecting the App

1. Open **Server Monitor** on your phone and tap the **Settings (gear)** icon in the top-right bar.
2. Enter your **Server IP or URL** (e.g. `http://192.168.1.100:8085` or your Tailscale IP `http://100.x.x.x:8085`).
3. Enter the **Bearer Token** matching your `API_TOKEN`.
4. *(Optional)* Enter a **Profile Name** (e.g. `Home Wi-Fi`) and tap **Save Profile**.
5. Tap **Connect**.

---

## Agent API Endpoints

| Method | Endpoint | Description |
| --- | --- | --- |
| `GET` | `/api/status` | Cached host metrics and container list |
| `GET` | `/api/events` | SSE real-time snapshot stream (`text/event-stream`) |
| `GET` | `/api/history?range=1h\|24h\|7d` | Historical host metrics from SQLite |
| `GET` | `/api/services/{id}/logs?tail=200` | Fetch container logs |
| `GET` | `/api/services/{id}/inspect` | Inspect container networks, mounts & masked env |
| `GET` | `/api/services/{id}/backup-info` | Estimate `/config` backup size & free disk space |
| `GET` | `/api/docker/resources` | List Docker images, volumes, and networks |
| `GET` | `/api/host/processes` | Top 15 host processes by CPU |
| `GET` | `/api/host/tools` | `df -h`, memory/swap, and `tailscale status` |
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
| `POST` | `/api/docker/images/delete?id=...` | Delete an unused Docker image |
| `POST` | `/api/docker/volumes/delete?name=...` | Delete an unused Docker volume |
| `POST` | `/api/docker/networks/delete?id=...` | Delete an unused Docker network |
