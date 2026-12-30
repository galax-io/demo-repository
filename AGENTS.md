# demo-repository — Agent Guide

Self-contained Gatling multi-protocol E2E demo stand and reference guide: one order scenario in Java/Maven and Kotlin/Gradle (`examples/`), and Scala/sbt scenarios for HTTP, JDBC/PostgreSQL, Kafka (plain and Avro with Confluent Schema Registry), and AMQP/RabbitMQ, running against local Docker Compose profiles and inspected with Gatling HTML reports and `galaxio report gatling`.

## Role

Maintainer of the public demo stand and Diátaxis reference guide for Galaxio Gatling load testing. The principles of this repository are in `.specify/memory/constitution.md`.

## Stack

Scala 2.13.18, sbt 1.12.15, Gatling 3.13.5, `gatling-sbt` 4.19.1, `gatling-picatinny` 1.31.0, `gatling-jdbc-plugin` 1.8.0 (PostgreSQL driver 42.7.13), `gatling-kafka-plugin` 2.2.0, `gatling-amqp-plugin` 1.4.0, `sbt-schema-registry-plugin` 1.12.0, Confluent Avro serializers 7.9.10, Docker Compose (`go-httpbin`, PostgreSQL, Apache Kafka, Confluent Schema Registry, RabbitMQ, Redis, WireMock stubs of Vault and an invoice service), the runtime image of the `runner` service in `docker-compose.yml`, `galaxio report gatling`, Scala Steward (`scala-steward.yml`).

## Structure

`src/test/scala/org/galaxio/performance/demo/showcase/` -> `showcase.scala` (protocol catalog and `-Dprotocols` selector), simulations (`Debug`, `Stability`, `MaxPerformance`, `MixedLoad`, `GatlingRunner`), `cases/` (`HttpActions`, `OrderPayload`, `JdbcActions`, `KafkaActions`, `KafkaAvroActions`, `AmqpActions`, `CheckoutActions`, `StockActions`), `feeders/` (`HttpFeeders`, `OrderFeeder`, `CheckoutFeeders`), `scenarios/`, `storage/` (`CustomerSessions`); `src/test/resources/` -> `gatling.conf`, `logback.xml`, `simulation.conf`, `avro/order.avsc`, `data/search-queries.csv`, `profiles/storefront.yaml`, `templates/shipment.json`; `stand/wiremock/mappings/` -> answers of the Vault and invoice service stubs; `stand/catalog/mappings/` -> answer of the service with a known limit; `docker-compose.yml` -> local stand with profiles `jdbc`, `kafka`, `amqp`, `picatinny`, `catalog`, `all`; `examples/java-maven/`, `examples/kotlin-gradle/` -> complete projects of their own, with the same versions of Gatling and the plugins as `project/Dependencies.scala`; `schema-registry-sbt2/` -> sbt 2 project that downloads the schema with `sbt-schema-registry-plugin` 2.x (the released pre-release, or the build of the 2.x candidate check) for the `kafka-avro` simulations; `docs/` -> English Diátaxis reference documentation; `build.sbt`, `project/` -> build and dependencies.

## Architecture

One `-Dprotocols` parameter selects scenarios (`http` default; `jdbc`, `kafka`, `kafka-avro`, `amqp`, `all` = `http,jdbc,kafka,amqp`). Every scenario verifies end-to-end delivery against lightweight local containers bound to `127.0.0.1`. `Debug` runs one user per selected protocol (plus a one-off JDBC table creation user) with strict assertions. `Stability` and `MaxPerformance` read load shape from `SimulationConfig` and emit Picatinny's load banner via `logback.xml`. `MixedLoad` ignores `-Dprotocols`: it runs browsing, new, and returning customers at once and shows the Picatinny features; by default it needs only `httpbin`. Results are written by Gatling's `console` and `file` writers and read via the HTML report or `galaxio report gatling`. Divergences from `templates-gatling` (`scala-sbt`) are documented in `docs/explanation/templates-gatling.md`.

## Test Model

The test rules are the constitution's Principle II (The Stand Is the Test) and Principle XII (User-Perspective E2E Only). There is no unit test suite: the live stand is the test. Every project compiles with warnings as errors, every request checks its answer, a pull request runs the simulations that its change can reach (`scripts/affected.sh`), and every simulation runs daily and by hand before a release; a change that adds a project or a simulation adds its run to CI. CI also runs shared shell/lint/security checks.

| Layer | What it covers |
|---|---|
| stand | end-to-end delivery checks for HTTP, JDBC, Kafka, Kafka Avro, and AMQP; `Stability` for load-shape changes |
| examples | `Debug` and `Stability` of every project in `examples/` |
| runtime image | identical execution inside the `runner` service |
| tutorials | every page of `docs/tutorials/` with code, followed as a reader does, up to the first step that needs an account; `examples/tutorials/` equals the pages; the same for the pages of `docs/how-to/` that have a directory in `examples/how-to/` |
| pipelines | the commands of the CI examples in the documents, with requirements that are met and one that is not |
| shell | git hooks, shared kit, rules, and lesson code checks; the refusals of `scripts/candidate.sh`; the runs that `scripts/affected.sh` chooses |

## Boundaries

**Always:** comment how each user-facing Galaxio feature works and why it is configured this way (without commenting every Gatling action); prefer published `galax-io` tools and plugins before third-party alternatives; bind stand ports to `127.0.0.1`; pin every dependency, image tag, and GitHub Action SHA; keep `build.sbt`, `project/`, and `.github/workflows/` authoritative; keep documentation in English and aligned with code.

**Ask first**, when the task or its spec does not already say so: a new or upgraded dependency, a breaking change of documented parameters or request names, a change to how releases are built or published, a license change.

**Never:** merge code that does not compile or a request that does not check its answer; add unit tests or internal plugin tests; reintroduce InfluxDB, Grafana, or Graphite; leave a user-facing Galaxio feature unexplained (see constitution Principle X); comment every action or generic Gatling basics; use comments to hide a hack or workaround; commit real credentials or private infrastructure details.

## Release

The demo publishes no Maven/sbt artifact; `version` in `build.sbt` is not a release. Pushing a `vX.Y.Z` tag on `main` or `release/X.Y.0` triggers `.github/workflows/release.yml`, which creates a GitHub Release with `git-cliff` notes from `cliff.toml`. Failed releases are re-run manually via `workflow_dispatch` with the existing tag.
