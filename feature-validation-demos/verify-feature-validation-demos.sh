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
  local strong_marker="$6"
  local dir="$ROOT/D${number}-${slug}"
  local package_dir="$dir/src/main/java/com/huawei/game/demo/official/d${number}"
  local agent="$package_dir/${class_name}.java"
  local app="$package_dir/D${number}ClientApplication.java"
  local config="$package_dir/D${number}Config.java"
  local test_file="$dir/src/test/java/com/huawei/game/demo/official/d${number}/${class_name}Test.java"

  [[ -d "$dir" ]] || fail "missing directory $dir"
  [[ -f "$dir/pom.xml" ]] || fail "missing pom.xml for D${number}"
  [[ -f "$dir/demo-metadata.yaml" ]] || fail "missing metadata for D${number}"
  [[ -f "$dir/README.md" ]] || fail "missing README for D${number}"
  [[ -f "$agent" ]] || fail "missing agent $agent"
  [[ -f "$app" ]] || fail "missing application $app"
  [[ -f "$config" ]] || fail "missing config $config"
  [[ -f "$test_file" ]] || fail "missing strategy test $test_file"

  contains "$dir/pom.xml" "official-d${number}-${slug}-java-client"
  contains "$dir/demo-metadata.yaml" "demoId: D${number}-${slug}"
  contains "$dir/demo-metadata.yaml" "$focus_a"
  contains "$dir/demo-metadata.yaml" "$focus_b"
  contains "$dir/README.md" "$focus_a"
  contains "$agent" "public final class ${class_name}"
  contains "$agent" "$focus_a"
  contains "$agent" "$focus_b"
  contains "$agent" "$strong_marker"
  contains "$test_file" "$focus_a"
}

check_demo "15" "draw-denier" "D15DrawDenierAgent" "WINDOW_CONTEST_DRAW" "RESTING" "drawCooldownUntilRound"
check_demo "16" "resource-contender" "D16ResourceContenderAgent" "CLAIM_RESOURCE" "RESOURCE_WINDOW" "resourceContestTargets"
check_demo "17" "task-contender" "D17TaskContenderAgent" "CLAIM_TASK" "TASK_WINDOW" "taskContestTargets"
check_demo "18" "gate-pressure" "D18GatePressureAgent" "VERIFY_GATE" "GATE_WINDOW" "gatePressureMode"
check_demo "19" "rush-finisher" "D19RushFinisherAgent" "RUSH_SPEED" "RUSH_PROTECT" "rushTacticUsedLocally"
check_demo "20" "grandmaster-hybrid" "D20GrandmasterHybridAgent" "SCORE_DETAIL" "WINDOW_CONTEST" "grandmasterMode"

printf 'feature validation demos verified\n'
