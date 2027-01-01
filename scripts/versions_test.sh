#!/usr/bin/env bash
#
# versions_test.sh — tests for scripts/versions.sh.
#
# Hermetic: every case works on a copy of the build files in a temporary directory.

set -uo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
script="$root/scripts/versions.sh"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
export VERSIONS_ROOT=$tmp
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

replace() {
  sed "s/$2/$3/" "$tmp/$1" >"$tmp/changed" && mv "$tmp/changed" "$tmp/$1"
}

for file in build.sbt docker-compose.yml project/Dependencies.scala project/plugins.sbt project/build.properties \
  schema-registry-sbt2/project/plugins.sbt scripts/docker-compose.new-project.yml examples/java-maven/pom.xml examples/kotlin-gradle/build.gradle.kts; do
  mkdir -p "$tmp/$(dirname "$file")"
  cp "$root/$file" "$tmp/$file"
done
mkdir -p "$tmp/docs/reference"
printf 'before\n\n<!-- versions: begin -->\n<!-- versions: end -->\n\nafter\n' >"$tmp/docs/reference/versions.md"

expect "an empty table fails" 1 bash "$script"
expect "the table is written" 0 bash "$script" --write
expect "a written table passes" 0 bash "$script"
expect "the text around the table stays" 0 grep -qx after "$tmp/docs/reference/versions.md"

replace project/plugins.sbt '"gatling-sbt"\( *\)% "[^"]*"' '"gatling-sbt"\1% "9.9.9"'
expect "a new version in the build fails" 1 bash "$script"
expect "the new version is written" 0 bash "$script" --write
expect "the new version is in the table" 0 grep -qF '`gatling-sbt` `9.9.9`' "$tmp/docs/reference/versions.md"

replace schema-registry-sbt2/project/plugins.sbt '"sbt-schema-registry-plugin" % "[^"]*"' '"sbt-schema-registry-plugin" % "9.9.8"'
expect "a new schema registry plugin in the sbt 2 project fails" 1 bash "$script"
expect "its version is written" 0 bash "$script" --write
expect "its version is in the table" 0 grep -qF '`sbt-schema-registry-plugin` `9.9.8`' "$tmp/docs/reference/versions.md"

replace examples/java-maven/pom.xml '<picatinny.version>[^<]*' '<picatinny.version>0.0.1'
expect "an example with another version fails" 1 bash "$script"
replace project/build.properties 'sbt.version=.*' ''
expect "a version that is not found is an error" 2 bash "$script"

exit "$failed"
