#!/usr/bin/env bash
# Releases what is on main. The whole cycle is described in docs/releasing.md.
#   scripts/release.sh 0.2.0            write the version and date, push to main, wait for CI, push the tag v0.2.0
#   scripts/release.sh --notes 0.2.0    print that version's part of CHANGELOG.md
# The tag starts .github/workflows/release.yml, which publishes. Run again after a failed CI: it picks up where it was.
# Needs git, and gh signed in with the right to push to main.
set -euo pipefail
cd "$(dirname "$0")/.."

die() { echo "$*" >&2; exit 1; }

# notes HEADING: the text below "## HEADING" or "## HEADING (date)", without blank lines around it. Wrapped lines are
# joined, because a release page would show every line end.
notes() {
    awk -v want="$1" '
        /^## / { on = ($2 == want); next }
        !on { next }
        !NF { text = text "\n\n"; next }
        /^[-#|]/ { text = text "\n" $0; next }
        { sub(/^ +/, ""); text = text (text ~ /(^|\n)$/ ? "" : " ") $0 }
        END { gsub(/\n\n\n+/, "\n\n", text); gsub(/^\n+|\n+$/, "", text); if (text == "") exit 1; print text }' CHANGELOG.md
}

if [ "${1:-}" = --notes ]; then
    notes "${2:?Which version?}" || die "CHANGELOG.md says nothing about $2"
    exit
fi

version=${1:-}
number='(0|[1-9][0-9]*)'
[[ $version =~ ^$number\.$number\.$number(-(alpha|beta|rc)\.$number)?$ ]] ||
    die "Usage: scripts/release.sh 1.2.3 (or 1.2.3-rc.1 for a trial version)"
tag=v$version

[ -z "$(git status --porcelain)" ] || die "There are uncommitted changes"
git fetch --quiet origin main
[ -z "$(git ls-remote --tags origin "refs/tags/$tag")" ] || die "$tag exists already; choose a new number"
[ "$(git rev-parse HEAD)" = "$(git rev-parse origin/main)" ] || die "Not at the newest commit of main on GitHub"

if ! notes "$version" >/dev/null; then
    notes Unreleased >/dev/null || die "Nothing is written under Unreleased in CHANGELOG.md"
    sed -i "s/^## Unreleased\$/## Unreleased\n\n## $version ($(date -u +%F))/" CHANGELOG.md
    sed -i "s/^\( *version = \)\".*\"\$/\1\"$version\"/" build.gradle.kts
    grep -qF "version = \"$version\"" build.gradle.kts || die "Could not write the version into build.gradle.kts"
    git commit --quiet -m "release: $version" -- CHANGELOG.md build.gradle.kts
    git push --quiet origin HEAD:refs/heads/main
fi
grep -qF "version = \"$version\"" build.gradle.kts || die "build.gradle.kts names another version"
commit=$(git rev-parse HEAD)

echo "Waiting for CI on ${commit:0:7}"
run=
for _ in {1..30}; do
    run=$(gh run list --workflow ci.yml --commit "$commit" --limit 1 --json databaseId --jq '.[0].databaseId // empty')
    [ -z "$run" ] || break
    sleep 4
done
[ -n "$run" ] || die "CI did not start for $commit"
gh run watch "$run" --exit-status --interval 15 >/dev/null ||
    die "CI failed, nothing was tagged. Rerun it (gh run rerun $run --failed) or push a fix, then start this again."

git tag -a "$tag" -m "Lode & Ember $version" "$commit"
git push --quiet origin "refs/tags/$tag"
echo "$tag is pushed. The release workflow tests, packages and publishes it: gh run list --workflow release.yml"
