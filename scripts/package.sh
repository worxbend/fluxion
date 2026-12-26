#!/usr/bin/env bash
# Builds packages that bring their own Java, for either architecture on either architecture.
#   scripts/package.sh [amd64|arm64|all] [tar|appimage|flatpak|all]      default: all all
# Results go to dist/. Downloads are pinned below and kept in ~/.cache/lode-and-ember-packaging.
# Needs curl, zip, unzip, file; for flatpak also flatpak (no flatpak-builder, no installed runtime).
# Limited to 4 cores at low priority; set LODE_LIMIT= (empty) to lift that.
set -euo pipefail
shopt -s inherit_errexit
root=$(cd "$(dirname "$0")/.." && pwd)
limit=${LODE_LIMIT-taskset -c 0-3 nice -n 19 ionice -c3}
cache=${XDG_CACHE_HOME:-$HOME/.cache}/lode-and-ember-packaging
dist=$root/dist
app=io.worxbend.LodeAndEmber
version=$(sed -n 's/^ *version = "\(.*\)"$/\1/p' "$root/build.gradle.kts")

# The jlink of one JDK build only accepts modules of the same build: change the JDK and the jmods together.
temurin=https://github.com/adoptium/temurin25-binaries/releases/download/jdk-25.0.5.1%2B2/OpenJDK25U
temurin_build=hotspot_25.0.5.1_2.tar.gz
appimagetool=https://github.com/AppImage/appimagetool/releases/download/1.9.1/appimagetool
appimage_runtime=https://github.com/AppImage/type2-runtime/releases/download/20251108/runtime
flatpak_runtime=26.08
declare -A sha=(
    [jdk-x86_64]=760f91b22c3efc9bd1b64ff950598231be82928cc807e30691a0e7a2995a62c0
    [jdk-aarch64]=c37879e0d08eeb1baa69fcbb7758cd455b7b1c0ceab1e2a136ccb1713c530984
    [jmods-x86_64]=dc3ddb2debedd571473622a77e847dc6627959e7031f0a8ff17ad88b8f4f7f20
    [jmods-aarch64]=f82ed3990f3921f04936727c65943f4ee76a9aefca246d49e9fe9990f1187f41
    [appimagetool-x86_64]=ed4ce84f0d9caff66f50bcca6ff6f35aae54ce8135408b3fa33abfc3cb384eb0
    [appimagetool-aarch64]=f0837e7448a0c1e4e650a93bb3e85802546e60654ef287576f46c71c126a9158
    [runtime-x86_64]=2fca8b443c92510f1483a883f60061ad09b46b978b2631c807cd873a47ec260d
    [runtime-aarch64]=00cbdfcf917cc6c0ff6d3347d59e0ca1f7f45a6df1a428a0d6d8a78664d87444
)

# jdeps also names java.desktop, for two libGDX classes the game never uses: opening a web page and the microphone.
# Without it the runtime is much smaller. scripts/smoke-test.sh shows that nothing else is missing.
modules=java.base,jdk.unsupported

die() { echo "$*" >&2; exit 1; }

# fetch NAME-MACHINE URL: prints the path of the checked file.
fetch() {
    local file=$cache/${sha[$1]:0:12}-$1
    if [ ! -f "$file" ]; then
        mkdir -p "$cache"
        curl -fL --retry 3 --no-progress-meter -o "$file.part" "$2"
        echo "${sha[$1]}  $file.part" | sha256sum --check --quiet >&2 || die "Wrong checksum: $2"
        chmod +x "$file.part"
        mv "$file.part" "$file"
    fi
    echo "$file"
}

# unpacked jdk|jmods MACHINE: prints the folder with its content.
unpacked() {
    local name=$1-$2 archive
    archive=$(fetch "$name" "$temurin-$1_${2/x86_64/x64}_linux_$temurin_build")
    if [ ! -d "$archive.d" ]; then
        rm -rf "$archive.tmp"
        mkdir "$archive.tmp"
        tar -xzf "$archive" -C "$archive.tmp" --strip-components=1
        mv "$archive.tmp" "$archive.d"
    fi
    echo "$archive.d"
}

# Fails if a native file of another system or processor got in, loose or inside a jar.
check_natives() {
    local dir=$1 machine=$2 name=${2/_/-} probe=$work/probe-$2 jar foreign
    for jar in "$dir"/lib/*.jar; do
        mkdir -p "$probe/${jar##*/}"
        unzip -q "$jar" -d "$probe/${jar##*/}"
    done
    foreign=$(find "$dir/runtime" "$probe" -type f ! -name '*.class' -exec file -N {} + |
        grep -E ': *(ELF|PE32|Mach-O|MS-DOS)' | grep -vE "ELF 64-bit .*(${name}|ARM ${name})" || true)
    [ -z "$foreign" ] || die "Not for $machine:"$'\n'"$foreign"
}

