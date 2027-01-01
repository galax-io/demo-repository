#!/usr/bin/env bash
# Checks a build of a Galaxio library or sbt plugin that is not released: nothing is published, and the versions written
# in this repository stay as they are. Everything runs in the runtime images of the stand.
#
#   candidate.sh protocols                      the protocols whose simulations check the product, as a JSON list
#   candidate.sh build <checkout> <version>     build the product into candidate/, with its examples if it has them
#   candidate.sh use <version>                  make this repository take that build
#   candidate.sh report                         the verdict of the runs in target/canary
#   candidate.sh example <template> <version>   run an example of gatling-picatinny in a new project of a released
#                                               template: scala-sbt, java-maven or kotlin-gradle
#
# The product is $CANDIDATE_REPOSITORY, gatling-picatinny when it is empty. <version> is 0.0.0-candidate-<commit>, the
# full commit of the checkout. `use` writes candidate.sbt, or project/candidate.sbt for an sbt plugin: delete it to go
# back. sbt-schema-registry-plugin 2.x runs on sbt 2 alone, so its build is taken by schema-registry-sbt2/ instead. The
# build of this repository has no schema registry plugin of its own: a 1.x build is added to it with candidate.sbt, which
# holds the settings of 1.x.
# The images run as UID 65532, so this directory and the checkout must be writable: chmod -R a+rwX.
set -uo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")/.." || exit 2

readonly workspace=/home/nonroot/project
readonly package=org/galaxio/performance/picatinny
readonly plugin=sbt-schema-registry-plugin
readonly sbt2=schema-registry-sbt2

die() {
  echo "candidate: $1" >&2
  exit "${2:-1}"
}

readonly repository=${CANDIDATE_REPOSITORY:-gatling-picatinny}
case $repository in
  gatling-picatinny | gatling-kafka-plugin | gatling-jdbc-plugin | gatling-amqp-plugin)
    artifact=${repository}_2.13 publish=publishM2
    ;;
  "$plugin")
    artifact=${plugin}_2.12_1.0 publish=sbtSchemaRegistryPlugin2_12/publishM2
    ;;
  *) die "not a repository of the candidate check: $repository" 2 ;;
esac

# The names of a 2.x build of sbt-schema-registry-plugin. A checkout is 2.x when it has the package of 2.x: the 1.x line is
# built with sbt 2 too, so the version of sbt does not tell them apart.
takes_sbt2() {
  artifact=${plugin}_sbt2_3 publish=sbtSchemaRegistryPlugin/publishM2
}

commit_of() {
  [[ $1 =~ ^0\.0\.0-candidate-([0-9a-f]{40})$ ]] || die "not a candidate version: $1" 2
  echo "${BASH_REMATCH[1]}"
}

# Package repositories answer HTTP 429 to repeated downloads from shared runners, so downloads are kept in target/deps,
# as the canary keeps them, starting with those of the image, and a failed resolution is tried again.
readonly deps=$workspace/target/deps
readonly sbt_env="umask 000; mkdir -p $deps/coursier $deps/boot; \
cp -an \"\$HOME/.cache/coursier/.\" $deps/coursier/ 2>/dev/null; cp -an \"\$HOME/.sbt/boot/.\" $deps/boot/ 2>/dev/null; \
export COURSIER_CACHE=$deps/coursier/v1; \
export SBT_OPTS=\"\${SBT_OPTS:-} -Dsbt.boot.directory=$deps/boot -Dcoursier.cache=$deps/coursier/v1\"; \
again() { for pause in 60 120 0; do \"\$@\" && return 0; [ \$pause = 0 ] || sleep \$pause; done; return 1; }"

open_deps() {
  mkdir -p target/deps && chmod a+rwX target target/deps
}

built() {
  [ -f "candidate/org/galaxio/$artifact/$1/$artifact-$1.jar" ] || die "candidate/ has no build $1: run candidate.sh build"
}

build() {
  local checkout version=$2 commit
  commit=$(commit_of "$version") || exit
  checkout=$(cd "$1" 2>/dev/null && pwd) || die "no directory $1" 2
  [ "$(git -C "$checkout" rev-parse HEAD)" = "$commit" ] || die "$checkout is not at $commit" 2
  if [ "$repository" = "$plugin" ] && [ -d "$checkout/plugin/src/main/scala/org/galaxio/schemaregistry" ]; then
    takes_sbt2
  fi
  rm -rf candidate
  mkdir -p candidate
  chmod a+rwX candidate
  open_deps
  docker compose run --rm --no-deps -v "$checkout:/home/nonroot/library" \
    -e GIT_CONFIG_COUNT=1 -e GIT_CONFIG_KEY_0=safe.directory -e GIT_CONFIG_VALUE_0='*' runner "$sbt_env
    cd ../library
    command -v git >/dev/null || { echo 'the image of the runner has no git: it is there since 17-0.11.0' >&2; exit 1; }
    again sbt -batch update &&
    sbt -batch 'set ThisBuild / version := \"$version\"' $publish &&
    cp -R \"\$HOME/.m2/repository/org\" $workspace/candidate/" || die "the build of $commit failed"
  built "$version"
  [ "$repository" != gatling-picatinny ] || cp -R "$checkout/examples" candidate/examples
}

