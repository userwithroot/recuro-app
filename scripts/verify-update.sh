#!/usr/bin/env bash
# Run only on a disposable Android emulator. Each scenario starts clean.
set -euo pipefail
previous=$1
previous_version=$2
candidate=$3
candidate_version=$4
package=app.recuro

[[ "$previous_version" =~ ^[0-9]+$ && "$candidate_version" =~ ^[0-9]+$ ]]
test "$candidate_version" -gt "$previous_version"
# Guard against accidentally targeting a physical device.
[[ $(adb get-serialno) == emulator-* ]]
adb uninstall "$package" >/dev/null 2>&1 || true
adb install "$previous"
old_dump=$(adb shell dumpsys package "$package" | tr -d '\r')
grep -Eq "versionCode=${previous_version}([[:space:]]|$)" <<< "$old_dump"
first=$(sed -n 's/.*firstInstallTime=\(.*\)/\1/p' <<< "$old_dump" | head -1)
uid=$(sed -n 's/.*\(userId\|appId\)=\([0-9]*\).*/\2/p' <<< "$old_dump" | head -1)
test -n "$first" && test -n "$uid"

adb install -r "$candidate"
new_dump=$(adb shell dumpsys package "$package" | tr -d '\r')
grep -Eq "versionCode=${candidate_version}([[:space:]]|$)" <<< "$new_dump"
first_after=$(sed -n 's/.*firstInstallTime=\(.*\)/\1/p' <<< "$new_dump" | head -1)
uid_after=$(sed -n 's/.*\(userId\|appId\)=\([0-9]*\).*/\2/p' <<< "$new_dump" | head -1)
test "$first" = "$first_after"
test "$uid" = "$uid_after"

# Catch a crash during initial activity creation after the update.
launch=$(adb shell am start -W -n "$package/.MainActivity" | tr -d '\r')
printf '%s\n' "$launch"
grep -Fx 'Status: ok' <<< "$launch"
sleep 5
adb shell pidof "$package" >/dev/null
adb shell dumpsys activity activities | grep -F "$package/.MainActivity" >/dev/null
printf 'PASS: v%s -> v%s installed in place; firstInstallTime and UID unchanged; activity launched.\n' "$previous_version" "$candidate_version"
adb uninstall "$package"
