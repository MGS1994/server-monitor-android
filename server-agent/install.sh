#!/usr/bin/env bash
set -euo pipefail

INSTALL_DIR="${INSTALL_DIR:-$HOME/server-monitor}"
RAW_URL="https://raw.githubusercontent.com/MGS1994/server-monitor-android/main/server-agent/server_agent.py"
SERVICE_NAME="server-monitor-agent"
ENV_DIR="/etc/server-monitor"
ENV_FILE="$ENV_DIR/agent.env"
UNIT_FILE="/etc/systemd/system/${SERVICE_NAME}.service"

SUDO=""
if [ "$(id -u)" -ne 0 ] && command -v sudo >/dev/null 2>&1; then
  SUDO="sudo"
fi

# Preserve existing env settings when updating an existing installation
if $SUDO test -f "$ENV_FILE" 2>/dev/null; then
  if [ -z "${HOST:-}" ]; then
    HOST="$($SUDO grep -E '^HOST=' "$ENV_FILE" 2>/dev/null | head -n1 | cut -d= -f2- || true)"
  fi
  if [ -z "${PORT:-}" ]; then
    PORT="$($SUDO grep -E '^PORT=' "$ENV_FILE" 2>/dev/null | head -n1 | cut -d= -f2- || true)"
  fi
  if [ -z "${API_TOKEN:-}" ]; then
    API_TOKEN="$($SUDO grep -E '^API_TOKEN=' "$ENV_FILE" 2>/dev/null | head -n1 | cut -d= -f2- || true)"
  fi
  if [ -z "${READ_ONLY:-}" ]; then
    READ_ONLY="$($SUDO grep -E '^READ_ONLY=' "$ENV_FILE" 2>/dev/null | head -n1 | cut -d= -f2- || true)"
  fi
  if [ -z "${DISABLE_EXEC:-}" ]; then
    DISABLE_EXEC="$($SUDO grep -E '^DISABLE_EXEC=' "$ENV_FILE" 2>/dev/null | head -n1 | cut -d= -f2- || true)"
  fi
fi

HOST="${HOST:-0.0.0.0}"
PORT="${PORT:-8085}"
READ_ONLY="${READ_ONLY:-false}"
DISABLE_EXEC="${DISABLE_EXEC:-false}"

if [ -z "${API_TOKEN:-}" ]; then
  if command -v openssl >/dev/null 2>&1; then
    API_TOKEN="$(openssl rand -hex 16)"
  else
    API_TOKEN="$(python3 -c 'import secrets; print(secrets.token_hex(16))')"
  fi
fi

mkdir -p "$INSTALL_DIR"
curl -fsSL "$RAW_URL" -o "$INSTALL_DIR/server_agent.py"
chmod +x "$INSTALL_DIR/server_agent.py"

# Stop any previously running manual/nohup instance
pkill -f "$INSTALL_DIR/server_agent.py" 2>/dev/null || pkill -f "[s]erver_agent.py" 2>/dev/null || true

USED_SYSTEMD=false
if command -v systemctl >/dev/null 2>&1 && [ -d /run/systemd/system ]; then
  SUDO=""
  if [ "$(id -u)" -ne 0 ] && command -v sudo >/dev/null 2>&1; then
    SUDO="sudo"
  fi
  if [ "$(id -u)" -eq 0 ] || [ -n "$SUDO" ]; then
    $SUDO mkdir -p "$ENV_DIR"
    $SUDO tee "$ENV_FILE" >/dev/null <<EOF
HOST=$HOST
PORT=$PORT
API_TOKEN=$API_TOKEN
READ_ONLY=$READ_ONLY
DISABLE_EXEC=$DISABLE_EXEC
EOF
    $SUDO chmod 600 "$ENV_FILE"

    RUN_USER="$(id -un)"
    $SUDO tee "$UNIT_FILE" >/dev/null <<EOF
[Unit]
Description=Server Monitor Docker Agent
After=network-online.target docker.service
Wants=network-online.target

[Service]
Type=simple
User=$RUN_USER
WorkingDirectory=$INSTALL_DIR
EnvironmentFile=$ENV_FILE
ExecStart=/usr/bin/python3 $INSTALL_DIR/server_agent.py
Restart=always
RestartSec=5
StandardOutput=append:$INSTALL_DIR/server_agent.log
StandardError=append:$INSTALL_DIR/server_agent.log

[Install]
WantedBy=multi-user.target
EOF
    $SUDO systemctl daemon-reload
    $SUDO systemctl enable --now "$SERVICE_NAME"
    $SUDO systemctl restart "$SERVICE_NAME"
    USED_SYSTEMD=true
  fi
fi

if [ "$USED_SYSTEMD" = false ]; then
  cd "$INSTALL_DIR"
  nohup env HOST="$HOST" PORT="$PORT" API_TOKEN="$API_TOKEN" READ_ONLY="$READ_ONLY" DISABLE_EXEC="$DISABLE_EXEC" \
    python3 "$INSTALL_DIR/server_agent.py" > "$INSTALL_DIR/server_agent.log" 2>&1 &

  CRON_LINE="@reboot cd $INSTALL_DIR && HOST=$HOST PORT=$PORT API_TOKEN=$API_TOKEN READ_ONLY=$READ_ONLY DISABLE_EXEC=$DISABLE_EXEC /usr/bin/python3 $INSTALL_DIR/server_agent.py > $INSTALL_DIR/server_agent.log 2>&1"
  (crontab -l 2>/dev/null | grep -v "server_agent.py" || true; echo "$CRON_LINE") | crontab -
fi

if [ "$(id -u)" -ne 0 ] && ! id -nG "$(id -un)" | grep -qw docker; then
  echo ""
  echo "⚠️  User '$(id -un)' is not in the 'docker' group yet."
  echo "   Run: sudo usermod -aG docker $(id -un) && newgrp docker"
fi

LAN_IP="$(hostname -I 2>/dev/null | awk '{print $1}')"
echo ""
echo "✅ Server Monitor Agent is running!"
if [ "$USED_SYSTEMD" = true ]; then
  echo "   Mode        : systemd ($SERVICE_NAME, env: $ENV_FILE)"
else
  echo "   Mode        : nohup + @reboot cron fallback"
fi
echo "   Install dir : $INSTALL_DIR"
echo "   Server URL  : http://${LAN_IP:-<YOUR_SERVER_IP>}:$PORT"
echo "   Bearer Token: $API_TOKEN"
echo ""
echo "If you use UFW firewall, allow port $PORT:"
echo "   sudo ufw allow $PORT/tcp"
