#!/usr/bin/env bash
# Tests of candidate.sh without Docker: `docker` and `galaxio` are stubs, and each case has a candidate/ and runs of its own.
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

readonly version=0.0.0-candidate-0123456789012345678901234567890123456789
readonly artifact=gatling-picatinny_2.13

mkdir "$tmp/bin"
cat >"$tmp/bin/docker" <<'SH'
#!/bin/sh
for last; do :; done
printf '%s\n' "$last" >docker.log
case $last in
  *candidate-classpath.txt*)
    mkdir -p target && printf '%s\n' "$CLASSPATH" >target/candidate-classpath.txt
    ;;
  *publishM2*)
    mkdir -p "candidate/org/galaxio/$BUILT"
    touch "candidate/org/galaxio/$BUILT/${BUILT%%/*}-${BUILT##*/}.jar"
    ;;
esac
project=$(printf '%s\n' "$last" | sed -n 's/^ *cd \(target[^ ]*\) .*/\1/p')
if [ -n "$project" ]; then
  [ -w target/deps ] || exit 1
  mkdir -p "$project/target"
  echo "org.galaxio:gatling-picatinny_2.13:$RESOLVED" >"$project/target/resolved.txt"
  cp -R runs "$project/$REPORTS"
fi
SH
cat >"$tmp/bin/galaxio" <<'SH'
#!/bin/sh
case $1 in
  template)
    while [ "$1" != -d ]; do shift; done
    cp -R template/. "$2/"
    ;;
  report)
    mkdir -p "$3/js"
    cp "$3/simulation.log" "$3/js/stats.json"
    ;;
esac
SH
chmod +x "$tmp/bin/docker" "$tmp/bin/galaxio"

# stand <name> <template> <sources> <resources> <simulation>...: a candidate/ whose example has the simulations, and runs of all
stand() {
  local template=$2 sources=$3 resources=$4 example simulation
  cd "$tmp" && mkdir "$1" && cd "$1" || exit 2
  shift 4
  mkdir -p scripts "candidate/org/galaxio/$artifact/$version" runs
  cp "$here/candidate.sh" scripts/
  touch "candidate/org/galaxio/$artifact/$version/$artifact-$version.jar"
  example=candidate/examples/$template-example
  mkdir -p candidate/examples/scala-sbt-example "$example/$sources/org/galaxio/performance/picatinny/cases" "$example/$resources"/{jwtTemplates,phoneTemplates}
  echo 'libraryDependencies += "org.wiremock" % "wiremock" % "3.13.2" % Test' >candidate/examples/scala-sbt-example/build.sbt
  touch "$example/$resources"/{logback.xml,opennfr-e2e.yaml}
  echo 'object Cases // for a Simulation' >"$example/$sources/org/galaxio/performance/picatinny/cases/Cases.scala"
  for simulation; do
    echo "class $simulation extends SimulationWithTransactions {" >"$example/$sources/org/galaxio/performance/picatinny/$simulation.scala"
    run "$simulation" 5 0
  done
  mkdir -p "template/$sources/org/galaxio/performance/picatinny" "template/$resources"
  touch template/build.sbt template/build.gradle.kts
  printf '<project>\n<dependencies>\n</dependencies>\n</project>\n' >template/pom.xml
}
# run <simulation> <total> <ko>: the run of a simulation
run() {
  local out
  out=runs/$(tr '[:upper:]' '[:lower:]' <<<"$1")-20270101000000000
  mkdir -p "$out"
  echo "{\"stats\":{\"numberOfRequests\":{\"total\":$2,\"ko\":$3}}}" >"$out/simulation.log"
}
# check <name> <code> <output part> <template>
check() {
  local out rc
  out=$(PATH="$tmp/bin:$PATH" RESOLVED="${RESOLVED:-$version}" REPORTS="${REPORTS:-target/gatling}" bash scripts/candidate.sh example "$4" "$version" 2>&1)
  rc=$?
  if [ "$rc" != "$2" ]; then
    bad "$1" "exit $rc, not $2: $out"
  elif ! grep -qF -- "$3" <<<"$out"; then
    bad "$1" "no '$3' in: $out"
  else
    ok "$1"
  fi
}
scala() { stand "$1" scala-sbt src/test/scala src/test/resources Debug MaxPerformance Stability OpenNfrAssertionsE2E; }

