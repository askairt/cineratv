#!/usr/bin/env bash
# Tests for scripts/release-version.sh.
#
# Runs the script against throwaway git repositories under a temporary
# directory, so it never touches this repository's tags or working tree.
# Exits non-zero and prints a summary when any assertion fails.

set -uo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SCRIPT="$SCRIPT_DIR/release-version.sh"

if [ ! -f "$SCRIPT" ]; then
  echo "release-version.sh not found next to the test script: $SCRIPT" >&2
  exit 1
fi

TMP_ROOT="$(mktemp -d)"
trap 'rm -rf "$TMP_ROOT"' EXIT

PASSED=0
FAILED=0
FAILED_NAMES=()
CURRENT_TEST="setup"

# Fixed UTC instants used as NOW_EPOCH so the auto-generated versions are
# deterministic regardless of when the tests run.
EPOCH_2026_12_25_0000=1798156800 # 2026-12-25 00:00 UTC
EPOCH_2026_12_25_0022=1798158120 # 2026-12-25 00:22 UTC
EPOCH_2026_12_31_2359=1798761540 # 2026-12-31 23:59 UTC

begin_test() {
  CURRENT_TEST="$1"
  printf '\n== %s\n' "$CURRENT_TEST"
}

pass() {
  PASSED=$((PASSED + 1))
  printf '  ok   %s\n' "$1"
}

fail() {
  FAILED=$((FAILED + 1))
  FAILED_NAMES+=("$CURRENT_TEST: $1")
  printf '  FAIL %s\n' "$1"
  if [ -n "${2:-}" ]; then
    printf '       %s\n' "$2"
  fi
}

assert_eq() {
  local desc="$1" expected="$2" actual="$3"
  if [ "$expected" = "$actual" ]; then
    pass "$desc"
  else
    fail "$desc" "expected [$expected], got [$actual]"
  fi
}

assert_contains() {
  local desc="$1" needle="$2" haystack="$3"
  if [[ "$haystack" == *"$needle"* ]]; then
    pass "$desc"
  else
    fail "$desc" "expected to contain [$needle], got [$haystack]"
  fi
}

# make_repo <name> — create a temporary git repository with one empty commit.
make_repo() {
  local name="$1" dir
  dir="$TMP_ROOT/$name"
  rm -rf "$dir"
  mkdir -p "$dir"
  git -C "$dir" init -q -b main
  git -C "$dir" config user.name "Cinera CI Test"
  git -C "$dir" config user.email "ci-test@example.com"
  git -C "$dir" config commit.gpgsign false
  git -C "$dir" config tag.gpgsign false
  git -C "$dir" commit -q --allow-empty -m "initial"
  printf '%s\n' "$dir"
}

add_tag() {
  git -C "$1" tag "$2"
}

RUN_ID=0
OUT_PATH=""
new_out() {
  RUN_ID=$((RUN_ID + 1))
  OUT_PATH="$TMP_ROOT/output.$RUN_ID"
  rm -f "$OUT_PATH"
}

# run_script <repo> <github_output_path|""> [VAR=value ...]
# Sets RUN_STATUS, RUN_STDOUT, RUN_STDERR and RUN_OUTPUT.
run_script() {
  local repo="$1" gh_output="$2"
  shift 2
  local stdout_file stderr_file assignment
  stdout_file="$(mktemp "$TMP_ROOT/stdout.XXXXXX")"
  stderr_file="$(mktemp "$TMP_ROOT/stderr.XXXXXX")"
  (
    cd "$repo" || exit 99
    unset GITHUB_OUTPUT EVENT_NAME REF_NAME INPUT_VERSION NOW_EPOCH
    if [ -n "$gh_output" ]; then
      export GITHUB_OUTPUT="$gh_output"
    fi
    for assignment in "$@"; do
      export "$assignment"
    done
    bash "$SCRIPT"
  ) >"$stdout_file" 2>"$stderr_file"
  RUN_STATUS=$?
  RUN_STDOUT="$(cat "$stdout_file")"
  RUN_STDERR="$(cat "$stderr_file")"
  RUN_OUTPUT=""
  if [ -n "$gh_output" ] && [ -f "$gh_output" ]; then
    RUN_OUTPUT="$(cat "$gh_output")"
  fi
  rm -f "$stdout_file" "$stderr_file"
}

