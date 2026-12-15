#!/usr/bin/env bash
# GitHub-hosted Ubuntu runner. Only used on a disposable VM.
set -euo pipefail
export PATH="$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
sdkmanager "emulator" "platform-tools" "system-images;android-35;default;x86_64"
export ANDROID_USER_HOME="$HOME/.android"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
mkdir -p "$ANDROID_AVD_HOME/grove.avd"
cat > "$ANDROID_AVD_HOME/grove.ini" <<EOF
avd.ini.encoding=UTF-8
path=$ANDROID_AVD_HOME/grove.avd
target=android-35
EOF
cat > "$ANDROID_AVD_HOME/grove.avd/config.ini" <<EOF
AvdId=grove
avd.ini.displayname=grove
abi.type=x86_64
hw.cpu.arch=x86_64
hw.cpu.ncore=2
hw.ramSize=2048
hw.lcd.width=1080
hw.lcd.height=2340
hw.lcd.density=420
hw.keyboard=yes
hw.gpu.enabled=yes
hw.gpu.mode=swiftshader
disk.dataPartition.size=2048M
image.sysdir.1=system-images/android-35/default/x86_64/
tag.id=default
tag.display=Default
showDeviceFrame=no
EOF
emulator -list-avds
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
