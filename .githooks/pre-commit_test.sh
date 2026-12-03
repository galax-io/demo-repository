#!/usr/bin/env bash
#
# pre-commit_test.sh — tests for what pre-commit does with an unformatted file of a commit.
#
# Hermetic: a repository in a temp directory, and stubs of shfmt and sbt. The shfmt stub's one rule is "no two spaces
# in a row". The sbt stub's check fails while a .scala or .sbt file has two spaces in a row, and its scalafmtOnly
# collapses the spaces of the files it is given. The hook runs as git runs it, through `git commit` with core.hooksPath.

set -uo pipefail

here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

pass=0
fail=0
check() {
  if [ "$2" = "$3" ]; then
    printf '  ✓ %s\n' "$1"
    pass=$((pass + 1))
  else
    printf '  ✗ %s\n     expected [%s], got [%s]\n' "$1" "$3" "$2"
    fail=$((fail + 1))
  fi
}

mkdir -p "$tmp/bin" "$tmp/repo/.githooks"
# shfmt -i 2 -ci [-w] <file>: prints the formatted file, or writes it; a file that says SYNTAX cannot be read
cat >"$tmp/bin/shfmt" <<'STUB'
#!/usr/bin/env bash
file="${!#}"
grep -q SYNTAX "$file" && exit 2
out="$(sed 's/  */ /g' "$file")"
case " $* " in *' -w '*) printf '%s\n' "$out" >"$file" ;; *) printf '%s\n' "$out" ;; esac
STUB
# sbt -batch scalafmtCheckAll scalafmtSbtCheck: fails while a .scala or .sbt file has two spaces in a row
# sbt -batch "scalafmtOnly <file>...": collapses the spaces of those files
cat >"$tmp/bin/sbt" <<'STUB'
#!/usr/bin/env bash
# As sbt 2 without --server: its thin client reads several commands as one, and fails.
server=0
args=()
for a in "$@"; do
  case "$a" in
    --server) server=1 ;;
    *) args+=("$a") ;;
  esac
done
set -- ${args[@]+"${args[@]}"}
if [ "$server" = 0 ] && [ "$1" = -batch ] && [ "$#" -gt 2 ]; then exit 1; fi
case "${2:-}" in
  scalafmtCheckAll)
    while IFS= read -r -d '' f; do
      grep -q '  ' "$f" && exit 1
    done < <(find . -path ./.git -prune -o \( -name '*.scala' -o -name '*.sbt' \) -print0)
    exit 0 ;;
  scalafmtOnly\ *)
    read -r -a files <<<"${2#scalafmtOnly }"
    for f in "${files[@]}"; do
      out="$(sed 's/  */ /g' "$f")"
      printf '%s\n' "$out" >"$f"
    done ;;
  *) exit 2 ;;
esac
STUB
chmod +x "$tmp/bin/shfmt" "$tmp/bin/sbt"
cp "$here/pre-commit" "$here/format-check" "$tmp/repo/.githooks/"
chmod +x "$tmp/repo/.githooks/"*
export PATH="$tmp/bin:$PATH" GIT_CONFIG_GLOBAL=/dev/null GIT_CONFIG_SYSTEM=/dev/null
cd "$tmp/repo" || exit 1
git init -q
git config user.email t@t
git config user.name t
echo 'one two' >kept.sh
printf 'maxColumn = 128\n' >.scalafmt.conf
echo 'name := "base"' >build.sbt
echo 'object Kept' >Kept.scala
git add kept.sh .scalafmt.conf build.sbt Kept.scala
git commit -qm base
git config core.hooksPath .githooks

commit() { # <git commit args...> -> exit code in $rc, output in $tmp/out
  rc=0
  git commit -qm c "$@" >"$tmp/out" 2>&1 || rc=$?
}
reset() {
  git reset -q --hard
  git clean -fdq -e .githooks
}
tracked_changes() { git status --short --untracked-files=no | tr -d '\n'; }

echo "pre-commit:"

printf 'a   b\n' >bad.sh
printf 'c   d\n' >'bad one.sh'
git add bad.sh 'bad one.sh'
commit
check "unformatted shell files: committed" "$rc" 0
check "unformatted shell: formatted in the commit" "$(git show HEAD:bad.sh 2>/dev/null)" 'a b'
check "unformatted shell, a space in its name: formatted in the commit" "$(git show 'HEAD:bad one.sh' 2>/dev/null)" 'c d'
check "unformatted shell files: the working copy is the commit" "$(tracked_changes)" ""
check "unformatted shell files: said" "$(grep -c 'bad.sh' "$tmp/out")" 1
reset

