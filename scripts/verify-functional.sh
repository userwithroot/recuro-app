#!/usr/bin/env bash
set -euo pipefail
[[ $(adb get-serialno) == emulator-* ]]
root=${1:?Functional artifact directory required}
app=$(find "$root" -name app-debug.apk -type f -print -quit)
tests=$(find "$root" -name app-debug-androidTest.apk -type f -print -quit)
test -f "$app" && test -f "$tests"
adb install -g "$app"
adb install -g "$tests"
instrument() {
  local result
  result=$(adb shell am instrument -w -e class "$1" app.recuro.test/androidx.test.runner.AndroidJUnitRunner | tr -d '\r')
  printf '%s\n' "$result"
  grep -E '^OK \([1-9][0-9]* tests?\)' <<< "$result"
}
# Verify actual first-launch permission refusal before the rest of the suite.
sdk=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
if (( sdk >= 33 )); then
  adb shell pm revoke app.recuro android.permission.POST_NOTIFICATIONS
  adb shell pm clear-permission-flags app.recuro android.permission.POST_NOTIFICATIONS user-set user-fixed
else
  adb shell cmd appops set app.recuro POST_NOTIFICATION ignore
fi
instrument app.recuro.FirstLaunchPermissionTest
if (( sdk >= 33 )); then
  adb shell pm grant app.recuro android.permission.POST_NOTIFICATIONS
else
  adb shell cmd appops set app.recuro POST_NOTIFICATION allow
fi
instrument app.recuro.PermissionOnboardingTest
instrument app.recuro.CoreTest
instrument app.recuro.RotationTest
instrument app.recuro.ReminderAccessStatusTest
instrument app.recuro.CurrencyMenuTest
instrument app.recuro.DesignSystemTest
instrument app.recuro.UpdateCleanupTest
# The instrumentation prepares coincident real payment and day-before reminders. Then finish the test process and force normal Android Doze.
instrument app.recuro.BackgroundAlarmTest
trap 'adb shell cmd deviceidle unforce || true; adb shell dumpsys battery reset || true; adb shell input keyevent 224 || true' EXIT
adb shell am kill app.recuro
adb shell dumpsys battery unplug
adb shell input keyevent 223
# Older API 28 emulator images ship with deep idle disabled. Enable it on the disposable emulator first.
adb shell cmd deviceidle enable deep
adb shell cmd deviceidle enabled deep | tr -d '\r' | grep -Fx 1
adb shell cmd deviceidle force-idle deep
adb shell dumpsys deviceidle get deep | tr -d '\r' | grep -Fx IDLE
passed=0
for _ in $(seq 1 36); do
  dump=$(adb shell dumpsys notification --noredact)
  if grep -F 'recuro-doze-A' <<< "$dump" >/dev/null && grep -F 'recuro-doze-B' <<< "$dump" >/dev/null && grep -F 'recuro-doze-EARLY' <<< "$dump" >/dev/null && grep -F 'payment_early' <<< "$dump" >/dev/null; then
    if grep -E 'recuro-doze-INACTIVE|recuro-doze-NOEARLY' <<< "$dump" >/dev/null; then echo 'Inactive or disabled early subscription notified'; exit 1; fi
    passed=1
    break
  fi
  sleep 5
done
test "$passed" -eq 1 || { adb shell dumpsys alarm; adb shell dumpsys notification --noredact; exit 1; }
echo 'PASS: coincident payment and day-before reminders were delivered in Android Doze; inactive and disabled early reminders were not notified.'
