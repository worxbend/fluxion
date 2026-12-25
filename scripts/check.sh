#!/usr/bin/env bash
# Everything that must pass before a merge: compile without warnings, all fast tests, and two real captures.
# Limited to 4 cores at low priority; set LODE_LIMIT= (empty) to lift that.
set -euo pipefail
cd "$(dirname "$0")/.."
limit=${LODE_LIMIT-taskset -c 0-3 nice -n 19 ionice -c3}

$limit ./gradlew build </dev/null
scripts/capture.sh --scenario sandbox --frames 60 --screenshot captures/check-sandbox.png
scripts/capture.sh --scenario title --frames 5 --press 2:Down --screenshot captures/check-title.png
