#!/usr/bin/env bash
# Everything that must pass before a merge: compile without warnings, all fast tests, and two real captures.
# Limited to 4 cores at low priority; set LODE_LIMIT= (empty) to lift that.
set -euo pipefail
cd "$(dirname "$0")/.."
limit=${LODE_LIMIT-taskset -c 0-3 nice -n 19 ionice -c3}

# A source file that git ignores compiles here and is missing in every other checkout.
hidden=$(git ls-files --others --ignored --exclude-standard -- 'core/src' 'client/src' 'desktop/src')
if [ -n "$hidden" ]; then
    echo "Source files hidden by .gitignore:" "$hidden" >&2
    exit 1
fi

$limit ./gradlew build </dev/null
scripts/capture.sh --scenario sandbox --frames 60 --screenshot captures/check-sandbox.png
scripts/capture.sh --scenario title --frames 5 --press 2:Down --screenshot captures/check-title.png
