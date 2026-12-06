#!/usr/bin/env bash
# Arnés de prueba en un comando (C11).
#
# Hace, en orden, lo que se repitió a mano tres veces en la sesión del 2026-12-05: adb reverse, proxy
# que registra el cable, prefs con el device_id anónimo y la dirección del proxy, cupo limpio, y lanzar
# la app mostrando el cuerpo y la respuesta del cable.
#
# Uso:
#   tools/phone-run.sh                 # configura y sigue el cable (Ctrl-C para salir)
#   tools/phone-run.sh --no-tail       # configura, lanza y sale
#   tools/phone-run.sh --reset-quota   # además limpia el contador local de cupos
#   tools/phone-run.sh --fresh         # device_id nuevo (el servidor lo ve como otro teléfono)
#
# Requiere el backend en 127.0.0.1:8080 (docker compose up -d) y el teléfono con depuración USB.
set -euo pipefail

ADB="${ADB:-$HOME/Android/sdk/platform-tools/adb}"
PKG="${PKG:-com.bambua.app.debug}"
ACT="${ACT:-com.bambua.app.MainActivity}"
WIRE_PORT="${WIRE_PORT:-8081}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
LOG="${SALDITO_LOG:-/tmp/saldito-wire.log}"
RESP="${SALDITO_RESP:-/tmp/saldito-wire-resp.log}"

TAIL=1
RESET_QUOTA=0
FRESH=0
for arg in "$@"; do
  case "$arg" in
    --no-tail) TAIL=0 ;;
    --reset-quota) RESET_QUOTA=1 ;;
    --fresh) FRESH=1 ;;
    *) echo "opción desconocida: $arg" >&2; exit 2 ;;
  esac
done

say() { printf '\033[1m%s\033[0m\n' "$*"; }

"$ADB" get-state >/dev/null 2>&1 || { echo "sin teléfono: revisá 'adb devices'" >&2; exit 1; }
say "teléfono: $("$ADB" shell getprop ro.product.model | tr -d '\r')"

# 1. El puerto del proxy en el teléfono.
"$ADB" reverse "tcp:$WIRE_PORT" "tcp:$WIRE_PORT" >/dev/null

# 2. Proxy: se reutiliza el que este script arrancó; si no hay, se arranca uno nuevo.
if [ -f /tmp/saldito-proxy.pid ] && kill -0 "$(cat /tmp/saldito-proxy.pid)" 2>/dev/null; then
  say "proxy: reutilizo el de :$WIRE_PORT (pid $(cat /tmp/saldito-proxy.pid))"
else
  SALDITO_PORT="$WIRE_PORT" SALDITO_LOG="$LOG" SALDITO_RESP="$RESP" \
    nohup python3 "$ROOT/tools/saldito-proxy.py" >/tmp/saldito-proxy.out 2>&1 &
  echo $! >/tmp/saldito-proxy.pid
  for _ in $(seq 1 30); do
    curl -s -m 1 -o /dev/null "http://127.0.0.1:$WIRE_PORT/" 2>/dev/null && break
    sleep 0.2
  done
  curl -s -m 1 -o /dev/null "http://127.0.0.1:$WIRE_PORT/" 2>/dev/null \
    || { echo "el proxy no respondió; ver /tmp/saldito-proxy.out" >&2; exit 1; }
  say "proxy: :$WIRE_PORT → :8080 (pid $(cat /tmp/saldito-proxy.pid))"
fi

# 3. Identidad y dirección del servidor en las prefs del teléfono.
DEV=""
if [ "$FRESH" = 0 ]; then
  DEV=$("$ADB" shell run-as "$PKG" cat shared_prefs/bambua_saldito.xml 2>/dev/null \
    | sed -n 's/.*name="device_id">\([^<]*\).*/\1/p' | tr -d '\r' || true)
fi
[ -n "$DEV" ] || DEV="$(python3 -c 'import uuid; print(uuid.uuid4())')"

python3 - "$DEV" "$WIRE_PORT" >/tmp/saldito_prefs.xml <<'PY'
import sys, xml.sax.saxutils as x
device, port = sys.argv[1], sys.argv[2]
print('<?xml version="1.0" encoding="utf-8" standalone="yes" ?>')
print('<map>')
print(f'    <string name="device_id">{x.escape(device)}</string>')
print(f'    <string name="server_url">http://127.0.0.1:{port}</string>')
print('</map>')
PY

"$ADB" push /tmp/saldito_prefs.xml /data/local/tmp/bambua_saldito.xml >/dev/null
"$ADB" shell am force-stop "$PKG"
"$ADB" shell run-as "$PKG" mkdir -p shared_prefs
"$ADB" shell run-as "$PKG" cp /data/local/tmp/bambua_saldito.xml shared_prefs/bambua_saldito.xml
if [ "$RESET_QUOTA" = 1 ]; then
  "$ADB" shell run-as "$PKG" rm -f shared_prefs/bambua_saldito_plan.xml
  say "cupo local: limpio (el servidor sigue decidiendo el día)"
fi
say "device: $DEV"

# 4. Lanzar y esperar el proceso.
"$ADB" shell am start -n "$PKG/$ACT" >/dev/null
for _ in $(seq 1 40); do
  "$ADB" shell pidof "$PKG" >/dev/null 2>&1 && break
  sleep 0.25
done
say "app: $PKG en marcha"

: >"$LOG"; : >"$RESP"
say "cable: $LOG"
say "respuesta: $RESP"

if [ "$TAIL" = 1 ]; then
  say "escribí en la app; Ctrl-C para salir"
  trap 'exit 0' INT TERM
  tail -n +1 -F "$LOG" "$RESP"
fi