# assert_success_output <version> <version_code> <tag>
assert_success_output() {
  local version="$1" version_code="$2" tag="$3" expected
  expected="$(printf 'version=%s\nversion_code=%s\ntag=%s' "$version" "$version_code" "$tag")"
  assert_eq "exits 0" "0" "$RUN_STATUS"
  assert_eq "stdout has version, version_code and tag" "$expected" "$RUN_STDOUT"
  assert_eq "stderr is empty" "" "$RUN_STDERR"
  assert_eq "GITHUB_OUTPUT has version, version_code and tag" "$expected" "$RUN_OUTPUT"
}

# assert_failure <description> <expected error text>
assert_failure() {
  local desc="$1" needle="$2"
  if [ "$RUN_STATUS" -ne 0 ]; then
    pass "$desc: exits non-zero"
  else
    fail "$desc: exits non-zero" "status was 0"
  fi
  assert_eq "$desc: prints no outputs to stdout" "" "$RUN_STDOUT"
  assert_contains "$desc: uses a GitHub ::error:: annotation" "::error::" "$RUN_STDERR"
  assert_contains "$desc: explains the problem" "$needle" "$RUN_STDERR"
  assert_eq "$desc: writes no step outputs" "" "$RUN_OUTPUT"
}

printf 'Testing %s\n' "$SCRIPT"

begin_test "tag push takes the version from the tag"
repo="$(make_repo push-tag)"
# A tag push checks out with the tag already present; the guard must only
# reject existing tags for workflow_dispatch.
add_tag "$repo" "v261225-0022"
new_out
run_script "$repo" "$OUT_PATH" EVENT_NAME=push REF_NAME=v261225-0022
assert_success_output "261225-0022" "612250022" "v261225-0022"

begin_test "manual dispatch uses custom_version, with or without a leading v"
repo="$(make_repo dispatch-custom)"
new_out
run_script "$repo" "$OUT_PATH" EVENT_NAME=workflow_dispatch INPUT_VERSION=261226-0102 REF_NAME=main
assert_success_output "261226-0102" "612260102" "v261226-0102"
new_out
run_script "$repo" "$OUT_PATH" EVENT_NAME=workflow_dispatch INPUT_VERSION=v261226-0102 REF_NAME=main
assert_success_output "261226-0102" "612260102" "v261226-0102"
# An older custom version is allowed as long as its tag does not exist yet.
add_tag "$repo" "v261225-0022"
new_out
run_script "$repo" "$OUT_PATH" EVENT_NAME=workflow_dispatch INPUT_VERSION=261224-2359 REF_NAME=main
assert_success_output "261224-2359" "612242359" "v261224-2359"

begin_test "manual dispatch without a version starts at the current UTC minute"
repo="$(make_repo dispatch-auto-empty)"
# None of these match vYYMMDD-HHMM and must be ignored.
add_tag "$repo" "v1.0.0"
add_tag "$repo" "v261224-42"
add_tag "$repo" "260101-0000"
new_out
run_script "$repo" "$OUT_PATH" EVENT_NAME=workflow_dispatch REF_NAME=main NOW_EPOCH="$EPOCH_2026_12_25_0022"
assert_success_output "261225-0022" "612250022" "v261225-0022"

begin_test "manual dispatch bumps past the newest matching tag"
repo="$(make_repo dispatch-auto-bump)"
add_tag "$repo" "v261225-0022"
# Created after the newer tag, but older by version: it must not win.
add_tag "$repo" "v261224-2359"
# Same minute as the newest tag -> next minute.
new_out
run_script "$repo" "$OUT_PATH" EVENT_NAME=workflow_dispatch REF_NAME=main NOW_EPOCH="$EPOCH_2026_12_25_0022"
assert_success_output "261225-0023" "612250023" "v261225-0023"
# Clock behind the newest tag -> still bumped past it.
new_out
run_script "$repo" "$OUT_PATH" EVENT_NAME=workflow_dispatch REF_NAME=main NOW_EPOCH="$EPOCH_2026_12_25_0000"
assert_success_output "261225-0023" "612250023" "v261225-0023"

