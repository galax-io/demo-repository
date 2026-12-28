# demo-repository

> **This is a teaching project.** Focused on Galaxio load-testing features: comments explain how each user-facing Galaxio feature works and why it is configured this way, rather than commenting every Gatling action. See [docs/explanation/teaching-comments.md](docs/explanation/teaching-comments.md).

Self-contained Gatling multi-protocol E2E load-testing demo stand and Diátaxis reference guide for the Galaxio ecosystem. It demonstrates native Gatling scenarios for HTTP, JDBC (PostgreSQL), Kafka (plain JSON and Avro with Confluent Schema Registry), and AMQP (RabbitMQ) against lightweight local Docker Compose services, inspected with Gatling HTML reports and `galaxio report gatling`.

> **Local-only credentials:** The stand uses fixed demo credentials (`postgres`/`postgres`, `guest`/`guest`) that are acceptable only for local, throwaway runs on `127.0.0.1`. Do not reuse them in shared or production environments.

> **New to Galaxio?** Start with the tutorial [Create a Project and Get Your First Report](docs/tutorials/first-report.md): from an empty directory to a report, with only Docker installed.

## Prerequisites

- `git`
- Docker with Compose v2 (`docker compose`)
- Optional (only for running directly on the host instead of the runtime image): JDK 17, `sbt` (version pinned in `project/build.properties`), and `galaxio` CLI (`0.21.0` or newer; preinstalled in the runtime image)

## Quick Start in the Runtime Image

Run the default HTTP stand and `Debug` simulation without installing JDK or `sbt` (5 commands from clone to report):

```bash
git clone https://github.com/galax-io/demo-repository.git
cd demo-repository
docker compose up -d --wait
chmod -R a+rwX .
docker compose run --rm runner \
  'umask 000 && sbt -batch -DbaseUrl=http://httpbin:8080 "Gatling/testOnly org.galaxio.performance.demo.showcase.Debug" && galaxio report gatling'
```

