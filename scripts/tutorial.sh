#!/usr/bin/env bash
# Follows a tutorial the way a reader does: runs every `bash` block of the page in order, in one shell, in an
# empty directory with an empty home directory, and checks that each `text` block shows what the command
# before it printed.
# Numbers, times, commit hashes, generated order fields and directories differ from run to run, so they are left out of the comparison.
#
#   tutorial.sh docs/tutorials/first-report.md
set -uo pipefail

page=$(realpath "${1:?tutorial page}") || exit 2
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir -p "$work/steps" "$work/home" "$work/reader"

awk -v dir="$work/steps" '
  /^```/ && inside { close(file); inside = 0; next }
  /^```bash$/ { step++; file = sprintf("%s/%02d.sh", dir, step); inside = 1; next }
  /^```text$/ { file = sprintf("%s/%02d.txt", dir, step); inside = 1; next }
  /^```/ { file = "/dev/null"; inside = 1; next }
  inside { print > file }
' "$page"

steps=("$work"/steps/*.sh)
[ -f "${steps[0]}" ] || {
  echo "no bash blocks in $1" >&2
  exit 2
}

normalize() {
  sed -E \
    -e $'s/\x1b\\[[0-9;]*[A-Za-z]//g' -e $'s/\r//g' \
    -e 's#(^|[[:space:]])/([^[:space:]]*/)?#\1/#g' \
    -e 's/commit [0-9a-f]+/commit #/' \
    -e 's/[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}/#/g' -e 's/sku-[[:alnum:]]{10}/sku-#/g' \
    -e 's/[0-9]+(\.[0-9]+)*/#/g' -e 's/#ms/#s/g' \
    -e 's/[[:space:]]+/ /g' -e 's/^ //' -e 's/ $//'
}

{
  echo 'set -e; exec 3>&1'
  for step in "${steps[@]}"; do
    echo "exec > >(tee '${step%.sh}.out' >&3) 2>&1"
    echo "source '$step'"
  done
} >"$work/run.sh"

export DOCKER_CONFIG=${DOCKER_CONFIG:-$HOME/.docker}
(cd "$work/reader" && HOME=$work/home bash "$work/run.sh" </dev/null)
status=$?
sleep 1

[ "$status" -eq 0 ] || {
  echo "FAILED: a command of $1 ended with $status; what it started is still running" >&2
  exit 1
}

problems=0
for expected in "$work"/steps/*.txt; do
  [ -f "$expected" ] || continue
  while IFS= read -r line; do
    [ -n "$line" ] || continue
    normalize <"${expected%.txt}.out" | grep -qxF -- "$line" || {
      echo "NOT PRINTED by step $(basename "$expected" .txt): $line" >&2
      problems=1
    }
  done < <(normalize <"$expected")
done
[ "$problems" -eq 0 ] && echo "OK: $1, ${#steps[@]} steps"
exit "$problems"