printf 'x y\n' >good.sh
git add good.sh
commit
check "formatted file: committed" "$rc" 0
check "formatted file: nothing said" "$(cat "$tmp/out")" ""
reset

printf 'p   q\n' >part.sh
git add part.sh
printf 'p   q\nnot staged\n' >part.sh
commit
check "unformatted file staged in part: refused" "$rc" 1
check "unformatted file staged in part: named" "$(grep -c '  part.sh' "$tmp/out")" 1
check "unformatted file staged in part: the index is untouched" "$(git show :part.sh)" 'p   q'
check "unformatted file staged in part: the working copy is untouched" "$(cat part.sh)" "$(printf 'p   q\nnot staged')"
reset

printf 'p q\n' >part-good.sh
git add part-good.sh
printf 'p q\nnot   staged\n' >part-good.sh
commit
check "formatted file staged in part: committed as staged" "$rc:$(git show HEAD:part-good.sh 2>/dev/null)" '0:p q'
reset

printf 'one   three\n' >kept.sh
commit -a
check "commit -a: formatted in the commit" "$rc:$(git show HEAD:kept.sh)" '0:one three'
check "commit -a: the index and the working copy are the commit" "$(tracked_changes)" ""
reset

# `git commit <path>` commits from an index of its own: what the hook adds there never reaches the repository's index.
printf 'one   four\n' >kept.sh
commit kept.sh
check "commit <path> of an unformatted file: refused" "$rc" 1
check "commit <path> of an unformatted file: the working copy is untouched" "$(cat kept.sh)" 'one   four'
reset

printf 'SYNTAX   x\n' >broken.sh
git add broken.sh
commit
check "file the formatter cannot read: refused" "$rc" 1
reset

printf 'object  Main\n' >Main.scala
git add Main.scala
commit
check "unformatted Scala: committed" "$rc" 0
check "unformatted Scala: formatted in the commit" "$(git show HEAD:Main.scala 2>/dev/null)" 'object Main'
check "unformatted Scala: the working copy is the commit" "$(tracked_changes)" ""
check "unformatted Scala: said" "$(grep -c 'Main.scala' "$tmp/out")" 1
reset

printf 'name  := "demo"\n' >build.sbt
git add build.sbt
commit
check "unformatted sbt build file: committed" "$rc" 0
check "unformatted sbt build file: formatted in the commit" "$(git show HEAD:build.sbt 2>/dev/null)" 'name := "demo"'
reset

printf 'object Good\n' >Good.scala
git add Good.scala
commit
check "formatted Scala: committed" "$rc" 0
check "formatted Scala: nothing said" "$(cat "$tmp/out")" ""
reset

printf 'object  Part\n' >Part.scala
git add Part.scala
printf 'object  Part\n// not staged\n' >Part.scala
commit
check "unformatted Scala staged in part: refused" "$rc" 1
check "unformatted Scala staged in part: named" "$(grep -c 'Part.scala' "$tmp/out")" 1
check "unformatted Scala staged in part: the index is untouched" "$(git show :Part.scala)" 'object  Part'
check "unformatted Scala staged in part: the working copy is untouched" "$(cat Part.scala)" "$(printf 'object  Part\n// not staged')"
reset

printf 'object  Outside\n' >Outside.scala
printf 'object Inside\n' >Inside.scala
git add Inside.scala
commit
check "Scala file outside the commit unformatted: refused" "$rc" 1
check "Scala file outside the commit: untouched" "$(cat Outside.scala)" 'object  Outside'
check "Scala file outside the commit: nothing else staged" "$(git diff --cached --name-only)" 'Inside.scala'
reset

printf 'object  Kept\n' >Kept.scala
commit Kept.scala
check "commit <path> of an unformatted Scala file: refused" "$rc" 1
check "commit <path> of an unformatted Scala file: the working copy is untouched" "$(cat Kept.scala)" 'object  Kept'
reset

printf 'a   b\n' >only.sh
git add only.sh
rc=0
bash .githooks/format-check --all >/dev/null 2>&1 || rc=$?
check "format-check --all, as CI runs it: refuses" "$rc" 1
check "format-check --all, as CI runs it: changes nothing" "$(cat only.sh)" 'a   b'

echo "pre-commit: $pass passed, $fail failed"
[ "$fail" = 0 ]
