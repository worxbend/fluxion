#!/usr/bin/env bash
# Lets the bot play whole contracts without a window and prints how each run went. Four run side by side.
# Usage: scripts/bench.sh FIRST_SEED SEEDS "CONTRACT TIER AID" ...     AID is health given back per second, 0 is honest.
# A condition can follow AID: "msn.haul 2 0 cond.broken_gates".
set -euo pipefail
cd "$(dirname "$0")/.."
limit=(taskset -c "${LODE_CORES:-0-3}" nice -n 19)
"${limit[@]}" ./gradlew -q --max-workers=2 :core:testClasses </dev/null
first=$1 seeds=$2
shift 2
# A copy, so that the code can be changed and built while the bot plays.
copy=$(mktemp -d)
trap 'rm -rf "$copy"' EXIT
cp -r core/build/classes/java/main "$copy/classes"
cp -r core/build/classes/java/test "$copy/test"
if [ -d core/build/resources/main ]; then cp -r core/build/resources/main "$copy/resources"; fi
cp=$copy/classes:$copy/resources:$copy/test
for job in "$@"; do
    read -r contract tier aid condition <<<"$job"
    for ((s = first; s < first + seeds; s++)); do
        printf '%s %s %s 1 %s %s\0' "$contract" "$tier" "$s" "$aid" "$condition"
    done
done | "${limit[@]}" xargs -0 -P 4 -I{} sh -c \
    'exec java -XX:+UseSerialGC -XX:TieredStopAtLevel=4 -Xmx600m -cp "$0" io.worxbend.lodeember.core.scenario.MinerBench $1' "$cp" {} | sort