# only_candidate <version> <file>: every artifact of the product that the build tool resolved is the candidate. Gradle
# writes a version it replaced as `asked -> taken`.
only_candidate() {
  local found
  found=$(sed -E 's/:[^: ]+ -> /:/' "$2" |
    grep -oE "${artifact//./\\.}[-:/](jar:)?[0-9]+\.[0-9]+\.[0-9]+(-candidate-[0-9a-f]{40})?" |
    sed -E "s/^${artifact//./\\.}[-:\/](jar:)?//" | sort -u)
  [ "$found" = "$1" ] || die "the build takes $repository ${found:-from nowhere}, not $1"
  echo "$repository $found"
}

# An sbt plugin is taken by the build of the build, project/, and its classpath is read there.
use() {
  local version=$1 classpath="'export Test/dependencyClasspath'" directory=.
  commit_of "$version" >/dev/null || exit
  [ "$repository" != "$plugin" ] || [ ! -d "candidate/org/galaxio/${plugin}_sbt2_3" ] || takes_sbt2
  built "$version"
  rm -f candidate.sbt project/candidate.sbt "$sbt2/project/candidate.sbt"
  if [ "$artifact" = "${plugin}_sbt2_3" ]; then
    directory=$sbt2
    classpath="'reload plugins' 'export Compile/dependencyClasspath'"
    cat >"$sbt2/project/candidate.sbt" <<SBT
resolvers += "candidate" at (baseDirectory.value.getParentFile.getParentFile / "candidate").toURI.toString
addSbtPlugin("org.galaxio" % "$plugin" % "$version")
dependencyOverrides += Defaults.sbtPluginExtra(
  "org.galaxio" % "$plugin" % "$version",
  (pluginCrossBuild / sbtBinaryVersion).value,
  (update / scalaBinaryVersion).value
)
SBT
  elif [ "$repository" = "$plugin" ]; then
    classpath="'reload plugins' 'export Compile/dependencyClasspath'"
    cat >project/candidate.sbt <<SBT
resolvers += "candidate" at (baseDirectory.value.getParentFile / "candidate").toURI.toString
resolvers += "Confluent" at "https://packages.confluent.io/maven/"
addSbtPlugin("org.galaxio" % "$plugin" % "$version")
dependencyOverrides += Defaults.sbtPluginExtra(
  "org.galaxio" % "$plugin" % "$version",
  (pluginCrossBuild / sbtBinaryVersion).value,
  (update / scalaBinaryVersion).value
)
SBT
    cat >candidate.sbt <<'SBT'
schemaRegistryUrl := sys.props.getOrElse("schemaRegistryUrl", "http://localhost:8081")
schemaRegistryTargetFolder := (Compile / target).value / "schemas"
schemaRegistryRegistrations := Seq(
  org.galaxio.avro.RegistryRegistration("myTopic.avro-value", baseDirectory.value / "src/test/resources/avro/order.avsc"),
)
schemaRegistrySubjects := Seq(org.galaxio.avro.RegistrySubject("myTopic.avro-value", 1))
SBT
  else
    cat >candidate.sbt <<SBT
resolvers += "candidate" at (baseDirectory.value / "candidate").toURI.toString
dependencyOverrides += "org.galaxio" %% "$repository" % "$version"
SBT
  fi
  open_deps
  docker compose run --rm --no-deps runner "$sbt_env
    cd $directory && again sbt -batch $classpath >$workspace/target/candidate-classpath.txt" || die "the classpath cannot be read"
  only_candidate "$version" target/candidate-classpath.txt
}

# The build plugin only downloads and registers schemas, which the kafka-avro simulations use.
protocols() {
  if [ "$repository" = "$plugin" ]; then
    echo '["kafka-avro"]'
  else
    bash scripts/canary.sh protocols
  fi
}

report() {
  if [ "$repository" = "$plugin" ]; then
    bash scripts/canary.sh verdict kafka-avro
  else
    bash scripts/canary.sh report target/canary
  fi
}

