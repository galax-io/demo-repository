---
detected_at: 142bb60
ecosystems: [scala, shell]
default: scala
stacks:
  scala:
    cwd: .
    runner: gatling-sbt
    single: null
    file: null
    suite: null
    watch: null
    coverage: null
    mutation: null
    acceptance: null
    property: null
    approval: null
    contract: null
    test_glob: "src/test/scala/**/*.scala"
    exemplar:
      acceptance: src/test/scala/org/galaxio/performance/demo/showcase/Debug.scala
    helpers:
      - src/test/scala/org/galaxio/performance/demo/showcase/showcase.scala
      - src/test/scala/org/galaxio/performance/demo/showcase/cases/HttpActions.scala
      - src/test/scala/org/galaxio/performance/demo/showcase/feeders/HttpFeeders.scala
      - src/test/scala/org/galaxio/performance/demo/showcase/scenarios/HttpScenario.scala
  shell:
    cwd: .
    runner: bash
    single: null
    file: 'bash {file}'
    suite: 'bash scripts/check-speckit_test.sh && bash .githooks/post-checkout_test.sh'
    watch: null
    coverage: null
    mutation: null
    acceptance: null
    property: null
    approval: null
    contract: null
    test_glob: "{scripts,.githooks}/*_test.sh"
    exemplar:
      unit: scripts/check-speckit_test.sh
    helpers: []
verified: [file, suite]
suite_baseline: green
suite_seconds: 1
---

# TDD Stack Profile

## Conventions to match

### Scala / Gatling (`src/test/scala/`)

- `demo-repository` has no `src/main/` and no unit test framework (no ScalaTest, JUnit, or `sbt-scoverage` in `build.sbt` or `project/Dependencies.scala`). Verification of the Scala codebase is Gatling simulation compilation (`sbt -batch scalafmtCheckAll scalafmtSbtCheck Test/compile`) plus running simulations against the local Docker Compose stand (`go-httpbin`, `influxdb`, `grafana`).
- Every HTTP request in `src/test/scala/org/galaxio/performance/demo/showcase/cases/HttpActions.scala` checks `status.is(200)` and asserts echoed payload fields via `jsonPath`.
- Shared protocol, feeders, and scenario definitions live in `src/test/scala/org/galaxio/performance/demo/showcase/showcase.scala`, `src/test/scala/org/galaxio/performance/demo/showcase/feeders/HttpFeeders.scala`, and `src/test/scala/org/galaxio/performance/demo/showcase/scenarios/HttpScenario.scala`.
- Exemplar to imitate: `src/test/scala/org/galaxio/performance/demo/showcase/Debug.scala` for the local stand simulation entry point.

### Shell (`scripts/`, `.githooks/`)

- Hermetic bash test scripts (`scripts/check-speckit_test.sh`, `.githooks/post-checkout_test.sh`) create isolated temporary repositories under `mktemp -d` with `trap ... EXIT` cleanup and report pass/fail counts.
- Exemplar to imitate: `scripts/check-speckit_test.sh`.

## Notes and constraints

- **Why Scala test capabilities are `null`:**
  - `single`, `file`, `suite`, `coverage`, `mutation`, `property`, `watch`, `approval`, `contract`: no unit test runner, coverage plugin, or mutation/property tool exists in `build.sbt` / `project/plugins.sbt`. CI (`.github/workflows/format.yml`) runs only `shfmt` and `sbt scalafmtCheckAll scalafmtSbtCheck`.
  - `acceptance` is `null` in this profile because running `sbt -batch "Gatling/testOnly org.galaxio.performance.demo.showcase.Debug"` requires booting the local Docker Compose stand (`docker compose up -d` for `go-httpbin` on `:8080`, `influxdb` on `:8086`/`:2003`, `grafana` on `:3000`) and was not executed live during this setup pass. When the stand is running locally, `Debug` (and `Stability` for load-shape changes) is the acceptance gate per Constitution Principle II.
- **Verified Scala build/format check:** `sbt -batch scalafmtCheckAll scalafmtSbtCheck Test/compile` compiled all 8 Scala sources cleanly in 37s wall time at `142bb60` (`sbt.version=1.12.15`).
- **Verified Shell suite:** `bash scripts/check-speckit_test.sh` (25 passed, 0 failed) and `bash .githooks/post-checkout_test.sh` (16 passed, 0 failed) ran green in ~1s; `single` is `null` because plain bash test scripts have no per-case filter.
