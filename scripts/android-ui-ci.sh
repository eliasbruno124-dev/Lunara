#!/usr/bin/env bash
# Device tests of the Android app on a throwaway emulator:
#   everything           every test there is
#   journeys             only those through the whole app, in English
#   journeys-large-text  the same on a small phone with large text, in German
# Every journey starts with an app that was just installed and an empty server.
# Usage: android-ui-ci.sh <run>... Logs and pictures end up in artifacts/device-validation.
#
# The server image has to exist: docker compose --project-name lunara-journey \
#   --file infra/docker/docker-compose.test.yml build api-test
set -Eeuo pipefail

if [[ "${GITHUB_ACTIONS:-}" != true || "${RUNNER_ENVIRONMENT:-}" != github-hosted ]]; then
  echo 'These tests erase the app and change settings of the phone, so they only run on disposable GitHub-hosted machines.' >&2
  exit 1
fi

app=de.lunara.app.local.debug
apks=apps/android/app/build/outputs/apk
results=artifacts/device-validation
port="${LUNARA_E2E_API_PORT:-55433}"
api_level="$(adb shell getprop ro.build.version.sdk | tr -d '\r')"
failed=()

compose() {
  docker compose --project-name lunara-journey --file infra/docker/docker-compose.test.yml "$@"
}

fresh_server() {
  compose down --volumes --remove-orphans
  compose up --detach --wait postgres-test
  compose run --rm api-test ./node_modules/.bin/prisma migrate deploy --config services/api/prisma/prisma.config.ts
  compose up --detach api-test
  curl --silent --show-error --fail --retry 60 --retry-delay 1 --retry-all-errors --output /dev/null "http://127.0.0.1:${port}/health"
}

# The names of system apps that have a complaint about them on the screen, in front of ours.
complaints() {
  adb shell dumpsys window windows | sed -nE 's/.*Window\{.* Application (Not Responding|Error): ([a-zA-Z0-9_.]+).*/\2/p' | sort -u
}

# An emulator that has just started is slow, and Android then complains about its own apps.
no_system_errors() {
  local app attempt
  adb shell settings put global hide_error_dialogs 1
  # Android only looks at this setting when something else about the phone changes, here the size of the text.
  adb shell settings put system font_scale 1.3
  # This one crashes on Android 8 whenever an app with links of its own is installed.
  if (( api_level < 28 )); then adb shell pm disable-user com.android.statementservice; fi
  # A complaint that is already there goes away with the app it is about. Android starts that one again.
  for attempt in {1..20}; do
    [[ -n "$(complaints)" ]] || return 0
    for app in $(complaints); do
      echo "$app does not respond and is started again."
      adb shell "su 0 kill -9 \$(pidof $app)" || true
    done
    sleep 3
  done
  echo 'The phone does not come to rest.' >&2
  return 1
}

# Half past nine, a full battery and no messages: pictures only differ where the app does.
tidy_status_bar() {
  local demo='am broadcast -a com.android.systemui.demo -e command'
  adb shell settings put global sysui_demo_allowed 1
  adb shell "$demo enter; $demo clock -e hhmm 0930; $demo battery -e level 100 -e plugged false; $demo notifications -e visible false" >/dev/null
  adb shell "$demo network -e mobile hide; $demo network -e wifi show -e level 4 -e fully true" >/dev/null
}

# Prints the name of every test when it starts, so that the log shows where a run got stuck.
started_tests() {
  awk '/^INSTRUMENTATION_STATUS: class=/ { sub(/.*class=/, ""); class = $0 }
    /^INSTRUMENTATION_STATUS: test=/ { sub(/.*test=/, ""); test = $0 }
    /^INSTRUMENTATION_STATUS_CODE: 1/ { print class "#" test; fflush() }'
}

# What every thread of the app is doing at the moment.
threads() {
  adb root >/dev/null && adb wait-for-device
  # Android 8 only writes to a file that is already there.
  adb shell "rm -f /data/anr/*; touch /data/anr/traces.txt; chmod 666 /data/anr/traces.txt; kill -3 \$(pidof $app)"
  sleep 5
  adb shell 'cat /data/anr/*' | tee "$1" | grep -A 60 -E '^"(main|Instr:|DefaultDispatcher)' | head -n 400
}

# run <name> <language> [arguments for the instrumentation]
run() {
  local name="$1" language="$2"
  shift 2
  local folder="$results/$name" ended=0
  mkdir -p "$folder"
  echo "::group::$name"
  fresh_server
  adb shell pm clear "$app"
  # Older versions of Android keep no language for a single app. There it starts in English.
  if (( api_level >= 33 )); then
    adb shell cmd locale set-app-locales "$app" --user 0 --locales "$language"
  fi
  # Only now, because a new text size makes Android build the bar anew.
  tidy_status_bar
  # Android 8 sometimes refuses this. The log then only starts earlier.
  adb logcat -c || true
  # 10.0.2.2 is this machine, seen from inside the emulator.
  timeout 10m adb shell am instrument -w -r -e pictures true \
    -e server "http://10.0.2.2:$port" -e setupCode integration-only-bootstrap-token \
    "$@" "$app.test/androidx.test.runner.AndroidJUnitRunner" 2>&1 | tee "$folder/instrumentation.log" | started_tests || ended=$?
  if (( ended == 124 )); then
    echo 'The run did not end by itself. What the app is doing:'
    threads "$folder/threads.txt" || true
  fi
  adb exec-out run-as "$app" tar -cf - files/pictures | tar -xf - -C "$folder" --strip-components=1 || echo 'There are no pictures.'
  if ! node scripts/verify-android-instrumentation.mjs "$folder/instrumentation.log"; then
    failed+=("$name")
    adb logcat -d -b crash | tail -n 100
    compose logs --tail 50 api-test
  fi
  adb logcat -d > "$folder/logcat.txt"
  echo '::endgroup::'
}

# 360 x 640 dp, the smallest phones that are still around, with the largest text.
small_phone() {
  adb shell wm size 720x1280
  adb shell wm density 320
  adb shell settings put system font_scale 2.0
}

usual_phone() {
  adb shell wm size reset
  adb shell wm density reset
  adb shell settings put system font_scale 1.0
}

journeys() {
  local name="$1" language="$2" test
  for test in WithoutServerTest WithPartnerTest; do
    run "$name/$test" "$language" -e class "de.lunara.app.journey.$test"
  done
}

no_system_errors
adb install -r "$apks/local/debug/app-local-debug.apk"
adb install -r "$apks/androidTest/local/debug/app-local-debug-androidTest.apk"

for name in "$@"; do
  if [[ "$name" == journeys-large-text ]]; then small_phone; else usual_phone; fi
  case "$name" in
    everything)
      run screens de-DE -e notPackage de.lunara.app.journey
      journeys journeys de-DE
      ;;
    journeys) journeys "$name" en-US ;;
    journeys-large-text) journeys "$name" de-DE ;;
    *) echo "There is no run called $name." >&2; exit 1 ;;
  esac
done

compose down --volumes --remove-orphans
if (( ${#failed[@]} > 0 )); then
  echo "Failed on Android API $api_level: ${failed[*]}" >&2
  exit 1
fi