begin_test "manual dispatch rolls over minute, hour and day when bumping"
repo="$(make_repo dispatch-auto-rollover)"
add_tag "$repo" "v261231-2359"
new_out
run_script "$repo" "$OUT_PATH" EVENT_NAME=workflow_dispatch REF_NAME=main NOW_EPOCH="$EPOCH_2026_12_31_2359"
assert_success_output "270101-0000" "701010000" "v270101-0000"

begin_test "manual dispatch bumps past a tag that is ahead of the clock"
repo="$(make_repo dispatch-auto-future)"
add_tag "$repo" "v261226-1200"
new_out
run_script "$repo" "$OUT_PATH" EVENT_NAME=workflow_dispatch REF_NAME=main NOW_EPOCH="$EPOCH_2026_12_25_0022"
assert_success_output "261226-1201" "612261201" "v261226-1201"

begin_test "manual dispatch refuses a version whose tag already exists"
repo="$(make_repo dispatch-tag-exists)"
add_tag "$repo" "v261225-0022"
new_out
run_script "$repo" "$OUT_PATH" EVENT_NAME=workflow_dispatch INPUT_VERSION=261225-0022 REF_NAME=main
assert_failure "existing tag" "Tag v261225-0022 already exists; use another custom_version"
# Another custom version is still accepted.
new_out
run_script "$repo" "$OUT_PATH" EVENT_NAME=workflow_dispatch INPUT_VERSION=261225-0023 REF_NAME=main
assert_success_output "261225-0023" "612250023" "v261225-0023"

begin_test "invalid version formats are rejected"
repo="$(make_repo invalid-format)"
for bad_tag in "v261225-22" "v2612250022" "v261225-00220" "vnot-a-version" "v1.2.3"; do
  new_out
  run_script "$repo" "$OUT_PATH" EVENT_NAME=push REF_NAME="$bad_tag"
  assert_failure "tag $bad_tag" "must be YYMMDD-HHMM"
done
new_out
run_script "$repo" "$OUT_PATH" EVENT_NAME=workflow_dispatch INPUT_VERSION=261225-002 REF_NAME=main
assert_failure "custom version 261225-002" "must be YYMMDD-HHMM"

begin_test "two-digit years before 20 are rejected and year 20 is accepted"
repo="$(make_repo year-guard)"
new_out
run_script "$repo" "$OUT_PATH" EVENT_NAME=push REF_NAME=v191231-2359
assert_failure "tag v191231-2359" "two-digit year of 20 or later"
new_out
run_script "$repo" "$OUT_PATH" EVENT_NAME=workflow_dispatch INPUT_VERSION=191231-2359 REF_NAME=main
assert_failure "custom version 191231-2359" "two-digit year of 20 or later"
new_out
run_script "$repo" "$OUT_PATH" EVENT_NAME=push REF_NAME=v200101-0000
assert_success_output "200101-0000" "1010000" "v200101-0000"

begin_test "years that overflow Android's 32-bit versionCode are rejected"
repo="$(make_repo year-overflow)"
new_out
run_script "$repo" "$OUT_PATH" EVENT_NAME=push REF_NAME=v411231-2359
assert_success_output "411231-2359" "2112312359" "v411231-2359"
new_out
run_script "$repo" "$OUT_PATH" EVENT_NAME=push REF_NAME=v421231-2359
assert_failure "tag v421231-2359" "32-bit limit"

begin_test "outputs are printed to stdout even when GITHUB_OUTPUT is unset"
repo="$(make_repo no-github-output)"
run_script "$repo" "" EVENT_NAME=push REF_NAME=v261225-0022
assert_eq "exits 0" "0" "$RUN_STATUS"
assert_eq "stdout has version, version_code and tag" \
  "$(printf 'version=261225-0022\nversion_code=612250022\ntag=v261225-0022')" \
  "$RUN_STDOUT"
assert_eq "stderr is empty" "" "$RUN_STDERR"

TOTAL=$((PASSED + FAILED))
printf '\n========================================\n'
printf 'Passed: %d / %d\n' "$PASSED" "$TOTAL"
if [ "$FAILED" -gt 0 ]; then
  printf 'Failed: %d\n' "$FAILED"
  printf '\nFailed assertions:\n'
  printf '  - %s\n' "${FAILED_NAMES[@]}"
  exit 1
fi
printf 'All release-version tests passed.\n'
