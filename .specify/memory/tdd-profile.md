---
detected_at: feat/BCKLG-1612-public-demo-repository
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
      - src/test/scala/org/galaxio/performance/demo/showcase/feeders/HttpFeeders.scala
      - src/test/scala/org/galaxio/performance/demo/showcase/feeders/OrderFeeder.scala
      - src/test/scala/org/galaxio/performance/demo/showcase/cases/OrderPayload.scala
  shell:
    cwd: .
    runner: bash
    single: null
    file: 'bash {file}'
    suite: 'rc=0; for t in scripts/*_test.sh .githooks/*_test.sh; do bash "$t" || rc=1; done; [ "$rc" = 0 ]'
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
suite_seconds: 2
---

# TDD Stack Profile

## Conventions to match

### Scala / Gatling (`src/test/scala/`)

- `demo-repository` targets Scala `2.13.18`, sbt `1.12.15`, Gatling `3.13.5`, `gatling-sbt` `4.19.1`, and `gatling-picatinny` `1.31.0`, plus `gatling-jdbc-plugin` `1.8.0` (`postgresql` `42.7.13`), `gatling-kafka-plugin` `2.2.0`, `gatling-amqp-plugin` `1.3.0`, `sbt-schema-registry-plugin` `1.12.0`, and Confluent Avro serializers `7.9.10`.
- There is no unit test framework (`src/test/scala/` holds Gatling E2E simulations only). Verification runs `sbt -batch scalafmtCheckAll scalafmtSbtCheck Test/compile` and executes simulations against the local Docker Compose stand (`httpbin` and profiles `jdbc`, `kafka`, `amqp`, `all`), then inspects `simulation.log` with `galaxio report gatling`.
- `Debug` asserts zero failed requests and at least one successful check request for every selected protocol. `Stability` and `MaxPerformance` emit Picatinny's load banner through `src/test/resources/logback.xml`.
- Exemplar: `src/test/scala/org/galaxio/performance/demo/showcase/Debug.scala`.

### Shell (`scripts/`, `.githooks/`)

- Hermetic bash test scripts (`scripts/*_test.sh`, `.githooks/*_test.sh`) guard shared repository hooks, rules, and workflow files.
- Exemplar: `scripts/check-speckit_test.sh`.
