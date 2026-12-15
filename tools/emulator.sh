#!/usr/bin/env bash
# GitHub-hosted Ubuntu runner. Only used on a disposable VM.
set -euo pipefail
export PATH="$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
sdkmanager "emulator" "platform-tools" "system-images;android-35;default;x86_64"
echo no | avdmanager create avd --name grove --package "system-images;android-35;default;x86_64"
sudo chown "$USER" /dev/kvm
emulator -avd grove -no-window -no-snapshot -no-boot-anim -no-audio -no-metrics -gpu swiftshader -accel on > emulator.log 2>&1 &
emu=$!
trap 'kill "$emu" || true' EXIT
for i in {1..120}; do
    if ! kill -0 "$emu"; then tail -80 emulator.log; exit 1; fi
    if [[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == "1" ]]; then break; fi
    sleep 2
done
adb shell input keyevent 82
python3 tools/device_test.py "$1" --disposable
