#!/usr/bin/env bash
# Says which checks a change can reach, so that a pull request runs those and not the rest: canary.yml, examples.yml and
# new-project.yml take its output. See docs/how-to/canary.md.
#
#   affected.sh <base>   the choice for what HEAD changes against <base>
#   affected.sh          everything, for a run that is not of a pull request
#
# It prints `canary`, `examples` and `pipelines` as true or false, and `tutorials` and `templates` as JSON lists.
# A changed file that has no rule here runs everything, and so does a diff that cannot be read.
set -uo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")/.." || exit 2

# The runs of the tutorial job of new-project.yml: the pages of each, in the order tutorial.sh follows them.
readonly tutorials=(
  'first-report openapi'
  'first-report postman har'
  'first-report ci'
  'first-report agent'
  'first-report own-template'
  'setup jdbc'
  'setup kafka'
  'setup how-to/jdbc-operations'
  'setup how-to/kafka-replies how-to/kafka-avro'
  'setup amqp'
  'setup checkout requirements'
  'setup limit'
)

everything=false
canary=false
examples=false
pipelines=false
openapi=false
chosen=''

# follow <page>: choose every run that has the page, and fail when none has it.
follow() {
  local run found=1
  for run in "${tutorials[@]}"; do
    [[ " $run " == *" $1 "* ]] || continue
    chosen+=$run$'\n'
    found=0
  done
  return "$found"
}

# libraries <build file>: what a new version of a Galaxio library or sbt plugin reaches. It fails on any other change of
# the file: the removed and the added lines have to differ in those versions alone. The canary runs whole: a library can
# break what another one does, as the Netty of the AMQP plugin 1.4.0 broke every HTTPS request.
libraries() {
  local lines name
  local -r coordinate='"org\.galaxio" *%%? *"[a-z-]+"'
  local -r unversioned="s/($coordinate *% *)\"[^\"]+\"/\\1\"\"/g"
  lines=$(git diff -U0 --no-color --no-ext-diff "$base" HEAD -- "$1" | sed -n '/^@@/,$p' | grep '^[+-]')
  [ -n "$lines" ] || return 1
  ! grep -qvE "$coordinate *% *\"[^\"]+\"" <<<"$lines" || return 1
  [ "$(sed -n 's/^-//p' <<<"$lines" | sed -E "$unversioned")" = "$(sed -n 's/^+//p' <<<"$lines" | sed -E "$unversioned")" ] ||
    return 1
  while IFS= read -r name; do
    case $name in
      gatling-picatinny) follow setup ;;
      gatling-jdbc-plugin)
        follow jdbc
        follow how-to/jdbc-operations
        ;;
      gatling-kafka-plugin)
        follow kafka
        follow how-to/kafka-replies
        ;;
      sbt-schema-registry-plugin) follow how-to/kafka-avro ;;
      gatling-amqp-plugin) follow amqp ;;
      *) return 1 ;;
    esac
  done < <(grep -oE "$coordinate" <<<"$lines" | sed -E 's/.*"([a-z-]+)"$/\1/' | sort -u)
  canary=true
  examples=true
}

choose() {
  local page
  case $1 in
    project/Dependencies.scala | project/plugins.sbt | schema-registry-sbt2/project/plugins.sbt)
      libraries "$1" || everything=true
      ;;
    docs/tutorials/*.md)
      page=$(basename "$1" .md)
      follow "$page" || everything=true
      [ "$page" != ci ] || pipelines=true
      ;;
    examples/tutorials/*/*)
      page=${1#examples/tutorials/}
      page=${page%%/*}
      follow "$page" || everything=true
      [ "$page" != ci ] || pipelines=true
      [ "$page" != openapi ] || openapi=true
      ;;
    docs/how-to/run-in-ci.md) pipelines=true ;;
    docs/how-to/*.md) follow "how-to/$(basename "$1" .md)" ;;
    examples/how-to/*/*)
      page=${1#examples/how-to/}
      follow "how-to/${page%%/*}" || everything=true
      ;;
    examples/java-maven/* | examples/kotlin-gradle/*) examples=true ;;
    src/test/scala/*)
      canary=true
      follow setup
      ;;
    stand/wiremock/*) canary=true ;;
    stand/catalog/*) follow limit ;;
    README.md | CONTRIBUTING.md | AGENTS.md | CLAUDE.md | LICENSE | catalog-info.yaml | cliff.toml | renovate.json) ;;
    lefthook.yml | .gitignore | .scala-steward.conf | .scalafmt.conf) ;;
    docs/README.md | docs/reference/* | docs/explanation/* | examples/tutorials/README.md | examples/how-to/README.md) ;;
    .specify/* | .claude/* | .agents/* | .ai-sdlc/* | .githooks/* | .github/dependabot.yml | .github/actionlint.yaml) ;;
    .github/workflows/candidate.yml | .github/workflows/candidate-cli.yml | .github/workflows/compile.yml) ;;
    .github/workflows/format.yml | .github/workflows/release.yml | .github/workflows/rules.yml) ;;
    .github/workflows/scala-steward.yml | .github/workflows/secrets.yml | .github/workflows/speckit.yml) ;;
    .github/workflows/trivy.yml | .github/workflows/workflow-lint.yml) ;;
    scripts/*_test.sh | scripts/candidate.sh | scripts/check-*.sh | scripts/install-hooks.sh) ;;
    scripts/lesson-code.sh | scripts/versions.sh) ;;
    schema-registry-sbt2/*)
      canary=true
      follow how-to/kafka-avro
      ;;
    *) everything=true ;;
  esac
}

readonly base=${1:-}
if [ -n "$base" ] && changed=$(git diff --name-only --no-renames "$base" HEAD) && [ -n "$changed" ]; then
  while IFS= read -r file; do
    choose "$file"
  done <<<"$changed"
else
  everything=true
fi

templates='[]'
[ "$openapi" = false ] || templates='["openapi-example"]'
if [ "$everything" = true ]; then
  canary=true
  examples=true
  pipelines=true
  templates=$(bash scripts/new-project.sh templates)
fi

printf 'canary=%s\nexamples=%s\npipelines=%s\ntemplates=%s\n' "$canary" "$examples" "$pipelines" "$templates"
printf 'tutorials=%s\n' "$(
  for run in "${tutorials[@]}"; do
    if [ "$everything" = true ] || grep -qxF -- "$run" <<<"$chosen"; then
      printf '%s\n' "$run"
    fi
  done | jq -Rcn '[inputs]'
)"
