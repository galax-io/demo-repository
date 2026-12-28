#!/usr/bin/env bash
# Keeps examples/tutorials/<lesson> equal to the code a reader has at the end of docs/tutorials/<lesson>.md, and
# examples/how-to/<guide> equal to the code of docs/how-to/<guide>.md, for every guide that links to that directory.
# The page is the source: a `scala`, `yaml`, `json`, `hocon` or `csv` block goes into the file that the line before it names, as in
# scripts/tutorial.sh, and a later block replaces an earlier one.
#
#   lesson-code.sh            compare, exit 1 when a lesson and its directory differ
#   lesson-code.sh --write    rewrite the directories from the pages
set -uo pipefail

cd "${LESSONS_ROOT:-$(dirname "${BASH_SOURCE[0]}")/..}" || exit 2

readonly pages=docs/tutorials
readonly code=examples/tutorials
readonly guides=docs/how-to
readonly guide_code=examples/how-to

# A lesson that continues another one starts with its files.
before() {
  case $1 in
    requirements) echo checkout ;;
    har) echo postman ;;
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
mkdir -p "$work/lessons" "$work/guides"

for page in "$pages"/*.md; do
  lesson=$(basename "$page" .md)
  previous=$(before "$lesson")
  [ -z "$previous" ] || extract "$pages/$previous.md" "$work/lessons/$lesson"
  extract "$page" "$work/lessons/$lesson"
done

for page in "$guides"/*.md; do
  guide=$(basename "$page" .md)
  if grep -qF "$guide_code/$guide" "$page" 2>/dev/null; then extract "$page" "$work/guides/$guide"; fi
done

[ -n "$(ls "$work/lessons")" ] || {
  echo "lesson-code: no code in $pages" >&2
  exit 2
}

if [ "${1:-}" = --write ]; then
  rm -rf "${code:?}"/*/ "${guide_code:?}"/*/
  mkdir -p "$code" "$guide_code"
  cp -R "$work/lessons/." "$code/"
  cp -R "$work/guides/." "$guide_code/"
  echo "lesson-code: wrote $(ls "$work/lessons" | wc -l | tr -d ' ') lessons and $(ls "$work/guides" | wc -l | tr -d ' ') guides"
  exit 0
fi

diff -r --exclude=README.md "$work/lessons" "$code" || {
  echo "lesson-code: $code differs from $pages, run scripts/lesson-code.sh --write" >&2
  exit 1
}
mkdir -p "$guide_code"
diff -r --exclude=README.md "$work/guides" "$guide_code" || {
  echo "lesson-code: $guide_code differs from $guides, run scripts/lesson-code.sh --write" >&2
  exit 1
}
echo "lesson-code: every lesson and guide has its code"
