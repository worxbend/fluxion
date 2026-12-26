#!/bin/sh
# Starts Lode & Ember with the Java that lies next to this file. No other Java is needed or used.
here=$(dirname "$(readlink -f "$0")")
exec "$here/runtime/bin/java" "@$here/jvm.options" -cp "$here/lib/*" io.worxbend.lodeember.desktop.DesktopLauncher "$@"
