#!/usr/bin/env bash
set -euo pipefail

INSTALL_DIR="${INSTALL_DIR:-$HOME/server-monitor}"
PORT="${PORT:-8085}"
RAW_URL="https://raw.githubusercontent.com/MGS1994/server-monitor-android/main/server-agent/server_agent.py"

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

# Stop any previously running instance
pkill -f "$INSTALL_DIR/server_agent.py" 2>/dev/null || pkill -f "server_agent.py" 2>/dev/null || true

# Start in background
cd "$INSTALL_DIR"
nohup env PORT="$PORT" API_TOKEN="$API_TOKEN" python3 "$INSTALL_DIR/server_agent.py" > "$INSTALL_DIR/server_agent.log" 2>&1 &

# Add @reboot cron entry (avoid duplicates)
CRON_LINE="@reboot cd $INSTALL_DIR && PORT=$PORT API_TOKEN=$API_TOKEN /usr/bin/python3 $INSTALL_DIR/server_agent.py > $INSTALL_DIR/server_agent.log 2>&1"
(crontab -l 2>/dev/null | grep -v "server_agent.py" || true; echo "$CRON_LINE") | crontab -

LAN_IP="$(hostname -I 2>/dev/null | awk '{print $1}')"
echo ""
echo "✅ Server Monitor Agent is running!"
echo "   Install dir : $INSTALL_DIR"
echo "   Server URL  : http://${LAN_IP:-<YOUR_SERVER_IP>}:$PORT"
echo "   Bearer Token: $API_TOKEN"
echo ""
echo "If you use UFW firewall, allow port $PORT:"
echo "   sudo ufw allow $PORT/tcp"
