# demo-repository Constitution

## Core Principles

### I. Self-Contained Local Stand

The repository is a local demo stand: `docker compose up -d --wait` starts the base HTTP target
(`go-httpbin`), and optional Compose profiles (`jdbc`, `kafka`, `amqp`, `picatinny`, `all`) start
lightweight local containers for PostgreSQL, Apache Kafka with a single Confluent Schema Registry
container, RabbitMQ, Redis, and WireMock.

- The defaults in `src/test/resources/simulation.conf` MUST point at the local stand on
  `127.0.0.1` / `localhost`, and every address MUST be overridable via JVM `-D` properties so the
  same simulations run from the host and from the runtime container.
- A run MUST NOT need an external service, an account, or a credential beyond pulling container
  images and build dependencies.
- A change MUST NOT add a service to `docker-compose.yml` that no scenario or profile uses, except
  the `runner` service, which runs the simulations in the runtime image and is started only by
  `docker compose run`.
- Every protocol profile MUST consist solely of lightweight local containers and demonstrate its
  plugin's full working contract end to end.
- An auxiliary external system that no Galaxio plugin tests, such as Vault, is a stub that answers
  only the requests the scenarios make.

Rationale: the stand exists to show the Galaxio Gatling ecosystem working end to end on one
machine; heavy external stands or off-machine dependencies break reproducibility.

### II. The Stand Is the Test (NON-NEGOTIABLE)

There is no unit test suite. Verification is running the simulations against the live local stand
across every enabled protocol (`http`, `jdbc`, `kafka`, `kafka-avro`, `amqp`) and inspecting the
generated reports.

- Every project in the repository, `examples/` included, MUST compile with warnings as errors in CI
  on every pull request. A pull request MUST run against the live stand every simulation that its
  change can reach, as `scripts/affected.sh` chooses; a changed file that the script has no rule for
  runs all of them. Every simulation MUST run daily on `main`, and by hand before a release. A change
  that adds a project or a simulation adds its run to CI in the same change.
- Every request MUST check its answer: an HTTP request its status and, where the answer carries data
  of the request, that data; a query, a message or a file what came back. A request without a check
  is not merged. Steps that Picatinny builds itself, a YAML load profile and Redis commands, take no
  checks and are the only exception.
- CI MUST fail when a simulation does not start, sends no requests, or has a failed one, also when the
  simulation has no assertions of its own.
- Every JDBC, Kafka (plain and Avro), and AMQP scenario MUST verify end-to-end delivery (written or
  sent data is read back and checked).
- `Debug` MUST fail on any failed request and when any selected protocol records zero successful
  check requests.
- Changes to load shape (`Stability`, `MaxPerformance`, injection parameters) MUST be verified with
  `Stability` and confirm the Picatinny load banner prints without extra environment variables.
- The feeder data in `src/test/resources/data/search-queries.csv` MUST stay deterministic in shape.
- Hermetic shell tests under `scripts/` and `.githooks/` stay strictly for shared repository hooks
  and template checks.
- There are two additions: `scripts/candidate_test.sh` proves that `candidate.sh` refuses an example
  that ran in part, and `scripts/affected_test.sh` proves which runs a change chooses. They replace no
  run on the stand.

Rationale: the demo is only credible if its checks prove real end-to-end delivery across every
plugin the way a user executes it. Running all of them on every pull request made each change wait
in a queue for runs that it could not reach, so the daily run holds the whole proof.

### III. Faithful to templates-gatling

The base layout (`cases/`, `feeders/`, `scenarios/`, `Debug`, `Stability`, `MaxPerformance`,
`GatlingRunner`, `showcase.scala`) and baseline versions of Gatling, `gatling-sbt`, `sbt` and Scala
follow `templates-gatling` (`scala-sbt`). The versions of the Galaxio libraries go the other way:
a release comes to the demo first, and `templates-gatling` takes it from the commit whose canary is
green.

- The demo MAY extend the generated skeleton to demonstrate end-to-end cases across plugins (for
  example `-Dprotocols`, delivery checks, omitting `kafka-streams`, Avro with Schema Registry,
  removing deprecated writers and unused parameters, adding `docker-compose.yml` and `docs/`)
  without proposing each demo pattern to `templates-gatling` first.
- Every intentional divergence from the pinned `templates-gatling` revision MUST be documented in
  `docs/explanation/templates-gatling.md`.
