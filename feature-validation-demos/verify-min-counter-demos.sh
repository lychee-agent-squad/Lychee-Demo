#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

fail() {
  printf 'FAIL: %s\n' "$1" >&2
  exit 1
}

contains() {
  local file="$1"
  local pattern="$2"
  rg -q --fixed-strings "$pattern" "$file" || fail "$file missing token: $pattern"
}

check_demo() {
  local number="$1"
  local slug="$2"
  local class_name="$3"
  local focus_a="$4"
  local focus_b="$5"
  local marker="$6"
  local dir="$ROOT/D${number}-${slug}"
  local package_dir="$dir/src/main/java/com/huawei/game/demo/official/d${number}"
  local agent="$package_dir/${class_name}.java"
  local test_file="$dir/src/test/java/com/huawei/game/demo/official/d${number}/${class_name}Test.java"

  [[ -d "$dir" ]] || fail "missing directory $dir"
  [[ -f "$dir/pom.xml" ]] || fail "missing pom.xml for D${number}"
  [[ -f "$dir/demo-metadata.yaml" ]] || fail "missing metadata for D${number}"
  [[ -f "$dir/README.md" ]] || fail "missing README for D${number}"
  [[ -f "$agent" ]] || fail "missing agent $agent"
  [[ -f "$test_file" ]] || fail "missing strategy test $test_file"

  contains "$dir/pom.xml" "official-d${number}-${slug}-java-client"
  contains "$dir/demo-metadata.yaml" "demoId: D${number}-${slug}"
  contains "$dir/demo-metadata.yaml" "$focus_a"
  contains "$dir/demo-metadata.yaml" "$focus_b"
  contains "$dir/README.md" "$focus_a"
  contains "$agent" "public final class ${class_name}"
  contains "$test_file" "$marker"
}

check_demo "21" "repeat-stoploss" "D21RepeatStoplossAgent" "WINDOW_CONTEST_REPEAT_SUPPRESSED" "ACTION_REJECTED" "abandonsRejectedTask"
check_demo "22" "guard-counter" "D22GuardCounterAgent" "BREAK_GUARD" "FORCED_PASS" "escalatesFromBreakGuard"
check_demo "23" "obstacle-counter" "D23ObstacleCounterAgent" "CLEAR" "SQUAD_CLEAR" "clearsObstacleFirst"
check_demo "24" "busy-avoider" "D24BusyAvoiderAgent" "OBJECT_BUSY" "VERIFY_GATE" "switchesToOtherTask"
check_demo "25" "resting-recover" "D25RestingRecoverAgent" "RESTING" "WAIT" "waitsWhileResting"
check_demo "26" "minimum-progress" "D26MinimumProgressAgent" "MINIMUM_PROGRESS" "MOVE_PROGRESS" "forcesDeliveryRoute"

printf 'minimum counter demos verified\n'