The `runner` service in `docker-compose.yml` pins the image tag. The image is not required: see [how to use your own image or `sbt`](docs/tutorials/setup.md#use-your-own-tools). See [docs/how-to/run-in-runtime-image.md](docs/how-to/run-in-runtime-image.md) for all-protocol commands, UID `65532` permissions, and first-run dependency download notes.

## Quick Start with Host `sbt`

```bash
docker compose up -d --wait
sbt "Gatling/testOnly org.galaxio.performance.demo.showcase.Debug"
galaxio report gatling
```

Stop the stand and remove its containers and volumes when finished:

```bash
docker compose --profile all down -v
```

## Java and Kotlin

[`examples/java-maven`](examples/java-maven) and [`examples/kotlin-gradle`](examples/kotlin-gradle) send one order over HTTP and through PostgreSQL, Kafka, and RabbitMQ. Each is a complete project with its own wrapper, so JDK 17 is all you install:

```bash
docker compose --profile all up -d --wait
cd examples/java-maven
./mvnw gatling:test -Dgatling.simulationClass=org.galaxio.performance.demo.orders.Debug
```

See [How to Load-Test from Java or Kotlin](docs/how-to/java-kotlin.md) for Gradle and for starting your own project.

## Compose Profiles and `-Dprotocols`

Without a profile, `docker compose up -d --wait` starts only `httpbin`. Add a Compose profile to start protocol targets, and pass the matching `-Dprotocols` list to `sbt`:

| Compose profile | Services started (in addition to `httpbin`) | `-Dprotocols` value |
| --- | --- | --- |
| *(none)* | — | `http` (default) |
| `jdbc` | `postgres` | `jdbc` |
| `kafka` | `kafka`, `order-service`, `schema-registry` | `kafka`, `kafka-avro` |
| `amqp` | `rabbitmq` | `amqp` |
| `picatinny` | `redis`, `wiremock` | — (used by `MixedLoad` with `-DpicatinnyStand=true`) |
| `catalog` | `catalog` | — (used by the tutorial [Find the Maximum and Confirm Stability](docs/tutorials/limit.md)) |
| `all` | `postgres`, `kafka`, `order-service`, `schema-registry`, `rabbitmq`, `redis`, `wiremock`, `catalog` | `all` (`http,jdbc,kafka,amqp`) |

`kafka-avro` is kept outside `all` because you register and download the Avro schema first:

```bash
docker compose --profile kafka up -d --wait
sbt "Compile / schemaRegistryRegister" "Compile / schemaRegistryDownload"
sbt -Dprotocols=kafka-avro "Gatling/testOnly org.galaxio.performance.demo.showcase.Debug"
```

## Simulations

All simulations live in `org.galaxio.performance.demo.showcase`:

| Simulation | Load shape | Assertions |
| --- | --- | --- |
| `Debug` | 1 user per selected protocol (plus 1 setup user for JDBC table creation), max 1 minute | Zero failed requests and at least 1 successful check request per selected protocol |
| `Stability` | Ramp `0` to `intensity` over `rampDuration`, then constant `intensity` for `stageDuration` | None |
| `MaxPerformance` | `stagesNumber` steps up to `intensity`, each lasting `stageDuration` with `rampDuration` ramps | None |
| `MixedLoad` | Browsing visitors at `intensity`, new customers at `checkoutIntensity`, and returning customers from the second run on; each ramps over `rampDuration`, then stays constant for `stageDuration` | None |

`intensity` applies to each selected protocol. `MixedLoad` ignores `-Dprotocols`: it needs only `httpbin` and shows the features of Picatinny together, see [docs/reference/picatinny.md](docs/reference/picatinny.md). `Stability`, `MaxPerformance`, and `MixedLoad` print the Picatinny load banner (`Picatinny Gatling Run`, `Workload`) without extra environment variables.

## Parameters

Defaults are defined in `src/test/resources/simulation.conf` and overridden via JVM `-D` properties:

| Parameter | Default (host) | Compose network value |
| --- | --- | --- |
| `protocols` | `http` | — |
| `baseUrl` | `http://localhost:8080` | `http://httpbin:8080` |
| `intensity` | `60 rpm` | — |
| `stagesNumber` | `3` | — |
| `rampDuration` | `15 seconds` | — |
| `stageDuration` | `30 seconds` | — |
| `testDuration` | `3 minutes` | — |
| `pacing` | `1 second` | — |
| `scenarioName` | `HTTP showcase flow` | — |
| `dbUrl` | `jdbc:postgresql://localhost:5432/postgres` | `jdbc:postgresql://postgres:5432/postgres` |
| `dbUser` | `postgres` | — |
| `dbPassword` | `postgres` | — |
| `kafkaUrl` | `localhost:9092` | `kafka:19092` |
| `kafkaTopic` | `myTopic` | — |
| `schemaRegistryUrl` | `http://localhost:8081` | `http://schema-registry:8081` |
| `orderSchema` | `target/schemas/myTopic.avro-value-1.avsc` | — |
| `amqpHost` | `localhost` | `rabbitmq` |
| `amqpPort` | `5672` | — |
| `amqpLogin` | `guest` | — |
| `amqpPassword` | `guest` | — |
| `amqpQueue` | `my_queue` | — |
| `checkoutIntensity` | `20 rpm` | — |
| `sessionStore` | `file` (or `redis`, `postgres`) | — |
| `picatinnyStand` | `false` | — |
| `redisHost` | `localhost` | `redis` |
| `redisPort` | `6379` | — |
| `invoiceUrl` | `https://localhost:8443` | `https://wiremock:8443` |
| `vaultUrl` | `http://localhost:8200` | `http://wiremock:8080` |
| `vaultRoleId` | `demo-role` | — |
| `vaultSecretId` | `demo-secret-id` | — |
| `jwtSecret` | `demo-jwt-secret-of-the-local-stand` | — |

## Published Ports

Every port binds strictly to `127.0.0.1`:

| Service | Host port | Purpose |
| --- | --- | --- |
| `httpbin` | `8080` | HTTP target |
| `postgres` | `5432` | PostgreSQL JDBC target |
| `kafka` | `9092` | Apache Kafka host listener (`kafka:19092` inside Compose) |
| `schema-registry` | `8081` | Confluent Schema Registry API |
| `rabbitmq` | `5672` | AMQP 0-9-1 broker |
| `rabbitmq` | `15672` | RabbitMQ management UI |
| `redis` | `6379` | Shared stock and saved sessions of `MixedLoad` |
| `catalog` | `8082` | A service that gives about 40 answers per second |
| `wiremock` | `8200`, `8443` | Stubs of Vault (HTTP) and of the XML invoice service (HTTPS) |

## Reading Results

Every run writes Gatling's `console` and `file` outputs under `target/gatling/<simulation>-<timestamp>/`:

- **Gatling HTML report:** open `target/gatling/<run>/index.html` in a browser.
- **CLI summary and stats JSON:** run `galaxio report gatling` (or `galaxio report gatling -o stats --overwrite` to generate `<run>/js/stats.json`).

Note that `galaxio report gatling` does not return a pass/fail verdict on requests; Gatling assertions and the `sbt` exit code decide whether a run passed. See [docs/how-to/read-results.md](docs/how-to/read-results.md).

## Canary

The [`canary` workflow](.github/workflows/canary.yml) runs every simulation of every protocol in the runtime image on a daily schedule, on pull requests and on pushes to `main`. See [docs/how-to/canary.md](docs/how-to/canary.md).

## Documentation

Full documentation follows Diátaxis and lives in [docs/README.md](docs/README.md):

- [Tutorial: Create a project and get your first report](docs/tutorials/first-report.md)
- [Tutorial: Turn an OpenAPI description into a load test](docs/tutorials/openapi.md)
- [Tutorial: Run a load test in GitHub Actions](docs/tutorials/ci.md)
- [Tutorial: Add a scenario with an AI agent](docs/tutorials/agent.md)
- [Tutorial: First run](docs/tutorials/first-run.md)
- Tutorials on the protocol plugins: [PostgreSQL](docs/tutorials/jdbc.md), [Kafka](docs/tutorials/kafka.md), and [RabbitMQ](docs/tutorials/amqp.md), after one [setup](docs/tutorials/setup.md)
- Tutorials on `gatling-picatinny`: [a realistic checkout](docs/tutorials/checkout.md) and [requirements with a verdict](docs/tutorials/requirements.md)
- [Tutorial: Find the maximum and confirm stability](docs/tutorials/limit.md)
- [Tutorial: Upgrade a project](docs/tutorials/upgrade.md) and the [versions tested together](docs/reference/versions.md)
- How-to guides on the plugins: [database operations](docs/how-to/jdbc-operations.md), [Kafka replies](docs/how-to/kafka-replies.md), and [Avro with a Schema Registry](docs/how-to/kafka-avro.md)
- [All how-to guides](docs/README.md#how-to-guides)
- [Reference](docs/README.md#reference)
- [Explanation](docs/README.md#explanation)

## Contributing and License

See [CONTRIBUTING.md](CONTRIBUTING.md) for local checks and pull request guidelines.

This project is licensed under the [Apache License 2.0](LICENSE).
