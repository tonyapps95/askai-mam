#!/usr/bin/env bash
# Công cụ cho agent test: khởi động máy ảo, build + cài APK, chụp màn hình, chạm, vuốt.
# Dùng: source qa/emu.sh  rồi gọi: qa_boot, qa_build, qa_install, shot <tên>, tap x y, swipe x1 y1 x2 y2 [ms], typetext "abc", key BACK
export ANDROID_HOME=${ANDROID_HOME:-/opt/android-sdk} ANDROID_SDK_ROOT=${ANDROID_HOME:-/opt/android-sdk}
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
QA_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
APP_DIR="$(dirname "$QA_DIR")"
QA_OUT=${QA_OUT:-/tmp/qa-run}
mkdir -p "$QA_OUT/shots"
PKG=com.askai.mam

qa_boot() {
  pgrep -f qemu-system >/dev/null || {
    ANDROID_I_WANT_MY_TCG=yes nohup emulator -avd t30 -no-window -no-audio -no-boot-anim -accel off \
      -gpu swiftshader_indirect -no-snapshot -memory 3072 -cores 4 > "$QA_OUT/emu.log" 2>&1 &
  }
  adb wait-for-device
  timeout 900 bash -c 'until [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d "\r")" = 1 ]; do sleep 5; done'
  timeout 300 bash -c 'until adb shell service check package 2>/dev/null | grep -q found; do sleep 3; done'
  adb shell settings put global window_animation_scale 0.5
  adb shell settings put global transition_animation_scale 0.5
  adb shell input keyevent 82
  echo "booted"
}

qa_build() {
  ( cd "$APP_DIR" && echo "sdk.dir=$ANDROID_HOME" > local.properties && timeout 1500 gradle assembleFullRelease -q ) &&
  cp "$APP_DIR/app/build/outputs/apk/full/release/app-full-release.apk" "$QA_OUT/app.apk" && echo "built $QA_OUT/app.apk"
}

qa_install() {
  adb install -r "$QA_OUT/app.apk" && adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null
  echo "installed $(adb shell dumpsys package $PKG | grep -m1 versionName | tr -d ' \r')"
}

# Chụp màn hình, thu nhỏ còn 540px ngang để đọc cho nhẹ (toạ độ chạm vẫn theo máy thật 1080x2340: nhân 2).
shot() {
  local n=${1:-s}; adb exec-out screencap -p > "$QA_OUT/shots/$n.png" &&
  python3 -c "from PIL import Image;im=Image.open('$QA_OUT/shots/$n.png');im.thumbnail((540,1200));im.save('$QA_OUT/shots/${n}_small.png')" &&
  echo "$QA_OUT/shots/${n}_small.png"
}
tap() { adb shell input tap "$1" "$2"; }
swipe() { adb shell input swipe "$1" "$2" "$3" "$4" "${5:-600}"; }
typetext() { adb shell input text "$(printf '%s' "$1" | sed 's/ /%s/g')"; }
key() { adb shell input keyevent "KEYCODE_$1"; }
sms() { adb emu sms send "${2:-0901234567}" "$1"; }
ui() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 && adb shell cat /sdcard/ui.xml | python3 -c "
import sys,re
x=sys.stdin.read()
for m in re.finditer(r'text=\"([^\"]+)\"[^>]*?bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',x):
  t,a,b,c,d=m.groups(); print(f'{t[:60]!r} @ {(int(a)+int(c))//2},{(int(b)+int(d))//2}')"; }
anr_check() { adb shell dumpsys activity processes | grep -c "notResponding\|crashing" ; adb logcat -d -b crash | tail -20; }
