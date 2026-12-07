#!/usr/bin/env bash
# Builds the PC reader (pc-reader/) into out/pc-reader.jar with plain javac, no downloads.
# It reuses the app's core, and carries the Firebase project details from
# app/google-services.json so it can reach the household sync.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WORK="$ROOT/build/pc-reader"
rm -rf "$WORK" && mkdir -p "$WORK/classes" "$ROOT/out"
javac --release 17 -encoding UTF-8 -d "$WORK/classes" \
  $(find "$ROOT/core/src/main" "$ROOT/pc-reader/src" -name '*.java')
cp "$ROOT/app/google-services.json" "$WORK/classes/"
printf 'Main-Class: com.yorkeskitchen.pcreader.PcReader\n' > "$WORK/manifest.txt"
jar --create --file "$ROOT/out/pc-reader.jar" --manifest "$WORK/manifest.txt" -C "$WORK/classes" .
cp "$ROOT/pc-reader/install-pc-reader.cmd" "$ROOT/out/"
echo "Built out/pc-reader.jar"
