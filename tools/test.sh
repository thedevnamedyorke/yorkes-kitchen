#!/usr/bin/env bash
# Compiles the core with plain javac (no Gradle, no downloads) and runs its tests.
# Needs JDK 17 or newer.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/build/test-classes"
rm -rf "$OUT" && mkdir -p "$OUT"
javac --release 17 -encoding UTF-8 -d "$OUT" $(find "$ROOT/core/src" -name '*.java')
java -Dfile.encoding=UTF-8 -cp "$OUT" com.yorkeskitchen.core.CoreTests
