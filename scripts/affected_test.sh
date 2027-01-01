#!/usr/bin/env bash
# Tests of affected.sh: a repository of its own with the pages, the lesson code and the build files of this one; every
# case commits a change to it and reads what the script chooses.
set -uo pipefail

here=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT

pass=0
fail=0
ok() {
  printf '  ✓ %s\n' "$1"
  pass=$((pass + 1))
}
bad() {
  printf '  ✗ %s\n     %s\n' "$1" "$2"
  fail=$((fail + 1))
}

export GIT_AUTHOR_NAME=test GIT_AUTHOR_EMAIL=test@example.com GIT_COMMITTER_NAME=test GIT_COMMITTER_EMAIL=test@example.com

mkdir -p "$tmp/repo/scripts" "$tmp/repo/project" "$tmp/repo/docs" "$tmp/repo/examples"
cd "$here/.." || exit 2
cp scripts/affected.sh scripts/new-project.sh "$tmp/repo/scripts/" 2>/dev/null
cp project/Dependencies.scala project/plugins.sbt "$tmp/repo/project/"
mkdir -p "$tmp/repo/schema-registry-sbt2/project"
cp schema-registry-sbt2/project/plugins.sbt "$tmp/repo/schema-registry-sbt2/project/"
cp -R docs/tutorials docs/how-to "$tmp/repo/docs/"
cp -R examples/tutorials examples/how-to "$tmp/repo/examples/"
cd "$tmp/repo" || exit 2
git init -q .
git add -A
git commit -qm base
base=$(git rev-parse HEAD)

# choose <file>...: the choice for a commit that adds a line to every file
choose() {
  local file
  git reset -q --hard "$base"
  for file; do
    mkdir -p "$(dirname "$file")"
    echo '# changed' >>"$file"
  done
  commit_and_choose
}
# bump <file> <name>: the choice for a new version of one dependency
bump() {
  git reset -q --hard "$base"
  sed -i.bak -E "s/(\"$2\" *% *\")[^\"]+\"/\19.9.9\"/" "$1" && rm "$1.bak"
  commit_and_choose
}
commit_and_choose() {
  git add -A
  git commit -qm change
  out=$(bash scripts/affected.sh "$base" 2>&1) || out="exit $?: $out"
}
value() { sed -n "s/^$1=//p" <<<"$out"; }
runs() { value tutorials | jq -r 'join("; ")' 2>/dev/null; }

