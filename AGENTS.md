# demo-repository — Agent Guide

Self-contained Gatling multi-protocol E2E demo stand and reference guide: Scala/sbt scenarios for HTTP, JDBC/PostgreSQL, Kafka (plain and Avro with Confluent Schema Registry), and AMQP/RabbitMQ, running against local Docker Compose profiles and inspected with Gatling HTML reports and `galaxio report gatling`.

## Role

Maintainer of the public demo stand and Diátaxis reference guide for Galaxio Gatling load testing. The principles of this repository are in `.specify/memory/constitution.md`.

## Stack

Scala 2.13.18, sbt 1.12.15, Gatling 3.13.5, `gatling-sbt` 4.19.1, `gatling-picatinny` 1.31.0, `gatling-jdbc-plugin` 1.8.0 (PostgreSQL driver 42.7.13), `gatling-kafka-plugin` 2.2.0, `gatling-amqp-plugin` 1.3.0, `sbt-schema-registry-plugin` 1.12.0, Confluent Avro serializers 7.9.10, Docker Compose (`go-httpbin`, PostgreSQL, Apache Kafka, Confluent Schema Registry, RabbitMQ), the runtime image of the `runner` service in `docker-compose.yml`, `galaxio report gatling`, Scala Steward (`scala-steward.yml`).

## Commands

```bash
# hooks   scripts/install-hooks.sh once per clone (brew install lefthook sbt shfmt); the hook runs lefthook.yml, CI checks the same
# test    rc=0; for t in scripts/*_test.sh .githooks/*_test.sh; do bash "$t" || rc=1; done; [ "$rc" = 0 ]
# compile sbt -batch Test/compile
# format  sbt -batch scalafmtCheckAll scalafmtSbtCheck
# up      docker compose up -d --wait                              # base HTTP target (httpbin)
# up-all  docker compose --profile all up -d --wait                # httpbin, postgres, kafka, schema-registry, rabbitmq
# schema  sbt -batch "Compile / schemaRegistryRegister" "Compile / schemaRegistryDownload"
# run     sbt -batch "Gatling/testOnly org.galaxio.performance.demo.showcase.Debug"
# run-all sbt -batch -Dprotocols=all "Gatling/testOnly org.galaxio.performance.demo.showcase.Debug"
# report  galaxio report gatling                                   # reads target/gatling/<run>/simulation.log
# canary  bash scripts/canary.sh run http && bash scripts/canary.sh report target/canary   # one protocol in the runtime image
# down    docker compose --profile all down -v
```

A change is done when the tests above pass and the jobs of `lefthook.yml`, the formatters and linters, find nothing; run them by hand where the hook does not run.

## Structure

`src/test/scala/org/galaxio/performance/demo/showcase/` -> `showcase.scala` (protocol catalog and `-Dprotocols` selector), simulations (`Debug`, `Stability`, `MaxPerformance`, `GatlingRunner`), `cases/` (`HttpActions`, `OrderPayload`, `JdbcActions`, `KafkaActions`, `KafkaAvroActions`, `AmqpActions`), `feeders/` (`HttpFeeders`, `OrderFeeder`), `scenarios/`; `src/test/resources/` -> `gatling.conf`, `logback.xml`, `simulation.conf`, `avro/order.avsc`, `data/search-queries.csv`; `docker-compose.yml` -> local stand with profiles `jdbc`, `kafka`, `amqp`, `all`; `docs/` -> English Diátaxis reference documentation; `build.sbt`, `project/` -> build and dependencies.

## Architecture

One `-Dprotocols` parameter selects scenarios (`http` default; `jdbc`, `kafka`, `kafka-avro`, `amqp`, `all` = `http,jdbc,kafka,amqp`). Every scenario verifies end-to-end delivery against lightweight local containers bound to `127.0.0.1`. `Debug` runs one user per selected protocol (plus a one-off JDBC table creation user) with strict assertions. `Stability` and `MaxPerformance` read load shape from `SimulationConfig` and emit Picatinny's load banner via `logback.xml`. Results are written by Gatling's `console` and `file` writers and read via the HTML report or `galaxio report gatling`. Divergences from `templates-gatling` (`scala-sbt`) are documented in `docs/explanation/templates-gatling.md`.

## Test Model

The test rules are the constitution's Principle II (The Stand Is the Test) and Principle XII (User-Perspective E2E Only). There is no unit test suite: the live stand is the test. CI compiles simulations, runs shared shell/lint/security checks, and the `canary` workflow runs every simulation of every protocol.

| Layer | What it covers | Run |
|---|---|---|
| stand | end-to-end delivery checks for HTTP, JDBC, Kafka, Kafka Avro, and AMQP | `# up-all`, `# schema`, `# run-all`, `# report`; `Stability` for load-shape changes |
| runtime image | identical execution inside the `runner` service | `README.md` quick start and `docs/how-to/run-in-runtime-image.md` |
| shell | git hooks, shared kit, and rules checks | `# test`, `bash scripts/check-rules.sh`, `bash scripts/check-speckit.sh` |

## Boundaries

**Always:** comment how each user-facing Galaxio feature works and why it is configured this way (without commenting every Gatling action); prefer published `galax-io` tools and plugins before third-party alternatives; bind stand ports to `127.0.0.1`; pin every dependency, image tag, and GitHub Action SHA; keep `build.sbt`, `project/`, and `.github/workflows/` authoritative; keep documentation in English and aligned with code.

**Ask first**, when the task or its spec does not already say so: a new or upgraded dependency, a breaking change of documented parameters or request names, a change to how releases are built or published, a license change.

**Never:** add unit tests or internal plugin tests; reintroduce InfluxDB, Grafana, or Graphite; leave a user-facing Galaxio feature unexplained (see constitution Principle X); comment every action or generic Gatling basics; use comments to hide a hack or workaround; commit real credentials or private infrastructure details.

## Release

The demo publishes no Maven/sbt artifact; `version` in `build.sbt` is not a release. Pushing a `vX.Y.Z` tag on `main` or `release/X.Y.0` triggers `.github/workflows/release.yml`, which creates a GitHub Release with `git-cliff` notes from `cliff.toml`. Failed releases are re-run manually via `workflow_dispatch` with the existing tag.
