#!/usr/bin/env bash
#
# lesson-code_test.sh — tests for scripts/lesson-code.sh.
#
# Hermetic: every case works on small pages in a temporary directory.

set -uo pipefail

script="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/lesson-code.sh"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
export LESSONS_ROOT=$tmp
failed=0

expect() {
  local name=$1 want=$2 got
  shift 2
  "$@" >"$tmp/out" 2>&1
  got=$?
  if [ "$got" -eq "$want" ]; then
    echo "ok   $name"
  else
    echo "FAIL $name: exit $got, expected $want"
    cat "$tmp/out"
    failed=1
  fi
}

block() {
  printf 'We create `%s`:\n\n```%s\n%s\n```\n\n' "$1" "${1##*.}" "$2"
}

mkdir -p "$tmp/docs/tutorials"
{
  block src/A.scala first
  block src/A.scala second
  printf '```text\nnot a file\n```\n'
} >"$tmp/docs/tutorials/checkout.md"
{
  block src/b/B.yaml third
  block src/b/C.json fourth
  printf 'We replace `project/D.sbt`:\n\n```scala\nfifth\n```\n\n'
  printf 'We create `.github/workflows/e.yml`:\n\n```yaml\nsixth\n```\n\n'
} >"$tmp/docs/tutorials/requirements.md"
echo "no code here" >"$tmp/docs/tutorials/setup.md"

mkdir -p "$tmp/docs/how-to"
{
  block src/G.scala guide
  echo 'The code is in `examples/how-to/replies`.'
} >"$tmp/docs/how-to/replies.md"
block src/H.scala loose >"$tmp/docs/how-to/other.md"

expect "a lesson without a directory fails" 1 bash "$script"
expect "the directories are written" 0 bash "$script" --write
expect "written directories pass" 0 bash "$script"
expect "a later block replaces an earlier one" 0 grep -qx second "$tmp/examples/tutorials/checkout/src/A.scala"
expect "a lesson keeps the files of the one it continues" 0 test -f "$tmp/examples/tutorials/requirements/src/A.scala"
expect "a json block goes into its file" 0 grep -qx fourth "$tmp/examples/tutorials/requirements/src/b/C.json"
expect "a build file is written as well" 0 grep -qx fifth "$tmp/examples/tutorials/requirements/project/D.sbt"
expect "a workflow is written as well" 0 grep -qx sixth "$tmp/examples/tutorials/requirements/.github/workflows/e.yml"
expect "a page without code gets no directory" 1 test -e "$tmp/examples/tutorials/setup"

echo "changed by hand" >"$tmp/examples/tutorials/checkout/src/A.scala"
expect "a changed file fails" 1 bash "$script"
bash "$script" --write >/dev/null
echo "extra" >"$tmp/examples/tutorials/checkout/src/C.scala"
expect "a file no page names fails" 1 bash "$script"

bash "$script" --write >/dev/null
expect "a guide that names its directory gets one" 0 grep -qx guide "$tmp/examples/how-to/replies/src/G.scala"
expect "a guide that names none gets none" 1 test -e "$tmp/examples/how-to/other"
echo "changed by hand" >"$tmp/examples/how-to/replies/src/G.scala"
expect "a changed file of a guide fails" 1 bash "$script"

exit "$failed"