scala green
check "every simulation of the example ran" 0 "ran 4 simulations" scala-sbt
if grep -q '\.cache/coursier' docker.log && grep -q '\.sbt/boot/' docker.log; then
  ok "the downloads of the image are used"
else
  bad "the downloads of the image are used" "$(cat docker.log)"
fi

scala no-log
rm runs/opennfr*/simulation.log
check "a simulation that left no log is named" 1 "OpenNfrAssertionsE2E" scala-sbt

scala no-run
rm -r runs/stability-*
check "a simulation that did not start is named" 1 "Stability" scala-sbt

scala failed-request
run Debug 5 1
check "a failed request is an error" 1 "debug-" scala-sbt

scala no-requests
run Debug 0 0
check "a run without requests is an error" 1 "debug-" scala-sbt

scala other-version
RESOLVED=1.31.0 check "another version of the library is an error" 1 "takes gatling-picatinny 1.31.0" scala-sbt

for file in logback.xml opennfr-e2e.yaml; do
  scala "no-$file"
  rm "candidate/examples/scala-sbt-example/src/test/resources/$file"
  check "an example without $file is an error" 1 "cannot be put into the project" scala-sbt
done

stand java java-maven src/test/java src/test/resources Debug
check "the Java example runs" 0 "ran 1 simulations" java-maven
if [ "$(grep -c wiremock target/candidate/java-maven/pom.xml)" = 1 ]; then ok "WireMock is added to pom.xml"; else bad "WireMock is added to pom.xml" "$(cat target/candidate/java-maven/pom.xml)"; fi

stand java-no-templates java-maven src/test/java src/test/resources Debug
rm -r candidate/examples/java-maven-example/src/test/resources/jwtTemplates
check "a Java example without its templates is an error" 1 "cannot be put into the project" java-maven

stand java-no-dependencies java-maven src/test/java src/test/resources Debug
echo '<project></project>' >template/pom.xml
check "a pom.xml without dependencies is an error" 1 "cannot be put into the project" java-maven

stand kotlin kotlin-gradle src/gatling/kotlin src/gatling/resources Debug
echo 'class Debug : SimulationWithTransactions() {' >candidate/examples/kotlin-gradle-example/src/gatling/kotlin/org/galaxio/performance/picatinny/Debug.scala
mkdir -p template/build/reports
REPORTS=build/reports/gatling check "the Kotlin example runs" 0 "ran 1 simulations" kotlin-gradle

stand kotlin-no-templates kotlin-gradle src/gatling/kotlin src/gatling/resources Debug
rm -r candidate/examples/kotlin-gradle-example/src/gatling/resources/jwtTemplates
check "a Kotlin example without its templates is an error" 1 "cannot be put into the project" kotlin-gradle

stand none scala-sbt src/test/scala src/test/resources
check "an example without simulations is an error" 1 "no simulations" scala-sbt

# A checkout to build, at a commit of its own.
library=$tmp/library
git init -q "$library"
mkdir "$library/examples"
touch "$library/examples/marker"
git -C "$library" add -A
git -C "$library" -c user.name=t -c user.email=t@t commit -qm library
built_version=0.0.0-candidate-$(git -C "$library" rev-parse HEAD)