# expect <name> <canary> <examples> <pipelines> <runs> <templates>
expect() {
  local got want
  want="canary=$2 examples=$3 pipelines=$4 tutorials=[$5] templates=[$6]"
  got="canary=$(value canary) examples=$(value examples) pipelines=$(value pipelines) tutorials=[$(runs)] templates=[$(value templates | jq -r 'join(" ")' 2>/dev/null)]"
  if [ "$got" = "$want" ]; then ok "$1"; else bad "$1" "want $want
     got  $got
     ${out//$'\n'/ | }"; fi
}

readonly first='first-report openapi; first-report postman har; first-report ci; first-report agent; first-report own-template'
readonly setup='setup jdbc; setup kafka; setup how-to/jdbc-operations; setup how-to/kafka-replies how-to/kafka-avro; setup amqp; setup checkout requirements; setup limit'
readonly templates='scala-sbt scala-gradle java-maven java-gradle kotlin-maven kotlin-gradle openapi-example'
everything() { expect "$1" true true true "$first; $setup" "$templates"; }
nothing() { expect "$1" false false false "" ""; }

out=$(bash scripts/affected.sh 2>&1)
everything "a run that is not of a pull request runs everything"
out=$(bash scripts/affected.sh "" 2>&1)
everything "an empty base runs everything"
out=$(bash scripts/affected.sh no-such-commit 2>&1)
everything "a base that cannot be read runs everything"

choose README.md docs/explanation/anti-patterns.md docs/reference/versions.md AGENTS.md .github/workflows/format.yml scripts/affected_test.sh
nothing "text and checks that always run choose nothing"

choose schema-registry-sbt2/build.sbt
expect "the project that publishes the schema runs the canary and the Avro guide" true false false "setup how-to/kafka-replies how-to/kafka-avro" ""
choose schema-registry-sbt2/project/build.properties
expect "its sbt runs the canary and the Avro guide" true false false "setup how-to/kafka-replies how-to/kafka-avro" ""

choose docs/tutorials/kafka.md
expect "a lesson page runs its lesson" false false false "setup kafka" ""
choose examples/tutorials/requirements/src/test/scala/X.scala
expect "the code of a lesson runs its lesson" false false false "setup checkout requirements" ""
choose docs/tutorials/setup.md
expect "the setup page runs every lesson after it" false false false "$setup" ""
choose docs/tutorials/first-report.md
expect "the first report runs every lesson after it" false false false "$first" ""
choose examples/tutorials/openapi/src/test/scala/X.scala
expect "the OpenAPI code runs its lesson and its project" false false false "first-report openapi" "openapi-example"
choose examples/tutorials/own-template/team-templates/galaxio-pack.yaml
expect "the pack of the own-template lesson runs its lesson" false false false "first-report own-template" ""
choose docs/tutorials/ci.md
expect "the CI lesson runs the pipelines too" false false true "first-report ci" ""
choose docs/how-to/run-in-ci.md
expect "the CI guide runs the pipelines" false false true "" ""
choose docs/how-to/kafka-avro.md
expect "a guide with code runs its pages" false false false "setup how-to/kafka-replies how-to/kafka-avro" ""
choose docs/how-to/canary.md
nothing "a guide that no run follows chooses nothing"
choose docs/tutorials/new-lesson.md
everything "a lesson that no run follows runs everything"

choose src/test/scala/org/galaxio/performance/demo/showcase/feeders/OrderFeeder.scala
expect "a source of the demo project runs the canary and the lessons on it" true false false "$setup" ""
choose stand/wiremock/mappings/vault.json
expect "a stub of MixedLoad runs the canary" true false false "" ""
choose stand/catalog/mappings/stock.json
expect "the service with a limit runs its lesson" false false false "setup limit" ""
choose examples/java-maven/pom.xml
expect "an example runs the examples" false true false "" ""

bump project/Dependencies.scala gatling-kafka-plugin
expect "a new Kafka plugin runs the canary, the examples and its lessons" true true false "setup kafka; setup how-to/kafka-replies how-to/kafka-avro" ""
bump project/Dependencies.scala gatling-jdbc-plugin
expect "a new JDBC plugin runs its lessons" true true false "setup jdbc; setup how-to/jdbc-operations" ""
bump project/Dependencies.scala gatling-amqp-plugin
expect "a new AMQP plugin runs its lesson" true true false "setup amqp" ""
bump project/Dependencies.scala gatling-picatinny
expect "a new Picatinny runs every lesson of the demo project" true true false "$setup" ""
bump schema-registry-sbt2/project/plugins.sbt sbt-schema-registry-plugin
expect "a new schema registry plugin runs the Avro guide" true true false "setup how-to/kafka-replies how-to/kafka-avro" ""
bump project/plugins.sbt gatling-sbt
everything "a new sbt plugin of another owner runs everything"
bump project/Dependencies.scala postgresql
everything "a new dependency of another owner runs everything"
# edit <file> <sed expression>: the choice for an edit of one line
edit() {
  git reset -q --hard "$base"
  sed -i.bak -E "$2" "$1" && rm "$1.bak"
  commit_and_choose
}
edit project/Dependencies.scala 's/("gatling-kafka-plugin" % "[^"]+")/\1 exclude("org.apache.kafka", "kafka-clients")/'
everything "a library line with more than a new version runs everything"
edit schema-registry-sbt2/project/plugins.sbt '/sbt-schema-registry-plugin/a addSbtPlugin("org.galaxio" % "gatling-picatinny" % "1.0.0")'
everything "a new line of a Galaxio library runs everything"

for file in docker-compose.yml build.sbt project/build.properties src/test/resources/simulation.conf \
  scripts/affected.sh scripts/tutorial.sh .github/workflows/canary.yml somewhere/new.txt; do
  choose "$file"
  everything "$file runs everything"
done

cd "$here/.." || exit 2
out=$(bash scripts/affected.sh)
listed=$(value tutorials | jq -r '.[]')
for page in docs/tutorials/*.md; do
  grep -q '^```bash$' "$page" || continue
  name=$(basename "$page" .md)
  grep -qE "(^| )$name( |\$)" <<<"$listed" || bad "every lesson with commands is in a run" "$name is in none"
done
for code in examples/how-to/*/; do
  name=how-to/$(basename "$code")
  grep -qE "(^| )$name( |\$)" <<<"$listed" || bad "every guide with code is in a run" "$name is in none"
done
for library in amqp jdbc kafka; do
  cd "$tmp/repo" || exit 2
  bump project/Dependencies.scala "gatling-$library-plugin"
  for code in examples/tutorials/*/ examples/how-to/*/; do
    grep -rqE "org\.galaxio\.gatling\.(javaapi\.)?$library\b" "$code" || continue
    name=$(basename "$code")
    [[ $code != examples/how-to/* ]] || name=how-to/$name
    if grep -qE "(^| )$name( |;|\$)" <<<"$(runs)"; then
      ok "the $library plugin reaches $name, which imports it"
    else
      bad "the $library plugin reaches $name, which imports it" "$(runs)"
    fi
  done
done

printf '\n%s passed, %s failed\n' "$pass" "$fail"
[ "$fail" -eq 0 ]