- The project is Scala 2.13 built with sbt and `gatling-sbt`; simulations live under `src/test/scala`
  and run with `Gatling/testOnly`.
- `examples/` holds one order scenario as separate projects for other languages and build tools: Java
  with Maven and Kotlin with Gradle. Each follows its template of `templates-gatling`, runs against the
  same stand, and is complete on its own, so a reader can copy it.

Rationale: readers coming from `galaxio template init gatling/scala-sbt` recognize the structure
immediately, while the stand stays free to showcase full multi-protocol E2E delivery.

### IV. Load Shape Through the Picatinny Config

The scenarios demonstrate the `gatling-picatinny` API.

- Simulations MUST read their load parameters from `org.galaxio.gatling.config.SimulationConfig`
  (`baseUrl`, `intensity`, `stagesNumber`, `rampDuration`, `stageDuration`, `testDuration`) and
  shared parameters through its `get*Param` helpers.
- Only `Debug` uses a fixed injection shape: one user per selected protocol (plus one one-off setup
  user for JDBC table creation) for at most one minute.
- The parameter names in `simulation.conf`, overridable by JVM `-D` properties and documented in
  `README.md` and `docs/`, are a contract updated together.
- `MixedLoad` MUST need only `httpbin` by default and MUST show every feature group listed in
  `docs/reference/picatinny.md`.
- Every load simulation (`Stability`, `MaxPerformance`, `MixedLoad`) MUST print its injection profile with
  `Utility.banner`, and `src/test/resources/logback.xml` MUST emit `org.galaxio.gatling.diagnostics`
  at `INFO` without requiring extra environment variables.

Rationale: showing how Picatinny configures and displays load profiles is a core purpose of the demo.

### V. Standard Results Pipeline

Simulation results flow from Gatling's `console` and `file` writers to `target/gatling/<run>/`:

- Gatling's native HTML report (`index.html`) is produced on every run.
- `galaxio report gatling` decodes `simulation.log` for CLI summaries and `-o stats` (`js/stats.json`).
- Deprecated Graphite writers, InfluxDB 1.x, and separate local Grafana dashboards are NOT used.
- The `canary` workflow MAY send the end-of-run numbers as `galaxio_canary_*` series with the labels
  `simulation`, `protocol`, `request`, and `stat`. These names are an external contract: a change to
  them MUST be coordinated with whoever reads them. No label may vary between runs of the same code,
  and delivery MUST be optional.

Rationale: Gatling 3.12+ removed the open-source Graphite writer, and `galaxio report gatling`
gives a maintained, tool-native way to read `simulation.log`.

### VI. Pinned, Reproducible Versions

- Every image in `docker-compose.yml` MUST be pinned to an exact non-floating tag; `latest` is
  forbidden.
- Every sbt dependency, sbt plugin, and `sbt.version` MUST be pinned to an exact version in
  `project/` and `build.sbt`.
- The runtime image MUST be pinned to one immutable `<java>-<version>` tag, written in the `runner`
  service of `docker-compose.yml`; commands run the image through that service.
- `build.sbt` keeps `-Xfatal-warnings`; a change MUST NOT disable it to get a build through.
- All third-party GitHub Actions `uses:` references MUST be pinned to a full 40-character commit SHA.

Rationale: a demo that drifts silently next month is not reproducible or trustworthy.

### VII. Demo Credentials Stay Local, Secrets Never Committed

The stand uses fixed demo credentials (`postgres`/`postgres`, `guest`/`guest`) acceptable only
because services bind to `127.0.0.1` for local, throwaway runs.

- All published ports in `docker-compose.yml` MUST bind to `127.0.0.1`.
- These defaults MUST NOT be presented or reused as production configuration, and the stand MUST
  NOT default to any shared or production target.
- A real credential, token, or internal host name MUST NOT be committed anywhere.

Rationale: readers copy from this repository; it must never leak secrets or teach exposed defaults.

### VIII. What Users of the Demo Rely On

- `catalog-info.yaml` relations (`dependsOn` and `galaxio.io/uses.*`) MUST match the components the
  repository actually uses.
- Documented `-D` parameters, commands, ports (`8080`, `5432`, `9092`, `8081`, `5672`, `15672`,
  `6379`, `8200`, `8443`),
  and the `runner` service stay in step with `README.md`, `AGENTS.md`, and `docs/`.
- The shared Spec Kit kit (`.claude/skills/`, `.agents/skills/`, `.specify/` except `memory/`) MUST
  stay byte-for-byte identical to its upstream template (`scripts/check-speckit.sh`).

