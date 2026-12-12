#!/usr/bin/env bash
set -euo pipefail
readonly runtime_dir="${XDG_RUNTIME_DIR:-/tmp}/digital-banking-aws-emulator"
pid_file="$runtime_dir/emulator.pid"
[[ -r "$pid_file" ]] || { echo 'No project emulator PID file found.'; exit 0; }
pid="$(cat "$pid_file")"
[[ "$pid" =~ ^[0-9]+$ ]] || { echo 'Invalid PID; refusing to stop an unknown process.' >&2; exit 2; }
initial_state="$(ps -o stat= -p "$pid" 2>/dev/null | tr -d ' ' || true)"
if [[ -z "$initial_state" || "$initial_state" == Z* ]]; then : >"$pid_file"; echo "Project emulator PID $pid is already stopped."; exit 0; fi
cmdline="$(tr '\0' ' ' <"/proc/$pid/cmdline" 2>/dev/null || true)"
[[ "$cmdline" == *aws-emulator* ]] || { echo 'PID is not an AWS Emulator process; refusing.' >&2; exit 3; }
kill -TERM "$pid"
for _ in $(seq 1 20); do
  process_state="$(ps -o stat= -p "$pid" 2>/dev/null | tr -d ' ' || true)"
  if [[ -z "$process_state" || "$process_state" == Z* ]]; then : >"$pid_file"; echo "Stopped project emulator PID $pid."; exit 0; fi
  sleep 1
done
echo 'Emulator did not stop after SIGTERM.' >&2; exit 4
