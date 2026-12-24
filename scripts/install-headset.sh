#!/usr/bin/env bash
# Normal user APK installation only. No system/root/partition modifications.
set -euo pipefail
cd "$(dirname "$0")/.."
PICO_APK="dist/PICO-Tuner.apk"
if [ ! -f "$PICO_APK" ]; then PICO_APK="PICO-Tuner.apk"; fi
if [ ! -f "$PICO_APK" ]; then echo 'Build/download PICO-Tuner.apk first.' >&2; exit 1; fi
PICO_DEVICE_COUNT="$(adb devices | awk '$2=="device" {n++} END {print n+0}')"
if [ "$PICO_DEVICE_COUNT" != 1 ]; then echo 'Connect exactly one authorized headset.' >&2; exit 1; fi
if [ "$(adb shell getprop ro.product.model | tr -d '\r')" != A8110 ]; then echo 'PICO 4 A8110 required.' >&2; exit 1; fi
if [ "$(adb shell getprop ro.build.display.id | tr -d '\r')" != 5.9.9 ]; then echo 'Firmware 5.9.9 required.' >&2; exit 1; fi
adb install --no-incremental -r "$PICO_APK"
adb shell am start -n ru.local.picotuner/.MainActivity
