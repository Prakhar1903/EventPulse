#!/usr/bin/env bash
# EventPulse One-Click Dev Launcher (Backend + Android Emulator + App)

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
BACKEND_DIR="$ROOT_DIR/backend"
APK_PATH="$ROOT_DIR/android/app/build/outputs/apk/debug/app-debug.apk"
ICON_PATH="$SCRIPT_DIR/eventpulse-icon.svg"

STATE_DIR="/tmp/eventpulse"
mkdir -p "$STATE_DIR"
BACKEND_LOG="$STATE_DIR/backend.log"
EMULATOR_LOG="$STATE_DIR/emulator.log"
LAUNCHER_LOG="$STATE_DIR/launcher.log"
LOCK_FILE="$STATE_DIR/launcher.lock"

BACKEND_PORT="${PORT:-3000}"
BACKEND_HEALTH_URL="http://127.0.0.1:${BACKEND_PORT}/api/v1/health"
APP_COMPONENT="com.eventpulse.app/.ui.MainActivity"
APP_PACKAGE="com.eventpulse.app"

# Ensure GUI env vars are populated when triggered from desktop/dock shortcuts
export XDG_RUNTIME_DIR="${XDG_RUNTIME_DIR:-/run/user/$(id -u)}"
export DISPLAY="${DISPLAY:-:0}"
export WAYLAND_DISPLAY="${WAYLAND_DISPLAY:-wayland-0}"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export ANDROID_EMULATOR_WAIT_TIME_BEFORE_KILL=3

ADB_BIN="$ANDROID_HOME/platform-tools/adb"
EMULATOR_BIN="$ANDROID_HOME/emulator/emulator"

log_msg() {
    local line
    line="[$(date '+%Y-%m-%d %H:%M:%S')] $*"
    echo "$line"
    echo "$line" >> "$LAUNCHER_LOG" 2>/dev/null || true
}

# Resolve Node.js binary even in non-interactive GUI shells without .bashrc
resolve_node_bin() {
    if command -v node >/dev/null 2>&1; then
        command -v node
        return 0
    fi
    local nvm_node
    nvm_node="$(ls -d "$HOME"/.nvm/versions/node/*/bin/node 2>/dev/null | sort -V | tail -n1 || true)"
    if [ -n "$nvm_node" ] && [ -x "$nvm_node" ]; then
        echo "$nvm_node"
        return 0
    fi
    return 1
}

notify_user() {
    local title="$1"
    local body="$2"
    local urgency="${3:-normal}"
    log_msg "[$title] $body"
    if command -v notify-send >/dev/null 2>&1; then
        notify-send -u "$urgency" -i "$ICON_PATH" "$title" "$body" >/dev/null 2>&1 || true
    fi
}

backend_is_healthy() {
    curl -sf --max-time 2 "$BACKEND_HEALTH_URL" >/dev/null 2>&1
}

find_emulator_serial() {
    if [ ! -x "$ADB_BIN" ]; then
        return 0
    fi
    "$ADB_BIN" devices 2>/dev/null | awk '/^emulator-[0-9]+[[:space:]]+(device|offline)/ {print $1; exit}' || true
}

find_qemu_pids() {
    local avd_name="$1"
    ps -eo pid=,stat=,args= 2>/dev/null | awk -v avd="$avd_name" '
        $2 !~ /^Z/ && $3 ~ /(^|\/)qemu-system/ {
            for (i = 4; i <= NF; i++) {
                if ($i == "-avd" && $(i + 1) == avd) {
                    print $1
                    break
                }
            }
        }
    ' || true
}

find_backend_pids() {
    ps -eo pid=,stat=,args= 2>/dev/null | awk -v target="$BACKEND_DIR/src/index.js" '
        $2 !~ /^Z/ && $3 ~ /(^|\/)node$/ {
            for (i = 4; i <= NF; i++) {
                if ($i == target) {
                    print $1
                    break
                }
            }
        }
    ' || true
}

choose_avd() {
    if [ ! -x "$EMULATOR_BIN" ]; then
        return 1
    fi
    local avds
    avds="$("$EMULATOR_BIN" -list-avds 2>/dev/null || true)"
    if echo "$avds" | grep -qx "Pixel_7_Pro"; then
        echo "Pixel_7_Pro"
    else
        echo "$avds" | head -n1
    fi
}

