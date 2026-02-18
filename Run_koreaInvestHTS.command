#!/bin/zsh
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
PROJECT_DIR="$SCRIPT_DIR"
BACKEND_DIR="$PROJECT_DIR/backend"
FRONTEND_DIR="$PROJECT_DIR/frontend"
JAVA21_HOME="/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home"
ENV_FILE="$PROJECT_DIR/infra/.env"
BACKEND_PORT="${BACKEND_PORT:-8081}"
FRONTEND_PORT="${FRONTEND_PORT:-5174}"

if [[ ! -d "$BACKEND_DIR" || ! -d "$FRONTEND_DIR" ]]; then
  echo "[ERROR] koreaInvestHTS project folders not found."
  echo "Expected: $PROJECT_DIR"
  read -k 1 "?Press any key to close..."
  exit 1
fi

if [[ ! -x "$BACKEND_DIR/gradlew" ]]; then
  echo "[ERROR] $BACKEND_DIR/gradlew is missing or not executable."
  read -k 1 "?Press any key to close..."
  exit 1
fi

if ! command -v node >/dev/null 2>&1; then
  echo "[ERROR] Node.js is not installed."
  read -k 1 "?Press any key to close..."
  exit 1
fi

if ! command -v npm >/dev/null 2>&1; then
  echo "[ERROR] npm is not installed."
  read -k 1 "?Press any key to close..."
  exit 1
fi

if [[ -d "/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home" ]]; then
  export JAVA_HOME="$JAVA21_HOME"
  export PATH="$JAVA_HOME/bin:$PATH"
fi

if [[ -f "$ENV_FILE" ]]; then
  set -a
  source "$ENV_FILE"
  set +a
fi

# Try to start local PostgreSQL service if installed via Homebrew.
DB_MODE="postgres"
DB_URL="jdbc:postgresql://localhost:5432/koreainvesthts"
DB_USER="koreainvesthts"
DB_PASSWORD="koreainvesthts"
PG_FORMULA=""
PSQL_BIN=""

if command -v brew >/dev/null 2>&1; then
  for f in postgresql@17 postgresql@16 postgresql@15 postgresql@14 postgresql; do
    if brew list --versions "$f" >/dev/null 2>&1; then
      PG_FORMULA="$f"
      break
    fi
  done

  if [[ -n "$PG_FORMULA" ]]; then
    if ! brew services list | awk '{print $1" "$2}' | grep -q "^${PG_FORMULA} started$"; then
      brew services start "$PG_FORMULA" >/dev/null 2>&1 || true
      sleep 2
    fi

    if command -v psql >/dev/null 2>&1; then
      PSQL_BIN="$(command -v psql)"
    else
      PSQL_CANDIDATE="$(brew --prefix "$PG_FORMULA")/bin/psql"
      if [[ -x "$PSQL_CANDIDATE" ]]; then
        PSQL_BIN="$PSQL_CANDIDATE"
      fi
    fi
  else
    echo "[WARN] PostgreSQL brew service not found."
    echo "       Falling back to embedded H2 mode."
    DB_MODE="h2"
  fi
else
  echo "[WARN] Homebrew not found. Falling back to embedded H2 mode."
  DB_MODE="h2"
fi

if [[ "$DB_MODE" == "postgres" && -n "$PSQL_BIN" ]]; then
  "$PSQL_BIN" -d postgres -tAc "SELECT 1 FROM pg_roles WHERE rolname='koreainvesthts'" | grep -q 1 \
    || "$PSQL_BIN" -d postgres -c "CREATE ROLE koreainvesthts LOGIN PASSWORD 'koreainvesthts';" >/dev/null 2>&1 || true

  "$PSQL_BIN" -d postgres -tAc "SELECT 1 FROM pg_database WHERE datname='koreainvesthts'" | grep -q 1 \
    || "$PSQL_BIN" -d postgres -c "CREATE DATABASE koreainvesthts OWNER koreainvesthts;" >/dev/null 2>&1 || true

  if ! PGPASSWORD="koreainvesthts" "$PSQL_BIN" -h localhost -U koreainvesthts -d koreainvesthts -c "SELECT 1;" >/dev/null 2>&1; then
    echo "[WARN] PostgreSQL exists but koreainvesthts connection failed. Falling back to embedded H2 mode."
    DB_MODE="h2"
  fi
fi

if [[ "$DB_MODE" == "h2" ]]; then
  mkdir -p "$PROJECT_DIR/.data"
  DB_URL="jdbc:h2:file:$PROJECT_DIR/.data/koreainvesthts;MODE=PostgreSQL;AUTO_SERVER=TRUE;DB_CLOSE_DELAY=-1"
  DB_USER="sa"
  DB_PASSWORD=""
  echo "[INFO] Backend datasource: embedded H2"
fi

# Build command strings for Terminal tabs.
BACKEND_CMD="cd \"$BACKEND_DIR\"; export JAVA_HOME=\"$JAVA21_HOME\"; export PATH=\"\$JAVA_HOME/bin:\$PATH\"; SERVER_PORT='$BACKEND_PORT' SPRING_DATASOURCE_URL='$DB_URL' SPRING_DATASOURCE_USERNAME='$DB_USER' SPRING_DATASOURCE_PASSWORD='$DB_PASSWORD' KIS_TRADING_ACCOUNT_NO='${KIS_TRADING_ACCOUNT_NO:-}' KIS_TRADING_ACCOUNT_PRODUCT_CODE='${KIS_TRADING_ACCOUNT_PRODUCT_CODE:-01}' KIS_TRADING_OVERSEAS_BALANCE_TARGETS='${KIS_TRADING_OVERSEAS_BALANCE_TARGETS:-NASD:USD,SEHK:HKD,SHAA:CNY,SZAA:CNY,TKSE:JPY,HASE:VND,VNSE:VND}' KIS_TRADING_HTS_ID='${KIS_TRADING_HTS_ID:-}' KIS_REALTIME_MARKET_POLL_MS='${KIS_REALTIME_MARKET_POLL_MS:-1200}' KIS_REALTIME_ORDER_POLL_MS='${KIS_REALTIME_ORDER_POLL_MS:-1800}' KIS_REALTIME_CONDITION_POLL_MS='${KIS_REALTIME_CONDITION_POLL_MS:-3500}' ./gradlew bootRun"
FRONTEND_CMD="cd \"$FRONTEND_DIR\"; if [ ! -d node_modules ]; then npm install; fi; VITE_API_BASE='http://localhost:$BACKEND_PORT' VITE_WS_BASE='ws://localhost:$BACKEND_PORT' npm run dev -- --host 0.0.0.0 --port $FRONTEND_PORT --strictPort"

osascript - "$BACKEND_CMD" "$FRONTEND_CMD" <<'APPLESCRIPT'
on run argv
  set backendCmd to item 1 of argv
  set frontendCmd to item 2 of argv
  tell application "Terminal"
    activate
    do script backendCmd
    delay 1
    do script frontendCmd
  end tell
end run
APPLESCRIPT

sleep 3
open "http://localhost:$FRONTEND_PORT" || true

echo "koreaInvestHTS launch command sent."
echo "Backend and frontend should now be running in Terminal windows."
echo "Frontend: http://localhost:$FRONTEND_PORT"
echo "Backend:  http://localhost:$BACKEND_PORT"
sleep 1
