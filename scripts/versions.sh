#!/usr/bin/env bash
# Keeps the table of docs/reference/versions.md equal to the versions the project is built and tested with.
# The build files are the source: project/, build.sbt, schema-registry-sbt2/, the compose files and the two projects in
# examples/.
#
#   versions.sh            compare, exit 1 when the table differs, or when an example uses another version
#   versions.sh --write    rewrite the table between its markers
set -uo pipefail

cd "${VERSIONS_ROOT:-$(dirname "${BASH_SOURCE[0]}")/..}" || exit 2

readonly page=docs/reference/versions.md
readonly begin='<!-- versions: begin -->'
readonly end='<!-- versions: end -->'
problems=0

# find_version <name> <file> <extended regular expression with one group>
find_version() {
  local found
  found=$(sed -nE "s~.*$3.*~\\1~p" "$2" | sort -u)
  [ -n "$found" ] && [ "$(wc -l <<<"$found")" -eq 1 ] || {
    echo "versions: no single version of $1 in $2" >&2
    exit 2
  }
  echo "$found"
}

library() { find_version "$1" project/Dependencies.scala "\"$1\" *% *\"([0-9][^\"]*)\""; }
plugin() { find_version "$1" project/plugins.sbt "\"$1\" *% *\"([0-9][^\"]*)\""; }
image() { find_version "$1" "$2" "image: *galaxioteam/$1:([^ ]+)"; }
maven() { find_version "$1" examples/java-maven/pom.xml "<$1>([^<]+)</$1>"; }
gradle() { find_version "$1" examples/kotlin-gradle/build.gradle.kts "$2"; }

same() {
  [ "$2" = "$3" ] || {
    echo "versions: $1 is $2 in project/ and $3 in $4" >&2
    problems=1
  }
}

gatling=$(find_version Gatling project/Dependencies.scala '\.map\(_ % "([0-9.]+)"') || exit 2
picatinny=$(library gatling-picatinny) || exit 2
jdbc=$(library gatling-jdbc-plugin) || exit 2
kafka=$(library gatling-kafka-plugin) || exit 2
amqp=$(library gatling-amqp-plugin) || exit 2
registry=$(find_version sbt-schema-registry-plugin schema-registry-sbt2/project/plugins.sbt \
  '"sbt-schema-registry-plugin" *% *"([0-9][^"]*)"') || exit 2
gatling_sbt=$(plugin gatling-sbt) || exit 2
sbt=$(find_version sbt project/build.properties 'sbt\.version=([0-9.]+)') || exit 2
scala=$(find_version Scala build.sbt 'scalaVersion *:= *"([0-9.]+)"') || exit 2
gatling_maven=$(maven gatling.maven.plugin.version) || exit 2
gatling_gradle=$(gradle io.gatling.gradle 'id\("io\.gatling\.gradle"\) version "([0-9.]+)"') || exit 2
image_sbt=$(image gatling-sbt-runtime docker-compose.yml) || exit 2
image_maven=$(image gatling-maven-runtime scripts/docker-compose.new-project.yml) || exit 2
image_gradle=$(image gatling-gradle-runtime scripts/docker-compose.new-project.yml) || exit 2

for pair in "gatling.version $gatling" "picatinny.version $picatinny" "gatling.jdbc.version $jdbc" \
  "gatling.kafka.version $kafka" "gatling.amqp.version $amqp"; do
  read -r name version <<<"$pair"
  other=$(maven "$name") || exit 2
  same "$name" "$version" "$other" examples/java-maven
done
for pair in "gatling-test-framework $gatling" "gatling-picatinny_2.13 $picatinny" "gatling-jdbc-plugin_2.13 $jdbc" \
  "gatling-kafka-plugin_2.13 $kafka" "gatling-amqp-plugin_2.13 $amqp"; do
  read -r name version <<<"$pair"
  other=$(gradle "$name" ":$name:([0-9][^\"]*)\"") || exit 2
  same "$name" "$version" "$other" examples/kotlin-gradle
done

table() {
  cat <<TABLE
$begin

| Galaxio | What it is |
| --- | --- |
| \`gatling-picatinny\` \`$picatinny\` | feeders, configuration, transactions, load profiles, requirements |
| \`gatling-jdbc-plugin\` \`$jdbc\` | databases |
| \`gatling-kafka-plugin\` \`$kafka\` | Kafka |
| \`gatling-amqp-plugin\` \`$amqp\` | RabbitMQ |
| \`sbt-schema-registry-plugin\` \`$registry\` | Avro schemas, in the \`sbt\` 2 build of \`schema-registry-sbt2/\` |
| \`galaxioteam/gatling-sbt-runtime:$image_sbt\` | image that runs an \`sbt\` project |
| \`galaxioteam/gatling-maven-runtime:$image_maven\` | image that runs a Maven project |
| \`galaxioteam/gatling-gradle-runtime:$image_gradle\` | image that runs a Gradle project |

| Gatling and build tools | What it is |
| --- | --- |
| Gatling \`$gatling\` | the load-testing tool |
| \`gatling-sbt\` \`$gatling_sbt\` | Gatling in an \`sbt\` build |
| \`gatling-maven-plugin\` \`$gatling_maven\` | Gatling in a Maven build |
| \`io.gatling.gradle\` \`$gatling_gradle\` | Gatling in a Gradle build |
| \`sbt\` \`$sbt\`, Scala \`$scala\` | the build of this project |

$end
TABLE
}

current=$(sed -n "/^$begin\$/,/^$end\$/p" "$page")
[ -n "$current" ] || {
  echo "versions: no table in $page" >&2
  exit 2
}

if [ "${1:-}" = --write ]; then
  written=$(mktemp)
  {
    sed "/^$begin\$/,\$d" "$page"
    table
    sed "1,/^$end\$/d" "$page"
  } >"$written"
  cat "$written" >"$page"
  rm -f "$written"
elif ! diff <(echo "$current") <(table); then
  echo "versions: $page differs from the build, run scripts/versions.sh --write" >&2
  problems=1
fi
[ "$problems" -eq 0 ] && echo "versions: the table and the examples have the versions of the build"
exit "$problems"