# repo <name>: a stand without a build, whose canary.sh only says what it was asked
repo() {
  cd "$tmp" && mkdir "repo-$1" && cd "repo-$1" || exit 2
  mkdir -p scripts project
  cp "$here/candidate.sh" scripts/
  cat >scripts/canary.sh <<'SH'
[ "$1" = protocols ] && { echo '["amqp","http","jdbc","kafka","kafka-avro"]'; exit; }
echo "canary $*"
SH
}
# built <artifact>: the stand has a build of the artifact
have() {
  mkdir -p "candidate/org/galaxio/$1/$version"
  touch "candidate/org/galaxio/$1/$version/$1-$version.jar"
}
# call <repository> <code> <name> <output part> <argument of candidate.sh>...
call() {
  local repository=$1 code=$2 name=$3 part=$4 out rc
  shift 4
  rm -f docker.log
  out=$(PATH="$tmp/bin:$PATH" CANDIDATE_REPOSITORY="$repository" bash scripts/candidate.sh "$@" 2>&1)
  rc=$?
  if [ "$rc" != "$code" ]; then
    bad "$name" "exit $rc, not $code: $out"
  elif ! grep -qF -- "$part" <<<"$out"; then
    bad "$name" "no '$part' in: $out"
  else
    ok "$name"
  fi
}
# holds <name> <file> <part>
holds() {
  if grep -qF -- "$3" "$2" 2>/dev/null; then ok "$1"; else bad "$1" "no '$3' in $2: $(cat "$2" 2>&1)"; fi
}
# absent <name> <path>
absent() {
  if [ -e "$2" ]; then bad "$1" "$2 exists"; else ok "$1"; fi
}

repo unknown
call gatling-picatinny-fork 2 "a repository outside the list is refused" "not a repository" protocols
call '../x' 2 "a path is not a repository" "not a repository" use "$version"
absent "nothing runs for a refused repository" docker.log

repo protocols
call '' 0 "without a repository every protocol is checked" '["amqp","http","jdbc","kafka","kafka-avro"]' protocols
call gatling-jdbc-plugin 0 "a library is checked with every protocol" '["amqp","http","jdbc","kafka","kafka-avro"]' protocols
call sbt-schema-registry-plugin 0 "the build plugin is checked with kafka-avro alone" '["kafka-avro"]' protocols
call gatling-kafka-plugin 0 "the runs of a library are reported together" "canary report target/canary" report
call sbt-schema-registry-plugin 0 "the build plugin is judged by its protocol" "canary verdict kafka-avro" report

for name in gatling-picatinny gatling-kafka-plugin gatling-jdbc-plugin gatling-amqp-plugin; do
  repo "use-$name"
  have "${name}_2.13"
  CLASSPATH="x/org/galaxio/${name}_2.13/$version/${name}_2.13-$version.jar" call "$name" 0 "$name is taken from the build" "$name $version" use "$version"
  holds "$name is overridden" candidate.sbt "\"org.galaxio\" %% \"$name\" % \"$version\""
  CLASSPATH="x/org/galaxio/${name}_2.13/1.0.0/${name}_2.13-1.0.0.jar" call "$name" 1 "a released $name is an error" "takes $name 1.0.0" use "$version"
done

readonly plugin=sbt-schema-registry-plugin
repo use-plugin
have "${plugin}_2.12_1.0"
CLASSPATH="x/org/galaxio/${plugin}_2.12_1.0/$version/${plugin}_2.12_1.0-$version.jar" call "$plugin" 0 "the build takes the plugin of the build" "$plugin $version" use "$version"
holds "the plugin is overridden in the meta-build" project/candidate.sbt "\"org.galaxio\" % \"$plugin\" % \"$version\""
absent "the build itself is not changed" candidate.sbt
holds "the classpath of the meta-build is read" docker.log "reload plugins"
CLASSPATH="x/org/galaxio/${plugin}_2.12_1.0/1.12.0/${plugin}_2.12_1.0-1.12.0.jar" call "$plugin" 1 "a released plugin is an error" "takes $plugin 1.12.0" use "$version"

for name in gatling-picatinny gatling-amqp-plugin; do
  repo "build-$name"
  BUILT="${name}_2.13/$built_version" call "$name" 0 "$name is built" "" build "$library" "$built_version"
  holds "$name is published locally" docker.log "publishM2"
