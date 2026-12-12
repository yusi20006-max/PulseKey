#!/usr/bin/env bash
set -euo pipefail

echo "===== ADB DEVICES ====="
adb devices -l
adb wait-for-device

echo "===== WAIT FOR ANDROID BOOT COMPLETION ====="
boot_status=""
for attempt in $(seq 1 60); do
  boot_status="$(adb shell getprop sys.boot_completed | tr -d '\r' | tr -d '[:space:]')"
  echo "Boot readiness attempt ${attempt}/60: ${boot_status:-not-ready}"
  if [[ "$boot_status" == "1" ]]; then
    break
  fi
  sleep 5
done

if [[ "$boot_status" != "1" ]]; then
  echo "Emulator did not report sys.boot_completed=1 within 300 seconds."
  adb shell getprop || true
  exit 1
fi

echo "Emulator boot status: $boot_status"
echo "===== RUN INSTRUMENTED TESTS ====="
./gradlew connectedDebugAndroidTest
