#!/usr/bin/env bash
# Keeps examples/tutorials/<lesson> equal to the code a reader has at the end of docs/tutorials/<lesson>.md.
# The page is the source: a `scala`, `yaml`, `json`, `hocon` or `csv` block goes into the file that the line before it names, as in
# scripts/tutorial.sh, and a later block replaces an earlier one.
#
#   lesson-code.sh            compare, exit 1 when a lesson and its directory differ
#   lesson-code.sh --write    rewrite the directories from the pages
set -uo pipefail

cd "${LESSONS_ROOT:-$(dirname "${BASH_SOURCE[0]}")/..}" || exit 2

readonly pages=docs/tutorials
readonly code=examples/tutorials

# A lesson that continues another one starts with its files.
before() {
  case $1 in
    requirements) echo checkout ;;
  esac
}

extract() {
  awk -v root="$2" '
    /^```/ && inside { close(file); inside = 0; next }
    /^```(scala|yaml|json|hocon|csv)$/ && match(line, /`[^`]+\.(scala|sbt|ya?ml|json|avsc|csv|conf)`/) {
      file = root "/" substr(line, RSTART + 1, RLENGTH - 2)
      dir = file
      sub(/\/[^\/]*$/, "", dir)
      system("mkdir -p \"" dir "\"")
      printf "" > file
      inside = 1
      next
    }
    /^```/ { file = "/dev/null"; inside = 1; next }
    inside { print > file; next }
    NF { line = $0 }
  ' "$1"
}

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir -p "$work/lessons"

for page in "$pages"/*.md; do
  lesson=$(basename "$page" .md)
  # The code of this lesson is wrong on purpose: it is there to be reviewed, not copied.
  [ "$lesson" != agent-review ] || continue
  previous=$(before "$lesson")
  [ -z "$previous" ] || extract "$pages/$previous.md" "$work/lessons/$lesson"
  extract "$page" "$work/lessons/$lesson"
done

[ -n "$(ls "$work/lessons")" ] || {
  echo "lesson-code: no code in $pages" >&2
  exit 2
}

if [ "${1:-}" = --write ]; then
  rm -rf "${code:?}"/*/
  mkdir -p "$code"
  cp -R "$work/lessons/." "$code/"
  echo "lesson-code: wrote $(ls "$work/lessons" | wc -l | tr -d ' ') lessons"
  exit 0
fi

diff -r --exclude=README.md "$work/lessons" "$code" || {
  echo "lesson-code: $code differs from $pages, run scripts/lesson-code.sh --write" >&2
  exit 1
}
echo "lesson-code: every lesson has its code"