done
if [ -f "$tmp/repo-build-gatling-picatinny/candidate/examples/marker" ]; then ok "the examples of Picatinny are kept"; else bad "the examples of Picatinny are kept" "no candidate/examples"; fi
absent "a plugin has no examples to keep" "$tmp/repo-build-gatling-amqp-plugin/candidate/examples"

repo build-plugin
BUILT="${plugin}_2.12_1.0/$built_version" call "$plugin" 0 "the plugin is built" "" build "$library" "$built_version"
holds "only the sbt 1 build of the plugin is published" docker.log "sbtSchemaRegistryPlugin2_12/publishM2"

# The plugin 2.x runs on sbt 2 alone: its build is published under another name and taken by schema-registry-sbt2/.
readonly plugin2=${plugin}_sbt2_3
repo use-plugin-sbt2
have "$plugin2"
mkdir -p schema-registry-sbt2/project
CLASSPATH="x/org/galaxio/$plugin2/$version/$plugin2-$version.jar" call "$plugin" 0 "the sbt 2 project takes the plugin of the build" "$plugin $version" use "$version"
holds "the plugin is added to the sbt 2 project" schema-registry-sbt2/project/candidate.sbt "addSbtPlugin(\"org.galaxio\" % \"$plugin\" % \"$version\")"
absent "the sbt 1 build keeps its released plugin" project/candidate.sbt
holds "the classpath is read in the sbt 2 project" docker.log "cd schema-registry-sbt2"
CLASSPATH="x/org/galaxio/$plugin2/2.0.0/$plugin2-2.0.0.jar" call "$plugin" 1 "a released 2.x plugin is an error" "takes $plugin 2.0.0" use "$version"
holds "a released 2.x in the build does not take over" schema-registry-sbt2/project/candidate.sbt "dependencyOverrides += Defaults.sbtPluginExtra("
rm -r "candidate/org/galaxio/$plugin2"
have "${plugin}_2.12_1.0"
mkdir -p project
CLASSPATH="x/org/galaxio/${plugin}_2.12_1.0/$version/a.jar:x/${plugin}_2.12_1.0-$version.jar" call "$plugin" 0 "the same copy takes a 1.x build next" "$plugin $version" use "$version"
absent "nothing is left of the 2.x build taken before" schema-registry-sbt2/project/candidate.sbt
rm -r "candidate/org/galaxio/${plugin}_2.12_1.0"
have "$plugin2"
CLASSPATH="x/org/galaxio/$plugin2/$version/$plugin2-$version.jar" call "$plugin" 0 "the same copy takes a 2.x build again" "$plugin $version" use "$version"
absent "nothing is left of the 1.x build taken before" project/candidate.sbt

# plugin_checkout <directory> <package>: a checkout of the plugin, built with sbt 2, whose sources are in <package>
plugin_checkout() {
  git init -q "$1"
  mkdir -p "$1/project" "$1/plugin/src/main/scala/org/galaxio/$2"
  echo 'sbt.version=2.0.9' >"$1/project/build.properties"
  touch "$1/plugin/src/main/scala/org/galaxio/$2/SchemaRegistryPlugin.scala"
  git -C "$1" add -A
  git -C "$1" -c user.name=t -c user.email=t@t commit -qm library
}

# The 1.x line is built with sbt 2 as well, and publishes for sbt 1 too.
library1=$tmp/library1
plugin_checkout "$library1" avro
line1_version=0.0.0-candidate-$(git -C "$library1" rev-parse HEAD)
repo build-plugin-line1
BUILT="${plugin}_2.12_1.0/$line1_version" call "$plugin" 0 "a 1.x plugin built with sbt 2 is still 1.x" "" build "$library1" "$line1_version"
holds "its sbt 1 build is published" docker.log "sbtSchemaRegistryPlugin2_12/publishM2"

library2=$tmp/library2
plugin_checkout "$library2" schemaregistry
sbt2_version=0.0.0-candidate-$(git -C "$library2" rev-parse HEAD)
repo build-plugin-sbt2
BUILT="$plugin2/$sbt2_version" call "$plugin" 0 "a 2.x plugin is built" "" build "$library2" "$sbt2_version"
holds "the sbt 2 build of the plugin is published" docker.log "sbtSchemaRegistryPlugin/publishM2"

