# demo-repository — Agent Guide

Self-contained Gatling HTTP load-testing demo stand: Scala/sbt scenarios, a go-httpbin target, InfluxDB and Grafana dashboards.

## Role

Maintainer of the demo stand for Galaxio load testing: a Gatling HTTP showcase generated from the `gatling/scala-sbt` template. The principles of this repository are in `.specify/memory/constitution.md`.

## Stack

Scala 2.13 and sbt, Gatling with `gatling-picatinny`, Docker Compose (go-httpbin as the target, InfluxDB 1.12, Grafana), Scala Steward for dependency updates (`scala-steward.yml`).

## Commands

```bash
# hooks   scripts/install-hooks.sh once per clone (brew install lefthook sbt shfmt); the hook runs lefthook.yml, CI checks the same
# test    rc=0; for t in scripts/*_test.sh .githooks/*_test.sh; do bash "$t" || rc=1; done; [ "$rc" = 0 ]
# compile sbt -batch Test/compile
# up      docker compose up -d                                   # target, InfluxDB, Grafana
# run     sbt "Gatling/testOnly org.galaxio.performance.demo.showcase.Debug"     # also Stability, MaxPerformance
```

A change is done when the tests above pass and the jobs of `lefthook.yml`, the formatters and linters, find nothing; run them by hand where the hook does not run. The `# release-check` lines are what the release checks besides: run one when the change touches what it checks.

## Structure

`src/test/scala/org/galaxio/performance/demo/showcase/` -> simulations (`Debug`, `Stability`, `MaxPerformance`), `cases/`, `feeders/`, `scenarios/`; `src/test/resources/` -> `gatling.conf`, `simulation.conf`, data; `docker-compose.yml` and `ops/grafana/` -> the local stand and its dashboard; `build.sbt`, `project/` -> build.

## Architecture

One HTTP scenario (reference JSON, search with feeder data, headers, order preview POST, health check) against a local go-httpbin. Metrics go to InfluxDB over Graphite and are shown in a provisioned Grafana dashboard. Runtime parameters come from `simulation.conf` and system properties; see `README.md`. Keep versions of Gatling and `gatling-picatinny` in step with `templates-gatling`.

## Test Model

The test rules are the constitution's Principle II. There is no unit test suite: the stand is the test. Scenarios stay green against the local target. CI runs no Gatling, so the simulations are run by hand.

| Layer | What it covers | Run |
|---|---|---|
| stand | the scenario's checks against `go-httpbin`, with the stand up (Docker) | the `# run` line, `Debug`; then `Stability` for anything touching load shape |
| shell | the git hook and the kit and rules checks, hermetic bash suites | the `# test` line |

## Boundaries

**Always:** preserve backward compat for published public APIs and any downstream consumers. `build.sbt` and `project/` = dependency truth, `.github/workflows/` = CI/release truth. Keep the stand small and runnable.

**Ask first**, when the task or its spec does not already say so: a new or upgraded dependency, a breaking change of a published API or a serialized format, a change of how a release is built or published, a licence change. Others depend on these, and a published version cannot be taken back. With no one to answer, leave that part undone and say so in the answer.

**Never:** write explanatory comments inside function, method, or test bodies (comments are strictly for package/declaration documentation and mandatory tool directives); when changing code that holds such a comment, remove it and rework the code it excuses.

## Release

The demo publishes no artifact; `version` in `build.sbt` is not a release.

The maintainer releases from `galax-io/galaxio-sdlc-backlog` (BCKLG-1297): `scripts/release-build.sh <milestone>` for the
release of a business milestone, the next minor `vX.Y.0`, or `scripts/release.sh demo-repository [vX.Y.Z]` for this repository alone;
a patch is tagged on `release/X.Y.0` after a cherry-pick. Both require the checks of CI green on the commit they tag and
then push the tag. The pushed `vX.Y.Z` tag starts `release.yml`: it refuses a tag that is not on `main` or `release/X.Y.0`
and makes the GitHub Release with git-cliff's notes. A tag starts the `release.yml` of the commit it names, so a
`release/X.Y.0` cut before this workflow had its tag trigger gets `release.yml` and `cliff.toml` cherry-picked first. A
publication that did not finish is started again by hand: `release.yml` with the existing tag.

What a release publishes: a tag and a GitHub Release; its notes come from `git-cliff`.
