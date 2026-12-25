#!/usr/bin/env bash
# Starts a test phone in a container (needs /dev/kvm). Stop it with: podman stop sam-stadig-phone
set -euo pipefail
cd "$(dirname "$0")/.."
podman image exists sam-stadig-emulator || podman build -q -t sam-stadig-emulator -f tools/Containerfile.emulator tools >/dev/null
podman rm -f sam-stadig-phone >/dev/null 2>&1 || true
podman run -d --init --name sam-stadig-phone --device /dev/kvm --shm-size=2g --security-opt label=disable -v "$PWD":/app -w /app sam-stadig-emulator \
  bash -c '$ANDROID_HOME/emulator/emulator -avd test -no-window -no-audio -no-boot-anim -no-snapshot -gpu guest -memory 6144 -cores 6 -partition-size 6144' >/dev/null
podman exec sam-stadig-phone bash -c '
  for i in $(seq 180); do [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d "\r")" = 1 ] && break; sleep 1; done
  adb shell settings put global window_animation_scale 0'
echo "phone is running"