# The folder every package holds: launcher, jars and Java.
make_app() {
    local dir=$1 machine=$2 lwjgl gdx jmods
    case $machine in
        x86_64) lwjgl=linux gdx=libgdx64.so ;;
        aarch64) lwjgl=linux-arm64 gdx=libgdxarm64.so ;;
    esac
    jmods=$(unpacked jmods "$machine")
    mkdir -p "$dir/lib"
    find "$built/lib" -name '*.jar' ! -name '*-natives-*' -exec cp -t "$dir/lib" {} +
    cp "$built"/lib/lwjgl*-natives-"$lwjgl".jar "$built"/lib/gdx-platform-*.jar "$dir/lib"
    zip -qd "$dir"/lib/gdx-platform-*.jar '*.so' '*.dll' '*.dylib' -x "$gdx"
    $limit "$jdk/bin/jlink" --module-path "$jmods" --add-modules "$modules" --output "$dir/runtime" \
        --strip-java-debug-attributes --no-header-files --no-man-pages
    # The flags come from desktop/build.gradle.kts, by way of the start script Gradle made.
    sed -n "s/^DEFAULT_JVM_OPTS='\(.*\)'$/\1/p" "$built/bin/lode-and-ember" | tr ' ' '\n' > "$dir/jvm.options"
    grep -q Xmx "$dir/jvm.options" || die "No JVM flags found in the start script"
    install -m 755 "$root/packaging/launcher.sh" "$dir/lode-and-ember"
    cp "$root/packaging/THIRD-PARTY.txt" "$root/LICENSE" "$dir"
    check_natives "$dir" "$machine"
}

# The app in the usual Unix folders, with menu entry, description and icon. For AppImage and Flatpak.
make_prefix() {
    local prefix=$1
    mkdir -p "$prefix"/{bin,lib,share/applications,share/metainfo,share/icons/hicolor/256x256/apps}
    cp -a "$tree" "$prefix/lib/lode-and-ember"
    ln -s ../lib/lode-and-ember/lode-and-ember "$prefix/bin/lode-and-ember"
    cp "$root/packaging/$app.desktop" "$prefix/share/applications"
    sed "s/@VERSION@/$version/; s/@DATE@/$(date -u -d "@$SOURCE_DATE_EPOCH" +%F)/" \
        "$root/packaging/$app.metainfo.xml" > "$prefix/share/metainfo/$app.metainfo.xml"
    cp "$work/icon.png" "$prefix/share/icons/hicolor/256x256/apps/$app.png"
}

make_tar() {
    tar -C "${tree%/*}" --sort=name --mtime="@$SOURCE_DATE_EPOCH" --owner=0 --group=0 --numeric-owner \
        -c "${tree##*/}" | $limit gzip -9n > "$out.tar.gz"
}

make_appimage() {
    local dir=$work/$1.AppDir tool runtime
    tool=$(fetch "appimagetool-$host" "$appimagetool-$host.AppImage")
    runtime=$(fetch "runtime-$1" "$appimage_runtime-$1")
    make_prefix "$dir/usr"
    ln -s usr/bin/lode-and-ember "$dir/AppRun"
    ln -s "usr/share/applications/$app.desktop" "$dir/$app.desktop"
    ln -s "usr/share/icons/hicolor/256x256/apps/$app.png" "$dir/$app.png"
    ln -s "$app.png" "$dir/.DirIcon"
    # Unpacks itself, so that building needs no FUSE.
    APPIMAGE_EXTRACT_AND_RUN=1 ARCH=$1 $limit "$tool" --no-appstream --runtime-file "$runtime" "$dir" "$out.AppImage"
}

make_flatpak() {
    local dir=$work/$1.flatpak-build
    make_prefix "$dir/files"
    mkdir "$dir/var"
    # What "flatpak build-init" would write; it insists on an installed SDK, which nothing here needs.
    cat > "$dir/metadata" <<EOF
[Application]
name=$app
runtime=org.freedesktop.Platform/$1/$flatpak_runtime
sdk=org.freedesktop.Sdk/$1/$flatpak_runtime
EOF
    flatpak build-finish "$dir" --command=lode-and-ember --share=ipc --socket=wayland --socket=fallback-x11 \
        --socket=pulseaudio --device=dri
    $limit flatpak build-export --arch="$1" "$work/$1.repo" "$dir" stable
    $limit flatpak build-bundle --arch="$1" --runtime-repo=https://dl.flathub.org/repo/flathub.flatpakrepo \
        "$work/$1.repo" "$out.flatpak" "$app" stable
}

arches=${1:-all} kinds=${2:-all}
case $arches in all) arches="amd64 arm64" ;; amd64 | arm64) ;; *) die "Unknown architecture: $arches" ;; esac
case $kinds in all) kinds="tar appimage flatpak" ;; tar | appimage | flatpak) ;; *) die "Unknown package: $kinds" ;; esac
[ -n "$version" ] || die "No version found in build.gradle.kts"

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
SOURCE_DATE_EPOCH=$(git -C "$root" log -1 --format=%ct)
export SOURCE_DATE_EPOCH
host=$(uname -m)
jdk=$(unpacked jdk "$host")
built=$root/desktop/build/install/lode-and-ember
(cd "$root" && JAVA_HOME=$jdk $limit ./gradlew -q --no-daemon --max-workers=2 :desktop:installDist </dev/null)
JAVA_HOME=$jdk "$built/bin/lode-and-ember" --write-icon "$work/icon.png"
mkdir -p "$dist"

for arch in $arches; do
    machine=${arch/amd64/x86_64} machine=${machine/arm64/aarch64}
    tree=$work/$arch/lode-and-ember-$version
    out=$dist/lode-and-ember-$version-linux-$arch
    make_app "$tree" "$machine"
    for kind in $kinds; do
        "make_$kind" "$machine"
    done
done
(cd "$dist" && du -h -- *"$version"*)
