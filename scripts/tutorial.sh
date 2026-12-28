#!/usr/bin/env bash
# Follows a tutorial the way a reader does: runs every `bash` block of the given pages in order, in one shell, in an
# empty directory with an empty home directory, and checks that each `text` block shows what the command
# before it printed. A `scala`, `yaml`, `json`, `hocon` or `csv` block goes into the file that the line before it names,
# as in: We create `src/A.scala`:
# A step may fail only when the next one is `echo $?`: then it has to fail.
# Follows a page up to the first step that needs an account: a `bash` block with a `gh` or `claude` command.
# A lesson after the setup runs on the last commit of this checkout, not on the published main: a change of the project and
# of its lesson is checked together.
# Simulations without assertions end with 0 even when requests fail, so a failed request in a report fails the run,
# except in a step that has to fail.
# Numbers, times, commit hashes, generated order fields and directories differ from run to run, so they are left out of the comparison.
#
#   tutorial.sh docs/tutorials/first-report.md
#   tutorial.sh docs/tutorials/setup.md docs/tutorials/jdbc.md    # a lesson after the setup it needs
set -uo pipefail

: "${1:?tutorial page}"
for page in "$@"; do
  [ -f "$page" ] || {
    echo "no such page: $page" >&2
    exit 2
  }
done
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir -p "$work/steps" "$work/home" "$work/reader"

awk -v dir="$work/steps" '
  /^```/ && inside { if (source) print "END_OF_FILE" > file; close(file); inside = 0; source = ""; next }
  /^```bash$/ { step++; file = sprintf("%s/%02d.sh", dir, step); inside = 1; next }
  /^```text$/ { file = sprintf("%s/%02d.txt", dir, step); inside = 1; next }
  /^```(scala|yaml|json|hocon|csv)$/ && match(before, /`[^`]+\.(scala|sbt|ya?ml|json|avsc|csv|har|conf)`/) {
    source = substr(before, RSTART + 1, RLENGTH - 2)
    step++; file = sprintf("%s/%02d.sh", dir, step); inside = 1
    printf "mkdir -p \"$(dirname %s)\"\ncat > %s <<\"END_OF_FILE\"\n", source, source > file
    next
  }
  /^```/ { file = "/dev/null"; inside = 1; next }
  inside { print > file; next }
  NF { before = $0 }
' "$@"

account=$(grep -lE '^(gh|claude) ' "$work"/steps/*.sh 2>/dev/null | head -1)
if [ -n "$account" ]; then
  echo "followed up to: $(grep -m1 -E '^(gh|claude) ' "$account")"
  for file in "$work"/steps/*; do
    [[ ${file%.*} < ${account%.*} ]] || rm -f "$file"
  done
fi

steps=("$work"/steps/*.sh)
[ -f "${steps[0]}" ] || {
  echo "no bash blocks in $*" >&2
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
  for i in "${!steps[@]}"; do
    step=${steps[i]}
    next=${steps[i + 1]:-/dev/null}
    echo "exec > >(tee '${step%.sh}.out' >&3) 2>&1"
    if [ "$(cat "$next")" = 'echo $?' ]; then
      echo "set +e; source '$step'; status=\$?; set -e"
      echo "[ \$status -ne 0 ] || { echo 'this step had to fail'; exit 1; }"
    elif [ "$(cat "$step")" = 'echo $?' ]; then
      echo "echo \$status"
    else
      echo "source '$step'"
    fi
  done
} >"$work/run.sh"

export GIT_AUTHOR_NAME=reader GIT_AUTHOR_EMAIL=reader@example.com GIT_COMMITTER_NAME=reader GIT_COMMITTER_EMAIL=reader@example.com
export DOCKER_CONFIG=${DOCKER_CONFIG:-$HOME/.docker}
case " $* " in
  *setup.md*)
    checkout=$(git rev-parse --show-toplevel)
    export GIT_CONFIG_COUNT=1 GIT_CONFIG_KEY_0="url.file://$checkout.insteadOf"
    export GIT_CONFIG_VALUE_0=https://github.com/galax-io/demo-repository.git
    ;;
esac
(cd "$work/reader" && HOME=$work/home bash "$work/run.sh" </dev/null)
status=$?
sleep 1

[ "$status" -eq 0 ] || {
  echo "FAILED: a command of $* ended with $status; what it started is still running" >&2
  exit 1
}

problems=0
for expected in "$work"/steps/*.txt; do
  [ -f "$expected" ] || continue
  # Not grep -q: it stops at the first match, and under pipefail the broken pipe would count as "not found".
  while IFS= read -r line; do
    [ -n "$line" ] || continue
    normalize <"${expected%.txt}.out" | grep -xF -- "$line" >/dev/null || {
      echo "NOT PRINTED by step $(basename "$expected" .txt): $line" >&2
      problems=1
    }
  done < <(normalize <"$expected")
done
for printed in "$work"/steps/*.out; do
  next=$(printf '%s/%02d.sh' "$work/steps" $((10#$(basename "$printed" .out) + 1)))
  [ "$(cat "$next" 2>/dev/null)" != 'echo $?' ] || continue
  failed=$(sed $'s/\x1b\\[[0-9;]*[A-Za-z]//g' "$printed" | grep -E '^> request count +\|.*\| +[1-9][0-9]* *$')
  [ -z "$failed" ] || {
    echo "FAILED REQUESTS in step $(basename "$printed" .out): $failed" >&2
    problems=1
  }
done
[ "$problems" -eq 0 ] && echo "OK: $*, ${#steps[@]} steps"
exit "$problems"