Rationale: users rely on documented commands, ports, catalog entries, and shared template files
matching the actual repository.

### IX. Releases via Tags

- Releases publish a Git tag (`vX.Y.Z`) and a GitHub Release with `git-cliff` notes via
  `.github/workflows/release.yml`.
- The demo publishes no Maven/sbt artifact (`version` in `build.sbt` is not a release).

Rationale: tagged GitHub Releases record demo milestones without pretending to ship a library
artifact.

### X. Formatted, Documented Code

- Scala is formatted with `scalafmt` per `.scalafmt.conf`; run `sbt scalafmtAll scalafmtSbt` before
  commit.
- Documentation (`README.md`, `CONTRIBUTING.md`, `docs/`) is written in English following Diátaxis
  (`tutorials/`, `how-to/`, `reference/`, `explanation/`).
- This is an educational (teaching) project focused on user-facing Galaxio features: comments MUST
  explain how each Galaxio feature works and why it is configured this way (for example, Picatinny
  `SimulationConfig`, `GeneratedFeeder`/`Faker`, `Utility.banner` with `logback.xml`,
  `gatling-jdbc-plugin` read-back checks, `gatling-kafka-plugin` `requestReply` and `avroSerde`,
  `sbt-schema-registry-plugin` register/download, `gatling-amqp-plugin` `requestReply` and durable
  queues, and the `-Dprotocols` selector).
- Do NOT comment every action or explain standard Gatling basics (`http`, `exec`, `status`,
  `jsonPath`, `csv`, `repeat`, open-injection steps) or trivial wrappers and imports.
- Comments explain the demonstrated feature; they MUST NOT hide hacks or workarounds. A workaround
  is removed (Principle XI), not explained away.
- Comments are written in English, stay next to the feature they describe, and are updated in the
  same change as the code. A snippet quoted in `docs/` is still a verbatim excerpt of the file,
  comments included.

Rationale: readers come here to learn how Galaxio's load-testing features work together, not to
read line-by-line narration of generic Gatling syntax.

### XI. Galaxio-First

For every capability the stand needs, use a published `galax-io` tool, plugin, library, template, or
container image before introducing a third-party alternative.

- Third-party tools are allowed only as a temporary workaround when no published `galax-io`
  capability covers the need yet.
- Whenever a `galax-io` capability ships that replaces a temporary workaround, the stand MUST adopt
  the `galax-io` capability and remove the workaround.
- The systems under test (`go-httpbin`, PostgreSQL, Apache Kafka, Confluent Schema Registry,
  RabbitMQ) and required protocol client codecs are not workarounds.

Rationale: the repository is the reference showcase for `galax-io`; duplicating its libraries with
ad-hoc code or keeping superseded workarounds teaches the wrong patterns.

### XII. User-Perspective E2E Only (NON-NEGOTIABLE)

The repository holds no unit tests and no internal plugin tests. Verification reproduces what an
end user runs and sees: real local services, native Gatling scenarios for every enabled plugin,
the user entry points (`sbt` and `galaxioteam/gatling-sbt-runtime`), and result inspection via the
Gatling HTML report and `galaxio report gatling`.

- Every behavior change is driven by a check that failed first, run via the verified commands in
  `.specify/memory/tdd-profile.md`, with failure evidence recorded before the change that makes it
  pass.
- Checks are never weakened, skipped, deleted, or filtered out to reach green.
- The same simulations check a commit of a Galaxio library or sbt plugin before its release
  (`.github/workflows/candidate.yml`), and the new projects check a commit of `galaxio-cli`
  (`.github/workflows/candidate-cli.yml`). Such a build is published nowhere and changes no version
  written here.

Rationale: the demo proves how the Galaxio Gatling ecosystem behaves for end users rather than
duplicating internal plugin test suites.

## Governance

- This constitution supersedes every other practice document in this repository; `AGENTS.md` MUST
  agree with it, and where the two conflict this document wins.
- Amendments land via pull request merged by the maintainer, stating the change and its rationale.
- Versioning follows SemVer: MAJOR for incompatible principle changes or removals, MINOR for new or
  materially expanded principles, PATCH for clarifications.
- Complexity that weakens a principle requires explicit maintainer approval and a recorded rationale.

**Version**: 5.0.0 | **Ratified**: 2026-10-20 | **Last Amended**: 2026-12-28
