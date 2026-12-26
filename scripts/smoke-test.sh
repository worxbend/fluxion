#!/usr/bin/env bash
# Runs a finished package the way a player would: outside the repository, without Java, in an empty home folder.
#   scripts/smoke-test.sh dist/lode-and-ember-0.1.0-linux-amd64.AppImage [PICTURE.png]
# First a capture of a prepared situation, then ten seconds of a normal start with sound (to a silent device).
# The package must be for this machine. Needs xvfb-run. Nothing appears on the desktop; no real save is touched.
# Limited to 4 cores at low priority; set LODE_LIMIT= (empty) to lift that.
set -euo pipefail
limit=${LODE_LIMIT-taskset -c 0-3 nice -n 19 ionice -c3}
app=io.worxbend.LodeAndEmber
package=$(realpath "$1")
picture=$(realpath -m "${2:-$package.png}")

die() { echo "FAILED: $*" >&2; exit 1; }

tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir -m 700 "$tmp/home" "$tmp/run"
cd "$tmp"

# An empty environment: no JAVA_HOME, no display, no session bus, no sound server.
clean=(env -i PATH=/usr/bin:/bin HOME="$tmp/home" XDG_DATA_HOME="$tmp/home/data" XDG_RUNTIME_DIR="$tmp/run" LANG=C.UTF-8
    LIBGL_ALWAYS_SOFTWARE=1 ALSOFT_DRIVERS=null FLATPAK_USER_DIR="$tmp/flatpak")
data=$tmp/home/data
case $package in
    *.tar.gz)
        tar -xzf "$package"
        run=("$(echo "$tmp"/lode-and-ember-*/lode-and-ember)")
        ;;
    *.AppImage)
        cp "$package" game.AppImage
        run=("$tmp/game.AppImage")
        ;;
    *.flatpak)
        "${clean[@]}" flatpak --user remote-add --if-not-exists flathub https://dl.flathub.org/repo/flathub.flatpakrepo
        "${clean[@]}" flatpak --user install -y --noninteractive --bundle "$package"
        run=(flatpak run --env=LIBGL_ALWAYS_SOFTWARE=1 --env=ALSOFT_DRIVERS=null "$app")
        data=$tmp/home/.var/app/$app/data
        ;;
    *) die "Unknown kind of package: $package" ;;
esac

# start SECONDS ARGUMENTS...
start() {
    local seconds=$1
    shift
    $limit "${clean[@]}" timeout -k 5 "$seconds" xvfb-run -a -s "-screen 0 1920x1080x24" "${run[@]}" "$@" </dev/null
}

mkdir -p "$data"
start 180 --scenario tier1 --frames 120 --screenshot "$data/shot.png" || die "the capture ended with code $?"
[ "$(stat -c %s "$data/shot.png")" -gt 10000 ] || die "the picture is empty"
cp "$data/shot.png" "$picture"

code=0
start 10 >"$tmp/log" 2>&1 || code=$?
cat "$tmp/log"
[ $code = 124 ] || die "a normal start ended by itself with code $code"
! grep -E "Exception|Error|initialize audio" "$tmp/log" || die "a normal start reported a problem"
echo "OK: ${package##*/}, picture in $picture"
