#!/usr/bin/env bash
# Runs Gradle in the build container: tools/gradle.sh testDebugUnitTest
# To test updates, set VERSION_CODE, and UPDATE_API to a pretend GitHub.
set -euo pipefail
cd "$(dirname "$0")/.."
podman image exists sam-stadig-build || podman build -q -t sam-stadig-build -f tools/Containerfile tools >/dev/null
exec podman run --rm --init --security-opt label=disable -v "$PWD":/app -v sam-stadig-gradle:/root/.gradle -v sam-stadig-android:/root/.android -w /app \
  -e VERSION_CODE="${VERSION_CODE:-$(git rev-list --count HEAD 2>/dev/null || echo 1)}" ${UPDATE_API:+-e UPDATE_API="$UPDATE_API"} sam-stadig-build gradle --console=plain "$@"
