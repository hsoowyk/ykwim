#!/bin/bash
# Run a script plugin export on Rhino, like the app does. See Run.java.
#   tools/plugin-run/run.sh plugins-src/<name> <export> '<json args>' ['<settings json>']
set -e
ROOT=$(cd "$(dirname "$0")/../.." && pwd)
JAR=$(find "${GRADLE_USER_HOME:-$HOME/.gradle}/caches/modules-2" -name 'rhino-1.8.1.jar' 2>/dev/null | head -1)
[ -n "$JAR" ] || { echo "rhino-1.8.1.jar not found: build the app once so Gradle downloads it" >&2; exit 2; }
OUT="$ROOT/build/plugin-run/classes"
if [ ! -f "$OUT/Run.class" ] || [ "$ROOT/tools/plugin-run/Run.java" -nt "$OUT/Run.class" ]; then
  mkdir -p "$OUT"
  javac -nowarn -d "$OUT" -cp "$JAR" "$ROOT/tools/plugin-run/Run.java" 2>&1 | grep -v '^Picked up\|^Note:' >&2 || true
fi
exec java -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -Dykwim.root="$ROOT" -cp "$OUT:$JAR" Run "$@" 2> >(grep -v '^Picked up' >&2)
