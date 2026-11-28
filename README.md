# Server Monitor (Android + Docker Agent)

A Material 3 Jetpack Compose Android app and zero-dependency Python Docker agent to monitor your Linux/Docker homelab server in real time and control containers from your phone.

## Features

- **Live Server Metrics (2s Auto-Refresh)**: CPU %, RAM, Disk, Network I/O, and rolling 60-second CPU/RAM sparkline charts.
- **Container Management**: Start, Pause, Restart, and Update containers (supports both **Docker Compose** and **CasaOS** Compose-labeled apps via `docker compose pull && docker compose up -d`).
- **1-Tap Update All**: Update all containers with available updates sequentially.
- **1-Tap Open Web UI**: Launch each service's web interface directly from the app (`jellyfin`, `sonarr`, `prowlarr`, `pihole`, `uptime-kuma`, `qbittorrent`, `nginx`).
- **Full Log Viewer**: Searchable container logs (up to 200 lines) with an **Errors & Warnings** filter.
- **Docker Cleanup**: View `docker system df` disk usage and prune unused images (`docker image prune -f`).
- **Host Processes & Tools**: View top CPU/RAM processes (`ps`), `df -h`, `free -h`, and `tailscale status`.
- **Saved Server Profiles**: Save multiple profiles (e.g. Home Wi-Fi LAN IP and Tailscale IP) and switch with 1 tap.
- **Health & Resource Alerts**: Android notifications when a container stops/errors/becomes unhealthy or CPU/Disk exceeds thresholds.
- **Android Home Screen Widget**: View server status, CPU/RAM, and running container count from your home screen.

---

## 1. Server Setup (`server_agent.py`)

`server_agent.py` uses only the Python 3 standard library and the `docker` CLI (no `pip install` needed).

1. Copy `server-agent/server_agent.py` to your Linux Docker host (for example, `~/server-monitor/server_agent.py`).
2. Start the agent (choose a strong `API_TOKEN`):
   ```bash
   PORT=8085 API_TOKEN=your-secret-token python3 server_agent.py
   ```
   *(If your user needs `sudo` for `docker`, run with `sudo PORT=8085 API_TOKEN=your-secret-token python3 server_agent.py`.)*
3. If you use `ufw`, allow port `8085`:
   ```bash
   sudo ufw allow 8085/tcp
   ```
4. *(Optional)* Auto-start on reboot with cron:
   ```bash
   (crontab -l 2>/dev/null; echo "@reboot cd /path/to/folder && PORT=8085 API_TOKEN=your-secret-token /usr/bin/python3 /path/to/folder/server_agent.py > server_agent.log 2>&1") | crontab -
   ```

---

## 2. Android App Installation

### Option A: Install Pre-built APK
1. Build or download `app-debug.apk` (see **Build from Source** below) and copy it to your Android phone.
2. Open it in your phone's **Files** app and allow **Install unknown apps** if prompted.

### Option B: Build from Source
Requirements: JDK 17 and Android SDK (API 35).

```bash
./gradlew testDebugUnitTest assembleDebug
```

The APK will be generated at:
`app/build/outputs/apk/debug/app-debug.apk`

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
| `GET` | `/api/services/{id}/logs?tail=200` | Fetch container logs |
| `GET` | `/api/host/processes` | Top 15 host processes by CPU |
| `GET` | `/api/host/tools` | `df -h`, `free -h`, and `tailscale status` |
| `POST` | `/api/services/{id}/start` | Start or unpause container |
| `POST` | `/api/services/{id}/pause` | Pause container |
| `POST` | `/api/services/{id}/restart` | Restart container |
| `POST` | `/api/services/{id}/update` | Pull & recreate Compose/CasaOS container |
| `POST` | `/api/docker/prune` | Run `docker image prune -f` |
