#!/usr/bin/env bash
# Draws every picture in figures.txt on a few big sheets, to check them: build/figures-1.png and so on.
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p build
{ printf 'const FIG=`'; cat app/src/main/assets/figures.txt; printf '`'; } > build/figures.js
cp tools/figures.html build/
podman run --rm -e Z -e RANGES --security-opt label=disable -v "$PWD/build":/b mcr.microsoft.com/playwright:v1.49.1-noble bash -c '
  B=$(ls -d /ms-playwright/chromium-*/chrome-linux/chrome | head -1); n=1
  for r in ${RANGES:-0,12 12,22 22,34 34,47 47,59 59,99}; do
    $B --headless --no-sandbox --disable-gpu --hide-scrollbars --window-size=1660,1300 --screenshot=/b/figures-$n.png "file:///b/figures.html?from=${r%,*}&to=${r#*,}&z=${Z:-2}" >/dev/null 2>&1; n=$((n+1)); done'
