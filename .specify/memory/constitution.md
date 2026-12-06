<!--
Sync Impact Report
- Version change: 1.0.0 -> 1.1.0
- Bump: MINOR: expanded Principle II with non-negotiable TDD rules and added documentation-only comments rule
- Modified principles: II. The Stand Is the Test -> II. The Stand Is the Test (NON-NEGOTIABLE)
- Modified sections: Development Workflow and Quality Gates (added Documentation-only comments rule)
- Templates: .specify/templates/* are the shared kit (scripts/check-speckit.sh) and are not edited here; .specify/memory/tdd-profile.md created
- Deferred: none
-->

# demo-repository Constitution

## Precedence

1. The maintainer's direct instruction.
2. The ecosystem constitution (`galax-io/galaxio-sdlc-backlog`, `.specify/memory/constitution.md`).
3. This constitution.
4. This repository's `AGENTS.md`.

This constitution may tighten the ecosystem principles and add its own; it never contradicts them.

## Core Principles

### I. Self-Contained Local Stand

The repository is a demo stand: `docker compose up -d` starts the target (`go-httpbin`), InfluxDB and
Grafana, and the simulations run against them with no other system.

- The defaults in `src/test/resources/simulation.conf` MUST point at the local stand (`baseUrl` on
  `localhost:8080`), and the Graphite writer in `src/test/resources/gatling.conf` MUST point at
  `localhost:2003`.
- A run MUST NOT need an external service, an account or a credential beyond pulling the images and
  the sbt dependencies.
- A change MUST NOT add a service to `docker-compose.yml` that the scenario, the metrics pipeline or the
  dashboard does not use.

Rationale: the stand exists to show the Galaxio Gatling stack working end to end on one machine; a
dependency on anything outside the compose file breaks that promise.

### II. The Stand Is the Test (NON-NEGOTIABLE)

There is no unit test suite; the scenario's checks against `go-httpbin` (and the
self-contained shell tests under `scripts/` and `.githooks/`) are the verification.
Every behavior change is driven by a check or test that failed first:

- A test or stand check exists and has been observed failing, for the right reason,
  before the code that makes it pass. The failure output is recorded in
  `specs/<feature>/tdd/cycle-log.md`.
- Test tasks are not optional. `tasks.md` places each behavior's test or check task
  before its implementation task, and the implementation task is not started until
  the test or check is red.
- Tests and checks are never weakened, skipped, deleted, or filtered out to reach
  green. When a test/check and the code disagree, `spec.md` decides which is wrong.
- Every acceptance criterion in `spec.md` has at least one acceptance test or
  scenario check that exercises the real entry point.
- Refactoring happens only on a green suite/stand, and never changes a test in the
  same commit as a behavior change.
- Test strength is verified, not assumed: mutation testing on the changed files
  where a mutation tool exists, and a deliberate-mutant spot check where it does
  not.

Stand verification rules:

- Every request in `cases/HttpActions.scala` MUST carry a `status.is(200)` check, and a request whose
  response echoes its input (`/get`, `/anything/...`) MUST also check the echoed values with `jsonPath`.
- A change MUST NOT weaken or remove a check to make a run pass.
- A change to scenarios, feeders, simulations or configuration MUST be verified by running
  `sbt "Gatling/testOnly org.galaxio.performance.demo.showcase.Debug"` against the running stand with no
  failed requests; a change to load shape (`Stability`, `MaxPerformance`, injection parameters) MUST also
  be run with `Stability`.
- The feeder data in `src/test/resources/data/search-queries.csv` and `HttpFeeders` MUST stay
  deterministic in shape (same columns, values the checks can assert on).

Rationale: the demo is only credible if its checks are real and green; a passing run with hollow checks
demonstrates nothing.

### III. Faithful to templates-gatling

The project was generated from `gatling/scala-sbt` of `templates-gatling` (`catalog-info.yaml`:
`galaxio.io/uses.templates-gatling`, `dependsOn: component:default/templates-gatling`).

- The layout MUST stay the template's: package `org.galaxio.performance.demo.showcase` with
  `showcase.scala` (protocol and shared parameters), `GatlingRunner`, the simulations `Debug`,
  `Stability`, `MaxPerformance`, and `cases/`, `feeders/`, `scenarios/`.
- The versions of Gatling, `gatling-sbt` and `gatling-picatinny` in `project/Dependencies.scala` and
  `project/plugins.sbt` MUST be the ones `templates-gatling` generates; a version move here that the
  template has not made MUST be recorded in the PR as a deliberate divergence.
- A pattern the demo shows that the template does not generate MUST be proposed to `templates-gatling`
  first, through a feature in the backlog, rather than introduced here alone.

Rationale: the stand is the template's showcase; if it drifts, it no longer shows what a user gets from
`galaxio template init`.

### IV. Load Shape Through the Picatinny Config

The scenarios demonstrate the `gatling-picatinny` API (`galaxio.io/uses.gatling-picatinny`).

- Simulations MUST read their load parameters from `org.galaxio.gatling.config.SimulationConfig`
  (`baseUrl`, `intensity`, `stagesNumber`, `rampDuration`, `stageDuration`, `testDuration`) and shared
  parameters through its `get*Param` helpers; they MUST NOT hard-code intensity or durations, except
  `Debug`, which is one user for at most one minute.
- The parameter names in `simulation.conf`, overridable by JVM properties as listed in `README.md`, are a
  contract: renaming or removing one MUST update `simulation.conf`, the simulations and `README.md` in the
  same change.
- Every load simulation MUST print its injection profile with `Utility.banner`.

Rationale: showing how Picatinny configures load is the point of the demo; hard-coded values would hide
it.

### V. One Metrics Pipeline, Changed Together

Metrics flow: Gatling Graphite writer (`rootPathPrefix = "gatling.demo.repository"`) -> InfluxDB Graphite
input on `:2003` into database `gatling_graphite` -> Grafana datasource `uid: gatling-graphite-influx`
(`ops/grafana/provisioning/datasources/influxdb.yml`) -> dashboard `gatling-debug-overview`
(`ops/grafana/dashboards/gatling-demo.json`).

- The dashboard queries measurements named from the prefix, the simulation (`debug`) and request names
  (`POST /anything/orders/preview`). A change to any of: the `rootPathPrefix`, the database name, the
  datasource `uid`, the `Debug` class name, or a request name the dashboard queries MUST update every
  other link of the chain in the same change.
- Dashboards and datasources MUST be provisioned from `ops/grafana/` (read-only mounts), never configured
  by hand in the running Grafana.

Rationale: the chain has no test; a rename at one end silently empties the dashboard the demo is shown
with.

### VI. Pinned, Reproducible Versions

- Every image in `docker-compose.yml` MUST be pinned to an exact version tag; `latest` or a floating major
  tag MUST NOT be used.
- Every sbt dependency and plugin MUST be pinned to an exact version in `project/`, and `sbt.version` in
  `project/build.properties`.
- Versions stated in `README.md` (InfluxDB, Grafana) MUST match `docker-compose.yml`.
- `build.sbt` keeps `-Xfatal-warnings`; a change MUST NOT turn it off to get a build through.

Rationale: a demo that renders differently next month because an image moved is not reproducible;
Scala Steward and Dependabot move versions in reviewable PRs instead.

### VII. Demo Credentials Stay Local, Secrets Never Committed

The stand ships fixed demo credentials (Grafana `admin`/`admin`, InfluxDB with HTTP auth disabled),
acceptable only because it is a local, throwaway stand.

- These defaults MUST NOT be presented or reused as a deployment configuration, and the stand MUST NOT
  be pointed at a shared or production target by default.
- A real credential, token or internal host name MUST NOT be committed: not in configuration, feeder data,
  scenarios or workflows.
- `BACKLOG_READ_TOKEN` MUST be used only by `.github/workflows/linkage.yml`, which runs no build code;
  a workflow that runs sbt or third-party actions MUST NOT receive it.

Rationale: the repository is a showcase people copy from; it must not teach unsafe defaults beyond the
local stand or leak the organisation's tokens.

## Technology and Runtime Constraints

- Scala 2.13 with sbt and `gatling-sbt`; simulations live under `src/test/scala` and run with
  `Gatling/testOnly`.
- Formatting is `scalafmt` with `.scalafmt.conf`; code is formatted with `sbt scalafmtAll` before commit.
- The scenario is HTTP only; a new protocol is a new demo and enters through a feature in the backlog.

## Public Contracts and Compatibility

- `catalog-info.yaml` relations (`dependsOn` templates-gatling, gatling-picatinny,
  spec-kit-galaxio-bootstrap) and `galaxio.io/uses.*` / `galaxio.io/plans.*` annotations MUST describe
  what the code actually uses; adding or dropping a dependency updates them in the same change.
- The JVM properties in `README.md`, the commands in `README.md` and `AGENTS.md`, and the local ports
  (`8080`, `2003`, `8086`, `3000`) are what users of the demo rely on; changing one updates the
  documentation in the same change.

## Release Rules

- The demo publishes no artifact and has no tags or release workflow; `version` in `build.sbt` is not a
  release. Milestones group the work.
- Introducing versioned releases is a change to this constitution and to `AGENTS.md` "Release Process"
  first.

## Development Workflow and Quality Gates

- Work enters through a feature in `galax-io/galaxio-sdlc-backlog`; every PR carries a milestone of this
  repository and `Part of galax-io/galaxio-sdlc-backlog#N` (`scripts/check-linkage.sh --pr`, workflow
  `linkage`). Bot PRs (`update/*` from Scala Steward, Dependabot) are exempt from the feature link.
- The Spec Kit kit (`.claude/skills/`, `.agents/skills/`, `.specify/` except `memory/constitution.md`) is
  the template's byte for byte (`scripts/check-speckit.sh`, workflow `speckit`); it changes only through
  `spec-kit-galaxio-bootstrap`.
- CI runs no Gatling: the gate of Principle II is the local `Debug` run, and the PR states that it was run.
- **Documentation-only comments:** Code comments MUST be used strictly for documentation (public API docs, docstrings, generated or contract documentation). Comments MUST NEVER be used to explain hacks, workarounds, or unclear code — fix the underlying code or design instead.

## Governance

This constitution is amended by a PR to this file that states the change and its reason, linked to a
backlog feature, merged by the maintainer. Versioning: MAJOR when a principle is removed or redefined,
MINOR when a principle or section is added, PATCH for wording. Specs and plans that touch this repository
are checked against it; a violation is either removed from the plan or justified in the plan's complexity
tracking and accepted by the maintainer.

**Version**: 1.1.0 | **Ratified**: 2026-10-20 | **Last Amended**: 2026-12-06
