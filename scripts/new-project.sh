#!/usr/bin/env bash
# Integration test of the published pieces on a new project, not on this repository: the `galaxio` on the PATH
# creates it from a template of the pack, the runtime image of its build tool runs its three simulations against
# httpbin, and `galaxio report gatling` reads the runs.
# Stability and MaxPerformance have no assertions, so the verdict comes from the numbers of the report.
# openapi-example is the finished code of docs/tutorials/openapi.md: `galaxio` generates a project from the
# description in examples/tutorials/openapi, the files of that directory go over it, and Debug and Stability run.
#
#   new-project.sh templates    the templates covered, as a JSON list
#   new-project.sh <template>   scala-sbt, scala-gradle, java-maven, java-gradle, kotlin-maven, kotlin-gradle, openapi-example
set -uo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")/.." || exit 2

readonly template=${1:?template or templates}
readonly templates=(scala-sbt scala-gradle java-maven java-gradle kotlin-maven kotlin-gradle openapi-example)
readonly project=target/new-project/$template
package=org.galaxio.performance.myservice
simulations=(Debug Stability MaxPerformance)
readonly base_url=http://httpbin:8080

if [ "$template" = templates ]; then
  jq -cn '$ARGS.positional' --args "${templates[@]}"
  exit
fi

create=(galaxio template init "gatling/$template" --set Name=orders-api -d "$project")
case $template in
  openapi-example)
    package=org.galaxio.performance.shop
    simulations=(Debug Stability)
    create=(galaxio generate swagger --from examples/tutorials/openapi/openapi.yaml --init --if-exists overwrite
      --dest "$project" --package org.galaxio.performance --set Name=shop)
    runner='runner'
    reports=target/gatling
    load="-Dintensity='120 rpm' -DstageDuration='20 seconds' -DtestDuration='1 minute'"
    run="sbt -batch -DbaseUrl=$base_url $load scalafmtCheckAll 'Gatling/testOnly ${simulations[*]/#/$package.}'"
    ;;
  *-sbt)
    runner='runner'
    reports=target/gatling
    run="sbt -batch -DbaseUrl=$base_url 'Gatling/testOnly ${simulations[*]/#/$package.}'"
    ;;
  *-maven)
    runner='runner-maven'
    reports=target/gatling
    run="mvn -B gatling:test -DbaseUrl=$base_url"
    ;;
  *-gradle)
    runner='runner-gradle'
    reports=build/reports/gatling
    run="gradle --no-daemon gatlingRun --all -DbaseUrl=$base_url"
    ;;
  *)
    echo "unknown template: $template" >&2
    exit 2
    ;;
esac

# A new user has no settings, so the settings of this machine are left out.
export GALAXIO_CONFIG=$PWD/target/new-project/no-config.yaml
galaxio version || exit 2
# galaxio does not repeat a failed download, and GitHub answers 503 now and then.
for attempt in 1 2 3; do
  rm -rf "$project"
  mkdir -p "$project"
  "${create[@]}" && break
  [ "$attempt" -lt 3 ] || exit 1
  sleep $((attempt * 10))
done
[ "$template" != openapi-example ] || cp -R examples/tutorials/openapi/. "$project/"
chmod -R a+rwX "$project"

export COMPOSE_FILE=docker-compose.yml:scripts/docker-compose.new-project.yml
trap 'docker compose --profile all down -v >/dev/null 2>&1' EXIT
docker compose up -d --wait --wait-timeout 180 || exit 1

problems=0
docker compose run --rm "$runner" "umask 000 && cd $project && $run" || {
  echo "FAILED: the build tool of $template ended with an error" >&2
  problems=1
}
for simulation in "${simulations[@]}"; do
  prefix=$(echo "$simulation" | tr '[:upper:]' '[:lower:]')
  runs=("$project/$reports/$prefix"-*)
  if ! galaxio report gatling "${runs[0]}" -o stats; then
    echo "FAILED: $simulation has no readable run" >&2
    problems=1
  elif ! jq -e '.stats.numberOfRequests | .total > 0 and .ko == 0' "${runs[0]}/js/stats.json" >/dev/null; then
    echo "FAILED: $simulation sent no requests or some of them failed" >&2
    problems=1
  fi
done
[ "$problems" -eq 0 ] && echo "OK: a new $template project runs ${simulations[*]}"
exit "$problems"
