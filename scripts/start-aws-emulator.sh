#!/usr/bin/env bash
set -euo pipefail
readonly runtime_dir="${XDG_RUNTIME_DIR:-/tmp}/digital-banking-aws-emulator"
bin="${AWS_EMULATOR_BIN:-$(command -v aws-emulator || true)}"
[[ -n "$bin" && -x "$bin" ]] || { echo 'Set AWS_EMULATOR_BIN to the verified official binary.' >&2; exit 2; }
[[ "${AWS_EMULATOR_PORT:-9297}" == 9297 ]] || { echo 'Only isolated port 9297 is allowed.' >&2; exit 3; }
mkdir -p "$runtime_dir"; chmod 700 "$runtime_dir"
pid_file="$runtime_dir/emulator.pid"
if [[ -r "$pid_file" ]]; then
  previous_pid="$(cat "$pid_file")"
  previous_cmd="$(tr '\0' ' ' <"/proc/$previous_pid/cmdline" 2>/dev/null || true)"
  if [[ "$previous_pid" =~ ^[0-9]+$ && "$previous_cmd" == *aws-emulator* ]] && kill -0 "$previous_pid" 2>/dev/null; then
    echo 'A project emulator process is already running.' >&2; exit 4
  fi
fi
if command -v ss >/dev/null && ss -ltn '( sport = :9297 )' | tail -n +2 | grep -q .; then echo 'Port 9297 is occupied; refusing to attach to an unknown process.' >&2; exit 5; fi
if ! command -v setsid >/dev/null; then echo 'setsid is required to detach the emulator safely.' >&2; exit 5; fi
setsid env EMULATOR_TELEMETRY=off "$bin" --telemetry off --auth on --bind 127.0.0.1 --port 9297 >"$runtime_dir/emulator.log" 2>&1 </dev/null &
pid=$!; printf '%s\n' "$pid" >"$pid_file"
for _ in $(seq 1 30); do
  if [[ -r "$HOME/.aws/emulator/9297/ca.pem" ]] && curl --fail --silent --cacert "$HOME/.aws/emulator/9297/ca.pem" https://127.0.0.1:9297/__admin/health >/dev/null; then echo "AWS Emulator running on loopback:9297 (PID $pid); telemetry off."; exit 0; fi
  if ! kill -0 "$pid" 2>/dev/null; then cat "$runtime_dir/emulator.log" >&2; exit 6; fi
  sleep 1
done
echo 'AWS Emulator did not become healthy within 30 seconds.' >&2; exit 7