# lacks <name> <file> <part>
lacks() {
  if grep -qF -- "$3" "$2" 2>/dev/null; then bad "$1" "'$3' in $2: $(cat "$2")"; else ok "$1"; fi
}
# shellcheck disable=SC2016 # the stub expands these when it runs
cat >"$tmp/bin/sbt" <<'STUB'
#!/bin/sh
echo "$(basename "$PWD"): $*" >>"$SBT_LOG"
case "$*" in *"${SBT_FAILS:-no failure}"*) exit 1 ;; esac
case "$(basename "$PWD"): $*" in
  schema-registry-sbt2:*schemaRegistryDownload*)
    [ -z "$(ls ../target/schemas 2>/dev/null)" ] || touch ../found-files
    mkdir -p ../target/schemas && echo "${SCHEMA_2X:-schema}" >../target/schemas/order-1.avsc
    ;;
  *"Compile / schemaRegistryDownload"*) [ -n "${NOTHING_1X:-}" ] || { mkdir -p target/schemas && echo schema >target/schemas/order-1.avsc; } ;;
esac
case "$*" in *"${SBT_FAILS_LATE:-no failure}"*) exit 1 ;; esac
STUB
chmod +x "$tmp/bin/sbt"
# schema <name>: the run of the kafka-avro simulations of canary.sh, inside the runtime, with what `sbt` was asked
schema() {
  cd "$tmp" && mkdir -p "canary-$1/scripts" "canary-$1/schema-registry-sbt2/project" "canary-$1/target/schemas" && cd "canary-$1" || exit 2
  cp "$here/canary.sh" scripts/
  touch target/schemas/stale.avsc
  mkdir -p src/test/scala/org/galaxio/performance/demo/showcase
  echo 'class Debug extends Simulation' >src/test/scala/org/galaxio/performance/demo/showcase/Debug.scala
}
in_runtime() {
  PATH="$tmp/bin:$PATH" HOME="$tmp/home" SBT_LOG="$PWD/sbt.log" bash scripts/canary.sh in-runtime kafka-avro >/dev/null 2>&1
}

readonly from_sbt2="schema-registry-sbt2: -batch -DschemaRegistryUrl=http://schema-registry:8081 schemaRegistryDownload"

schema released
if in_runtime; then ok "the run with the released plugins succeeds"; else bad "the run with the released plugins succeeds" "$(cat sbt.log)"; fi
holds "the released 1.x registers and downloads" sbt.log "Compile / schemaRegistryRegister Compile / schemaRegistryDownload"
holds "the sbt 2 project is resolved first" sbt.log "schema-registry-sbt2: -batch update"
holds "the sbt 2 project downloads with the released 2.x" sbt.log "$from_sbt2"
order=$(grep -nF -e "Compile / schemaRegistryDownload" -e "$from_sbt2" sbt.log | cut -d: -f2 | tr '\n' ' ')
case $order in *" schema-registry-sbt2 ") ok "2.x downloads after 1.x" ;; *) bad "2.x downloads after 1.x" "$order" ;; esac
absent "the simulations read what 2.x downloaded, not an earlier file" target/schemas/stale.avsc
holds "the simulations run with the released plugins" sbt.log "Gatling/testOnly"
absent "2.x downloads into an empty folder, so it cannot keep what 1.x left" found-files

schema released-differs
if SCHEMA_2X=other in_runtime; then bad "the run fails when 2.x downloads another schema than 1.x" "exit 0"; else ok "the run fails when 2.x downloads another schema than 1.x"; fi
lacks "no simulation runs on schemas that differ" sbt.log "Gatling/testOnly"

schema released-fails
SBT_FAILS="-DschemaRegistryUrl=http://schema-registry:8081 schemaRegistryDownload" in_runtime
lacks "no simulation runs when the released 2.x cannot download" sbt.log "Gatling/testOnly"