cleanup_stale_qemu() {
    local avd_name="$1"
    local pids
    pids="$(find_qemu_pids "$avd_name")"
    if [ -z "$pids" ]; then
        return 0
    fi

    log_msg "Stopping stale/shutting-down QEMU process(es): $pids"
    echo "$pids" | xargs -r kill >/dev/null 2>&1 || true
    for _ in $(seq 1 10); do
        if [ -z "$(find_qemu_pids "$avd_name")" ]; then
            return 0
        fi
        sleep 0.5
    done

    pids="$(find_qemu_pids "$avd_name")"
    if [ -n "$pids" ]; then
        log_msg "Force-killing hung QEMU process(es): $pids"
        echo "$pids" | xargs -r kill -9 >/dev/null 2>&1 || true
        sleep 1
    fi
}

start_backend() {
    if backend_is_healthy; then
        log_msg "Backend already running on port ${BACKEND_PORT}."
        return 0
    fi

    local node_bin
    if ! node_bin="$(resolve_node_bin)"; then
        notify_user "EventPulse Error" "Node.js not found. Install Node >= 22 or check nvm." "critical"
        exit 1
    fi

    log_msg "Starting EventPulse backend on port ${BACKEND_PORT}..."
    (
        cd "$BACKEND_DIR"
        setsid -f "$node_bin" "$BACKEND_DIR/src/index.js" >>"$BACKEND_LOG" 2>&1 </dev/null 9>&-
    )

    for _ in $(seq 1 20); do
        if backend_is_healthy; then
            log_msg "Backend healthy at $BACKEND_HEALTH_URL"
            return 0
        fi
        sleep 0.5
    done

    notify_user "EventPulse Backend Failed" "Backend did not pass health check. Check $BACKEND_LOG" "critical"
    exit 1
}

start_emulator() {
    if [ ! -x "$EMULATOR_BIN" ] || [ ! -x "$ADB_BIN" ]; then
        notify_user "EventPulse Error" "Android SDK emulator or adb not found under $ANDROID_HOME" "critical"
        exit 1
    fi

    local avd_name
    avd_name="$(choose_avd)"
    if [ -z "$avd_name" ]; then
        notify_user "EventPulse Error" "No Android Virtual Device (AVD) found." "critical"
        exit 1
    fi

    "$ADB_BIN" start-server >/dev/null 2>&1 9>&- || true
    local existing_serial
    existing_serial="$(find_emulator_serial)"

    if [ -z "$existing_serial" ] && [ -n "$(find_qemu_pids "$avd_name")" ]; then
        # A QEMU process exists without adb: give it a brief moment in case it's mid-startup,
        # otherwise clean up a hung/shutting-down instance so launch succeeds cleanly.
        log_msg "Detected QEMU without adb; checking if attaching or stuck..."
        for _ in $(seq 1 8); do
            existing_serial="$(find_emulator_serial)"
            if [ -n "$existing_serial" ] || [ -z "$(find_qemu_pids "$avd_name")" ]; then
                break
            fi
            sleep 1
        done
        if [ -z "$existing_serial" ] && [ -n "$(find_qemu_pids "$avd_name")" ]; then
            cleanup_stale_qemu "$avd_name"
        fi
    fi

    if [ -z "$existing_serial" ] && [ -z "$(find_qemu_pids "$avd_name")" ]; then
        log_msg "Launching Android Emulator ($avd_name)..."
        notify_user "EventPulse Launching" "Backend is UP (:3000). Booting Android Emulator ($avd_name)..."
        setsid -f "$EMULATOR_BIN" -avd "$avd_name" -no-snapshot-save >>"$EMULATOR_LOG" 2>&1 </dev/null 9>&-
    else
        log_msg "Emulator ($avd_name) is already running ($existing_serial)."
    fi

    # Wait for adb serial to appear
    local serial=""
    for _ in $(seq 1 60); do
        serial="$(find_emulator_serial)"
        if [ -n "$serial" ]; then
            break
        fi
        sleep 1
    done

    if [ -z "$serial" ]; then
        notify_user "EventPulse Emulator Error" "Emulator did not attach to adb. Check $EMULATOR_LOG" "critical"
        exit 1
    fi

    log_msg "Waiting for $serial to finish booting..."
    timeout 30 "$ADB_BIN" -s "$serial" wait-for-device >/dev/null 2>&1 || true

    local booted="0"
    for _ in $(seq 1 120); do
        if [ -z "$(find_qemu_pids "$avd_name")" ] && [ -z "$(find_emulator_serial)" ]; then
            notify_user "EventPulse Emulator Exited" "Emulator closed unexpectedly before finishing boot. Check $EMULATOR_LOG" "critical"
            exit 1
        fi
        local boot_done boot_anim
        boot_done="$("$ADB_BIN" -s "$serial" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
        boot_anim="$("$ADB_BIN" -s "$serial" shell getprop init.svc.bootanim 2>/dev/null | tr -d '\r' || true)"
        if [ "$boot_done" = "1" ] && { [ "$boot_anim" = "stopped" ] || [ -z "$boot_anim" ]; }; then
            booted="1"
            break
        fi
        sleep 1
    done

    if [ "$booted" != "1" ]; then
        notify_user "EventPulse Timeout" "Emulator $serial timed out while booting." "critical"
        exit 1
    fi

    if [ -f "$APK_PATH" ]; then
        log_msg "Installing EventPulse debug APK..."
        "$ADB_BIN" -s "$serial" install -r "$APK_PATH" >>"$EMULATOR_LOG" 2>&1 || true
    fi

    log_msg "Opening EventPulse on $serial..."
    if ! "$ADB_BIN" -s "$serial" shell am start -W -n "$APP_COMPONENT" >/dev/null 2>&1; then
        sleep 2
        "$ADB_BIN" -s "$serial" shell am start -W -n "$APP_COMPONENT" >/dev/null 2>&1 || true
    fi
}