example() {
  local template=$1 version=$2 project=target/candidate/$1 source sources resources reports runner resolved run wiremock attempt
  [ "$repository" = gatling-picatinny ] || die "$repository has no examples" 2
  commit_of "$version" >/dev/null || exit
  built "$version"
  source=candidate/examples/$template-example
  resolved=target/resolved.txt
  wiremock=$(sed -nE 's/.*"wiremock" *% *"([0-9.]+)".*/\1/p' candidate/examples/scala-sbt-example/build.sbt)
  [ -n "$wiremock" ] || die "the examples name no version of WireMock"
  case $template in
    scala-sbt)
      runner=runner sources=src/test/scala resources=src/test/resources reports=target/gatling
      run="again sbt -batch 'export Test/dependencyClasspath' >$resolved && sbt -batch 'Gatling/testOnly *'"
      ;;
    java-maven)
      runner=runner-maven sources=src/test/java resources=src/test/resources reports=target/gatling
      run="mkdir -p ~/.m2/repository/org && cp -R $workspace/candidate/org/. ~/.m2/repository/org/ &&
        again mvn -B dependency:list -DoutputFile=$resolved && mvn -B test-compile gatling:test"
      ;;
    kotlin-gradle)
      runner=runner-gradle sources=src/gatling/kotlin resources=src/gatling/resources reports=build/reports/gatling
      run="mkdir -p target && again gradle --no-daemon dependencies --configuration gatlingRuntimeClasspath >$resolved &&
        gradle --no-daemon gatlingRun --all"
      ;;
    *) die "no example for the template $template" 2 ;;
  esac

  export GALAXIO_CONFIG=$PWD/target/candidate/no-config.yaml
  galaxio version || die "galaxio is not on the PATH" 2
  for attempt in 1 2 3; do
    rm -rf "$project"
    mkdir -p "$project"
    galaxio template init "gatling/$template" -d "$project" \
      --set Name="$template-example" --set NameWord=picatinny \
      --set Package=org.galaxio.performance --set PackagePath=org/galaxio/performance \
      --set GatlingPicatinnyVersion="$version" \
      --set BaseUrl=http://localhost --set BaseAuthUrl=http://localhost/auth --set WsBaseUrl=ws://localhost/ws \
      --set Intensity="60 rpm" --set StagesNumber=2 --set RampDuration="1 second" --set StageDuration="1 second" \
      --set TestDuration="5 seconds" --set StartupBannerEnabled=true --set DiagnosticsEnabled=true && break
    [ "$attempt" -lt 3 ] || die "no project from the template $template"
    sleep $((attempt * 10))
  done

  rm -rf "${project:?}/$sources/$package"
  cp -R "$source/$sources/$package" "$project/$sources/$package" || die "the library has no example for $template"
  case $template in
    scala-sbt)
      cp "$source/$resources"/{logback.xml,opennfr-e2e.yaml} "$project/$resources/" &&
        cat >>"$project/build.sbt" <<SBT

resolvers += "candidate" at "file://$workspace/candidate"
libraryDependencies += "org.wiremock" % "wiremock" % "$wiremock" % Test
SBT
      ;;
    java-maven)
      cp -R "$source/$resources"/{jwtTemplates,phoneTemplates} "$project/$resources/" &&
        awk -v version="$wiremock" '
        { line[NR] = $0 }
        /<\/dependencies>/ { last = NR }
        END {
          if (!last) exit 1
          for (i = 1; i <= NR; i++) {
            if (i == last) print "<dependency><groupId>org.wiremock</groupId><artifactId>wiremock</artifactId><version>" version "</version><scope>test</scope></dependency>"
            print line[i]
          }
        }' "$project/pom.xml" >"$project/pom.new" && mv "$project/pom.new" "$project/pom.xml"
      ;;
    kotlin-gradle)
      cp -R "$source/$resources"/{jwtTemplates,phoneTemplates} "$project/$resources/" &&
        cat >>"$project/build.gradle.kts" <<GRADLE

repositories { maven { url = uri("$workspace/candidate") } }
dependencies { gatling("org.wiremock:wiremock:$wiremock") }
GRADLE
      ;;
  esac || die "the example of $template cannot be put into the project"
  chmod -R a+rwX "$project"
  open_deps

  COMPOSE_FILE=docker-compose.yml:scripts/docker-compose.new-project.yml \
    docker compose run --rm --no-deps "$runner" "$sbt_env
      cd $project && mkdir -p target && $run" || die "the example of $template ended with an error"
  only_candidate "$version" "$project/$resolved"
  judge "$template" "$project/$reports" "$source/$sources/$package"
}

# judge <template> <directory of runs> <directory of the example>: every simulation of the example ran, each sent requests,
# none failed. Gatling names the directory of a run after the simulation, in lower case.
judge() {
  local names name run ran=0 problems=0
  names=$(sed -nE 's/.*class +([A-Za-z0-9]+) *(extends|:) *Simulation.*/\1/p' "$3"/*.*)
  [ -n "$names" ] || die "the example of $1 has no simulations"
  for name in $names; do
    run=$(ls -d "$2/$(tr '[:upper:]' '[:lower:]' <<<"$name")"-* 2>/dev/null | tail -1)
    if [ ! -f "$run/simulation.log" ]; then
      echo "FAILED: $name did not run" >&2
      problems=1
      continue
    fi
    rm -f "$run/js/stats.json"
    if galaxio report gatling "$run" -o stats >/dev/null &&
      jq -e '.stats.numberOfRequests | .total > 0 and .ko == 0' "$run/js/stats.json" >/dev/null; then
      ran=$((ran + 1))
    else
      echo "FAILED: $(basename "$run") sent no requests or some of them failed" >&2
      problems=1
    fi
  done
  [ "$problems" -eq 0 ] || exit 1
  echo "OK: the example of $1 ran $ran simulations"
}

case ${1:-}:$# in
  protocols:1) protocols ;;
  report:1) report ;;
  build:3) build "$2" "$3" ;;
  use:2) use "$2" ;;
  example:3) example "$2" "$3" ;;
  *)
    sed -n '/^#   /p' "${BASH_SOURCE[0]}" >&2
    exit 2
    ;;
esac