schema released-1x-fails
SBT_FAILS_LATE="Compile / schemaRegistryDownload" in_runtime
lacks "2.x is not asked when 1.x fails" sbt.log "$from_sbt2"
lacks "no simulation runs when 1.x fails, whatever it wrote" sbt.log "Gatling/testOnly"

schema released-nothing
if NOTHING_1X=1 in_runtime; then bad "the run fails when 1.x downloads nothing" "exit 0"; else ok "the run fails when 1.x downloads nothing"; fi
lacks "no simulation runs when 1.x downloads nothing" sbt.log "Gatling/testOnly"

# one_x_alone <what is checked>: the run of a candidate of a library or of the 1.x plugin does without 2.x
one_x_alone() {
  if in_runtime; then ok "the run with $1 succeeds"; else bad "the run with $1 succeeds" "$(cat sbt.log)"; fi
  holds "1.x registers and downloads with $1" sbt.log "Compile / schemaRegistryRegister Compile / schemaRegistryDownload"
  lacks "2.x is neither resolved nor run with $1" sbt.log "schema-registry-sbt2:"
  holds "the simulations read what 1.x downloaded with $1" target/schemas/order-1.avsc schema
  absent "no file of an earlier run stands for the download with $1" target/schemas/stale.avsc
  holds "the simulations run with $1" sbt.log "Gatling/testOnly"
}

schema line1
mkdir -p project && touch project/candidate.sbt
one_x_alone "a 1.x build"

schema library-build
touch candidate.sbt
one_x_alone "a library build"

schema line1-fails
mkdir -p project && touch project/candidate.sbt
SBT_FAILS_LATE="Compile / schemaRegistryDownload" in_runtime
lacks "no simulation runs when the 1.x build fails" sbt.log "Gatling/testOnly"

schema candidate
touch schema-registry-sbt2/project/candidate.sbt
in_runtime
holds "the schema is registered for a build of 2.x" sbt.log "Compile / schemaRegistryRegister"
holds "the sbt 2 project downloads it from the stand" sbt.log "schema-registry-sbt2: -batch -DschemaRegistryUrl=http://schema-registry:8081 schemaRegistryDownload"
lacks "the released plugin does not download over it" sbt.log "Compile / schemaRegistryDownload"
absent "no file of an earlier run stands for the download" target/schemas/stale.avsc
holds "the simulations run after the download" sbt.log "Gatling/testOnly"

schema no-register
touch schema-registry-sbt2/project/candidate.sbt
SBT_FAILS=schemaRegistryRegister in_runtime
lacks "nothing is downloaded when the registration fails" sbt.log "$from_sbt2"
lacks "no simulation runs when the registration fails" sbt.log "Gatling/testOnly"

schema no-download
touch schema-registry-sbt2/project/candidate.sbt
SBT_FAILS=schemaRegistryDownload in_runtime
lacks "no simulation runs when the download fails" sbt.log "Gatling/testOnly"

schema stuck
touch schema-registry-sbt2/project/candidate.sbt
mkdir "$tmp/stuck-bin"
# shellcheck disable=SC2016 # the stub expands these when it runs
printf '#!/bin/sh\ncase "$*" in *target/schemas*) exit 1 ;; esac\nexec /bin/rm "$@"\n' >"$tmp/stuck-bin/rm"
chmod +x "$tmp/stuck-bin/rm"
if PATH="$tmp/stuck-bin:$PATH" in_runtime; then bad "the run fails when earlier files cannot be removed" "exit 0"; else ok "the run fails when earlier files cannot be removed"; fi
lacks "no download over files of an earlier run that cannot be removed" sbt.log "$from_sbt2"

repo example-plugin
have gatling-jdbc-plugin_2.13
call gatling-jdbc-plugin 2 "only Picatinny has examples" "no examples" example scala-sbt "$version"

printf '\n%s passed, %s failed\n' "$pass" "$fail"
[ "$fail" -eq 0 ]
