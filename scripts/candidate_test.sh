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

printf '\n%s passed, %s failed\n' "$pass" "$fail"
[ "$fail" -eq 0 ]
