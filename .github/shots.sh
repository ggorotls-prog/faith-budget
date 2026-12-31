#!/bin/bash
# 시험만: 가상 폰에서 화면마다 사진을 찍는다. 쓰는 법: shots.sh <앱 이름표> <예시 화면...>
P=$1; shift; mkdir -p out
shot(){ adb exec-out screencap -p > "out/$1.png"; }
go(){ adb shell am start -W -n $P/.MainActivity "$@" >/dev/null; }
adb install -r app-release.apk; adb logcat -c
adb shell pm grant $P android.permission.POST_NOTIFICATIONS
go; sleep 14; shot real
for n in "$@"; do go --es shot $n; sleep 7; shot $n; done
go --es shot $1; sleep 6
adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml > u.xml
XY=$(grep -o 'class="android.widget.EditText"[^>]*bounds="[^"]*"' u.xml | head -1 | grep -o '[0-9]*,[0-9]*' | tr ',\n' '  ' | awk '{print ($1+$3)/2, ($2+$4)/2}')
if [ -n "$XY" ]; then adb shell input tap $XY; sleep 3; shot keyboard; adb shell input keyevent BACK; sleep 1; fi
adb shell cmd window user-rotation lock 1; sleep 4; go --es shot $1; sleep 6; shot wide; adb shell cmd window user-rotation lock 0; sleep 3
adb shell cmd uimode night yes; sleep 3; go --es shot $1; sleep 6; shot night; adb shell cmd uimode night no; sleep 2
adb shell am force-stop $P; adb shell pm clear $P; adb shell pm grant $P android.permission.POST_NOTIFICATIONS
adb shell cmd connectivity airplane-mode enable; adb shell svc wifi disable; adb shell svc data disable
go; sleep 9; shot offline
adb logcat -d -b crash > out/crash.txt
if grep -q "Process: $P" out/crash.txt; then cat out/crash.txt; exit 1; fi
adb shell pidof $P || { echo "앱이 꺼져 있어요"; exit 1; }
echo "사진 다 찍음, 꺼짐 없음"