stop_all() {
    log_msg "Stopping EventPulse services..."
    local stopped_items=()

    local avd_name
    avd_name="$(choose_avd || true)"

    local serial
    serial="$(find_emulator_serial)"
    if [ -n "$serial" ]; then
        "$ADB_BIN" -s "$serial" emu kill >/dev/null 2>&1 || true
        for _ in $(seq 1 10); do
            [ -z "$(find_qemu_pids "${avd_name:-Pixel_7_Pro}")" ] && break
            sleep 0.5
        done
        cleanup_stale_qemu "${avd_name:-Pixel_7_Pro}"
        stopped_items+=("Emulator ($serial)")
    elif [ -n "$(find_qemu_pids "${avd_name:-Pixel_7_Pro}")" ]; then
        cleanup_stale_qemu "${avd_name:-Pixel_7_Pro}"
        stopped_items+=("Emulator")
    fi

    local backend_pids
    backend_pids="$(find_backend_pids)"
    if [ -n "$backend_pids" ] && echo "$backend_pids" | xargs -r kill >/dev/null 2>&1; then
        stopped_items+=("Backend (:${BACKEND_PORT})")
    fi

    if [ ${#stopped_items[@]} -eq 0 ]; then
        notify_user "EventPulse" "Neither Backend nor Emulator was running."
    else
        notify_user "EventPulse Stopped" "Stopped: ${stopped_items[*]}"
    fi
}

show_status() {
    if backend_is_healthy; then
        echo "Backend  : RUNNING ($BACKEND_HEALTH_URL)"
    else
        echo "Backend  : STOPPED"
    fi

    local serial
    serial="$(find_emulator_serial)"
    if [ -n "$serial" ]; then
        local boot_prop
        boot_prop="$("$ADB_BIN" -s "$serial" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
        echo "Emulator : RUNNING ($serial, boot_completed=${boot_prop:-0})"
    else
        echo "Emulator : STOPPED"
    fi
}

view_logs() {
    touch "$LAUNCHER_LOG" "$BACKEND_LOG" "$EMULATOR_LOG"
    if command -v gnome-terminal >/dev/null 2>&1; then
        gnome-terminal --title="EventPulse Logs" -- bash -c "tail -n 40 -f '$LAUNCHER_LOG' '$BACKEND_LOG' '$EMULATOR_LOG'" &
    elif command -v x-terminal-emulator >/dev/null 2>&1; then
        x-terminal-emulator -e "tail -n 40 -f '$LAUNCHER_LOG' '$BACKEND_LOG' '$EMULATOR_LOG'" &
    else
        tail -n 40 -f "$LAUNCHER_LOG" "$BACKEND_LOG" "$EMULATOR_LOG"
    fi
}

case "${1:-start}" in
    --stop|stop)
        stop_all
        ;;
    --status|status)
        show_status
        ;;
    --logs|logs)
        view_logs
        ;;
    --help|-h)
        echo "Usage: $0 [start|--stop|--status|--logs]"
        ;;
    start|--start)
        exec 9>"$LOCK_FILE"
        if ! flock -n 9; then
            notify_user "EventPulse" "Already starting up — please wait a moment."
            exit 0
        fi
        start_backend
        start_emulator
        notify_user "EventPulse Ready" "Backend (:${BACKEND_PORT}) & Emulator running with EventPulse open!"
        ;;
    *)
        echo "Unknown option: $1"
        exit 1
        ;;
esac
