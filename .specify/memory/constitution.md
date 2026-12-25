# demo-repository Constitution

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
- The scenario is HTTP only; a new protocol is a new demo.

Rationale: the stand exists to show the Galaxio Gatling stack working end to end on one machine; a
dependency on anything outside the compose file breaks that promise.

### II. The Stand Is the Test (NON-NEGOTIABLE)

- Every behavior change is driven by a test that failed first, run via the verified commands in
  `.specify/memory/tdd-profile.md`: a test exists and has been observed failing, for the right
  reason, before the code that makes it pass; failure output is recorded in
  `specs/<feature>/tdd/cycle-log.md`.
- Test tasks are not optional: `tasks.md` places each behavior's test task before its
  implementation task, and the implementation task is not started until the test is red.
- Tests are never weakened, skipped, deleted, or filtered out to reach green. When a test
  and the code disagree, `spec.md` decides which is wrong.
- Every acceptance criterion in `spec.md` has at least one acceptance test that exercises the
  real entry point.
- Refactoring happens only on a green suite while keeping behavior tests intact.
- Test strength is verified, not assumed: mutation testing on the changed files where a
  mutation tool exists, and a deliberate-mutant spot check where it does not.
- A check against the running stand counts as a test in every point above, and a green stand as
  a green suite.
- Refactoring never changes a test in the same commit as a behavior change.

There is no unit test suite; the scenario's checks against `go-httpbin` (and the
self-contained shell tests under `scripts/` and `.githooks/`) are the verification.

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
- The project is Scala 2.13 built with sbt and `gatling-sbt`; simulations live under `src/test/scala`
  and run with `Gatling/testOnly`.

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

Rationale: the repository is a showcase people copy from; it must not teach unsafe defaults beyond the
local stand or leak the organisation's tokens.

### VIII. What Users of the Demo Rely On

- `catalog-info.yaml` relations (`dependsOn` templates-gatling, gatling-picatinny,
  spec-kit-galaxio-bootstrap) and `galaxio.io/uses.*` / `galaxio.io/plans.*` annotations MUST describe
  what the code actually uses; adding or dropping a dependency updates them in the same change.
- The JVM properties in `README.md`, the commands in `README.md` and `AGENTS.md`, and the local ports
  (`8080`, `2003`, `8086`, `3000`) are what users of the demo rely on; changing one updates the
  documentation in the same change.
- The Spec Kit kit (`.claude/skills/`, `.agents/skills/`, `.specify/` except `memory/`) MUST stay the
  template's byte for byte (`scripts/check-speckit.sh`); it changes only through
  `spec-kit-galaxio-bootstrap`.

Rationale: people run the stand by its README and its ports; a change the documentation does not follow
leaves them with a demo that does not start.

### IX. The Demo Is Not Released

- The demo publishes no artifact and has no tags or release workflow; `version` in `build.sbt` is not a
  release.
- Introducing versioned releases is a change to this constitution and to `AGENTS.md` "Release"
  first.

Rationale: a tag or a published version would be a promise of compatibility the stand does not make.

### X. Formatted, Documented Code

- Scala is formatted with `scalafmt` as `.scalafmt.conf` configures it; code is formatted with
  `sbt scalafmtAll` before commit.
- **Documentation-only comments:** Code comments MUST be used strictly for documentation
  attached to packages or declarations (public API docs, docstrings, generated or contract
  documentation) and mandatory tool directives (`// Deprecated:`, `//nolint:` with reason,
  `//go:`, `# shellcheck disable=`, action SHA version pins, or compiler-warning suppressions).
  Explanatory comments inside function, method, or test bodies — whether explaining what or
  why, or excusing hacks, workarounds, or unclear code — are FORBIDDEN: fix the underlying
  code or design so it is self-explanatory. Where code you change holds such a comment, remove
  it and rework the code it excuses.

Rationale: people copy from the demo; what they copy reads the same everywhere and hides no
workaround behind a comment.

## Governance

- This constitution supersedes every other practice document in the repository; `AGENTS.md`
  MUST agree with it, and where the two conflict this document wins.
- It is changed by a pull request that the maintainer merges. An amendment states the change and
  its reason.
- Versioning: MAJOR — a principle is removed or redefined incompatibly; MINOR — a principle is
  added or materially expanded; PATCH — wording with no change of meaning.
- A plan's Constitution Check names only the principles the change touches. A violation is either
  removed from the plan or justified in the plan's Complexity Tracking and accepted by the
  maintainer.

**Version**: 2.1.0 | **Ratified**: 2026-10-20 | **Last Amended**: 2026-12-25
