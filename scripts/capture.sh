#!/usr/bin/env bash
# Runs the game on a virtual screen and saves pictures. Needs xvfb-run.
#   scripts/capture.sh --scenario sandbox --seed 1 --frames 120 --screenshot captures/sandbox.png
#   scripts/capture.sh --list-scenarios
# Limited to 4 cores at low priority; set LODE_LIMIT= (empty) to lift that.
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
limit=${LODE_LIMIT-taskset -c 0-3 nice -n 19 ionice -c3}

(cd "$root" && $limit ./gradlew -q :desktop:installDist </dev/null)

mkdir -p "$root/captures"
app="$root/desktop/build/install/lode-and-ember/bin/lode-and-ember"
# WAYLAND_DISPLAY must go: with it set, GLFW ignores the virtual screen and opens on the real desktop.
exec $limit timeout "${LODE_TIMEOUT:-180}" env -u WAYLAND_DISPLAY XDG_SESSION_TYPE=x11 LIBGL_ALWAYS_SOFTWARE=1 \
    xvfb-run -a -s "-screen 0 1920x1080x24" "$app" "$@" </dev/null
