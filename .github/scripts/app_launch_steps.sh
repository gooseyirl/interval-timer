#!/usr/bin/env bash
# Interval Timer's own launch-check steps (sourced by launch_check.sh after
# the first launch): sets a 5 second interval x 2 sets, runs it through the
# 3-2-1 and both sets to Done, tries Pause/Resume and Back mid-run, and checks
# the screen stays portrait when the phone is turned. Uses shot, check, dump,
# tap_text and FAILED.

tap_many() {  # tap_many "Content description" N
  dump
  P=$(python3 .github/scripts/ui_find.py ui.xml text "$1") || { echo "No view $1"; return 1; }
  for i in $(seq 1 "$2"); do adb shell input tap $P; done
  sleep 1
}
has_text() { dump; python3 .github/scripts/ui_find.py ui.xml text "$1" >/dev/null; }

tap_many "Fewer minutes" 60
tap_many "Fewer seconds" 15
tap_many "Fewer sets" 100
tap_many "More sets" 1
shot setup
has_text "Total 0:10" && echo "RESULT setup: 5 s x 2" || { echo "RESULT setup: WRONG TOTAL"; FAILED=1; }

# Turned sideways it must stay portrait.
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1
sleep 2
shot turned
adb shell settings put system user_rotation 0

tap_text "Start"
shot countdown
has_text "Get ready" && echo "RESULT countdown: showing" || { echo "RESULT countdown: MISSING"; FAILED=1; }
sleep 3
shot set1
has_text "Set 1 of 2" && echo "RESULT set1: showing" || { echo "RESULT set1: MISSING"; FAILED=1; }

tap_text "Pause"
sleep 3
has_text "Resume" && echo "RESULT pause: paused" || { echo "RESULT pause: DID NOT PAUSE"; FAILED=1; }
shot paused
tap_text "Resume"
sleep 12
shot done
has_text "Done" && echo "RESULT done: finished" || { echo "RESULT done: DID NOT FINISH"; FAILED=1; }
check run

# Go again, then Back mid-run asks first.
tap_text "Go again"
sleep 1
adb shell input keyevent KEYCODE_BACK
sleep 1.5
shot back-dialog
has_text "Keep going" && echo "RESULT back: asks" || { echo "RESULT back: NO DIALOG"; FAILED=1; }
tap_text "Yes, stop" || true
has_text "Start" && echo "RESULT stop: back to setup" || { echo "RESULT stop: NOT ON SETUP"; FAILED=1; }
check back
