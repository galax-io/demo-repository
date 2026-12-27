#!/usr/bin/env bash
# Runs the pipelines that the documents offer for copying: the commands of their jobs, in the image they name, on a new
# project with the finished code of docs/tutorials/ci.md. Each pipeline runs twice: it has to pass, and it has to fail
# when a requirement is not met. In both cases the report has to be there.
#
#   ci-examples.sh github    docs/tutorials/ci.md and docs/how-to/run-in-ci.md, needs yq
#   ci-examples.sh gitlab    docs/how-to/run-in-ci.md, needs yq
set -uo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")/.." || exit 2

readonly system=${1:?github or gitlab}
readonly network=ci-examples
readonly lesson=examples/tutorials/ci
readonly requirements=src/test/resources/nfr/orders.yaml
work=$PWD/target/ci-examples/$system

# The `yaml` block after the line that names the file.
block() {
  awk -v name="\`$2\`" '
    /^```/ && inside { exit }
    /^```yaml$/ && index(line, name) { inside = 1; next }
    inside { print; next }
    NF { line = $0 }
  ' "$1"
}

run() {
  local pipeline=$1 project=$2 user image main after status problems=0
  if [ "$system" = github ]; then
    user=root
    image=$(yq '.jobs.load-test.container.image' "$pipeline")
    main=$(yq '.jobs.load-test.steps[] | select(.run and (has("if") | not)) | .run' "$pipeline")
    after=$(yq '.jobs.load-test.steps[] | select(.run and has("if")) | .run' "$pipeline")
  else
    user=nonroot
    image=$(yq '.load-test.image.name' "$pipeline")
    main=$(yq '.load-test.script[]' "$pipeline")
    after=$(yq '.load-test.after_script[]' "$pipeline")
  fi
  [ -n "$main" ] && [ -n "$after" ] || {
    echo "FAILED: no commands in $pipeline" >&2
    return 1
  }
  : >"$project/summary.md"
  chmod -R a+rwX "$project"
  docker run --rm --platform linux/amd64 --user "$user" --network "$network" -v "$project":/project -w /project \
    -e GITHUB_STEP_SUMMARY=/project/summary.md -e BASE_URL=http://orders-api:8080 -e INTENSITY="120 rpm" \
    --entrypoint /bin/bash "$image" \
    -c "set -o pipefail; umask 000; ( set -e; $main
); status=\$?; ( set -e; $after
) | tee -a after.log || exit 3; exit \$status"
  status=$?
  cat "$project/summary.md"
  cat "$project/summary.md" "$project/after.log" | grep -qE '^requests +[1-9][0-9]* \([0-9]+ ok, 0 failed\)' || {
    echo "FAILED: no report of a run without failed requests" >&2
    problems=1
  }
  ls "$project"/target/gatling/*/index.html >/dev/null || problems=1
  [ "$problems" -eq 0 ] || return 3
  return "$status"
}

check() {
  local name=$1 pipeline=$2 want threshold project status
  for want in 0 1; do
    project=$work/$name-$want
    cp -R "$work/project" "$project"
    if [ "$want" -eq 1 ]; then
      threshold=$(sed -n 's/.*p99.*threshold: \([0-9]*\),.*/\1/p' "$project/$requirements")
      sed -i.bak "s/threshold: $threshold,/threshold: 1,/" "$project/$requirements"
    fi
    run "$pipeline" "$project"
    status=$?
    if [ "$status" -eq "$want" ]; then
      echo "OK: $name ended with $status"
    else
      echo "FAILED: $name ended with $status, expected $want" >&2
      failed=1
    fi
  done
}

rm -rf "$work"
mkdir -p "$work"
export GALAXIO_CONFIG=$work/no-config.yaml
galaxio template init gatling/scala-sbt --set Name=orders-api -d "$work/project" || exit 1
cp -R "$lesson/." "$work/project/"

trap 'docker rm -f ci-examples-orders-api >/dev/null 2>&1; docker network rm "$network" >/dev/null 2>&1' EXIT
docker network create "$network" >/dev/null || exit 1
service=$(yq '.jobs.load-test.services.orders-api.image' "$lesson/.github/workflows/load-test.yml")
docker run -d --name ci-examples-orders-api --network "$network" --network-alias orders-api "$service" >/dev/null || exit 1

failed=0
case $system in
  github)
    check lesson "$lesson/.github/workflows/load-test.yml"
    block docs/how-to/run-in-ci.md .github/workflows/load-test.yml >"$work/load-test.yml"
    check guide "$work/load-test.yml"
    ;;
  gitlab)
    block docs/how-to/run-in-ci.md .gitlab-ci.yml >"$work/gitlab-ci.yml"
    check guide "$work/gitlab-ci.yml"
    ;;
  *)
    echo "unknown system: $system" >&2
    exit 2
    ;;
esac
exit "$failed"
