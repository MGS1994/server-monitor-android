# Server Monitor (Android + Docker Agent)

A Material 3 Jetpack Compose Android app and zero-dependency Python Docker agent to monitor your Linux/Docker homelab server in real time and control containers from your phone.

## Download

Grab the latest pre-built Android APK (`server-monitor-v*.apk`) and `server_agent.py` from **[GitHub Releases](https://github.com/MGS1994/server-monitor-android/releases/latest)**.

## Screenshots

| Dashboard & History | Services & Widgets | Container Details | Host Processes & Tools |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/dashboard.jpg" width="210" alt="Dashboard" /> | <img src="docs/screenshots/services.jpg" width="210" alt="Services" /> | <img src="docs/screenshots/service-detail.jpg" width="210" alt="Container Details" /> | <img src="docs/screenshots/host-processes.jpg" width="210" alt="Host Processes" /> |

## Features

- **Real-Time Updates (SSE) & Configurable Refresh**: Streams live host metrics and container states over Server-Sent Events (`GET /api/events`), or poll at a configurable interval (`2s`, `5s`, `10s`, `30s`, `1m`) in **Settings → Refresh Interval**.
- **Agentless SSH Mode**: Connect directly to your Linux/Docker host over SSH (`host`, `user`, `port`, `password`) without installing `server_agent.py`.
- **Live, 1h, 24h & 7d Metrics History**: `server_agent.py` records 1 sample/minute in SQLite (`metrics_history.db`, 7-day retention) and the Android app caches history in **Room** with **Live / 1h / 24h / 7d** sparkline charts.
- **Pin / Favorite & Sort Services**: Star/pin favorite containers (`jellyfin`, `sonarr`, etc.) to the top with `↑` / `↓` custom ordering, and sort by **Pinned**, **Name A–Z**, **Running**, **CPU ↓**, or **Memory ↓**.
- **Container Management**: Start, Pause, **Stop** (`docker stop`), Restart, **Remove** (`docker rm`), and Update containers:
  - Uses `docker compose pull && up -d` for writable Compose stacks (automatically bumping pinned tags when a newer version is available).
  - Automatically falls back to **Watchtower one-shot** (`containrrr/watchtower --run-once --cleanup`) for **CasaOS** apps and standalone containers.
- **Pinned-Tag & `:latest` Update Detection**: Checks both `:latest` manifest digests and newer stable Docker Hub tags for pinned images.
- **On-Demand Pre-Update Backup & Restore**: Checks `/config` size and free disk space before updating, with **Backup & Update**, **Update Only**, and **Restore Backup** in the Service Detail sheet.
- **Interactive Container Shell (`docker exec`)**: Run quick commands (`ls -la`, `ps aux`, `df -h`, `env`) or custom shell commands inside any running container.
- **Per-Service Network I/O**: Live RX/TX Mbps speeds and total transferred (`NetIO`) on service cards and details.
- **Combined Multi-Drive Disk Bar (Tap to Expand)**: Shows combined local physical storage on the main **Disk** row (excluding FUSE/cloud mounts from local %) and expands inline on tap to show every mounted drive individually.
- **System & CPU Info + Redesigned Host Tools**: Displays CPU model, core/thread count, architecture, and temperature, alongside Material 3 cards for **Memory & Swap**, **Mounted Drives**, **Tailscale** status/peers, and **Top Processes**.
- **Docker Resources Manager & Prune**: Inspect and delete individual unused **Images**, **Volumes**, and **Networks**, or prune all unused images (`docker image prune -a -f`).
- **In-App Self-Update & Adaptive App Icon**: Check GitHub Releases from **Settings → App Updates** to download and install new APKs in-place.
- **1-Tap Update All & Open Web UI**: Update all containers sequentially, or launch each service's web UI (`jellyfin`, `sonarr`, `prowlarr`, `pihole`, `uptime-kuma`, `qbittorrent`, `nginx`).
- **Full Log Viewer & Container Inspector**: Searchable container logs (up to 200 lines) with an **Errors & Warnings** filter, plus **Networks**, **Mounts**, and masked **Environment** inspection (`GET /api/services/{id}/inspect`).
- **Security**: `EncryptedSharedPreferences` (`AES256_GCM`) for saved tokens/SSH credentials/profiles, container ID validation in `server_agent.py`, and optional HTTPS/TLS (`TLS_CERT` / `TLS_KEY`).
- **Android Home Screen Widget**: View server status, CPU/RAM, and running container count from your home screen.

---

## 1. Server Setup (`server_agent.py`)

`server_agent.py` uses only the Python 3 standard library and the `docker` CLI (no `pip install` needed).

### Quick 1-Line Install (Recommended)
Run this on your Linux Docker host — it downloads `server_agent.py`, generates a secure `API_TOKEN`, starts the agent, and sets up auto-start on reboot:
```bash
curl -fsSL https://raw.githubusercontent.com/MGS1994/server-monitor-android/main/server-agent/install.sh | bash
```
*(To choose your own token or port: `curl -fsSL https://raw.githubusercontent.com/MGS1994/server-monitor-android/main/server-agent/install.sh | API_TOKEN=your-secret-token PORT=8085 bash`)*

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
1. Download `server-monitor-v1.5.0.apk` from **[Releases](https://github.com/MGS1994/server-monitor-android/releases/latest)** onto your Android phone (or use **Settings → App Updates → Check for Update** in-app, or **Obtainium**).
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
| `POST` | `/api/docker/prune` | Run `docker image prune -a -f` |
| `POST` | `/api/docker/images/delete?id=...` | Delete an unused Docker image |
| `POST` | `/api/docker/volumes/delete?name=...` | Delete an unused Docker volume |
| `POST` | `/api/docker/networks/delete?id=...` | Delete an unused Docker network |
