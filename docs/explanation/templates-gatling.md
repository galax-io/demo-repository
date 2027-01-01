# Explanation: Relationship to `templates-gatling`

This repository starts from the `templates-gatling` `scala-sbt` template pinned at revision `f1bb53c` (the template files for `scala-sbt` did not change since `667508b`).

Readers coming from `galaxio template init gatling/scala-sbt` recognize the package layout (`cases/`, `scenarios/`), simulation classes (`Debug`, `Stability`, `MaxPerformance`, `GatlingRunner`), `showcase.scala`, `.scalafmt.conf`, `scalacOptions`, `janino`, and baseline versions (`Scala 2.13.18`, `sbt 1.12.15`, `Gatling 3.13.5`, `gatling-sbt 4.19.1`, `gatling-picatinny 1.32.1`, `gatling-jdbc-plugin 1.8.0`, `postgresql 42.7.13`, `gatling-kafka-plugin 2.2.0`).

The versions of the Galaxio libraries go the other way: a release comes to this repository first, and `templates-gatling` takes it from a commit whose [canary](../how-to/canary.md) is green.

## Intentional Divergences (`D-1` through `D-15`)

Per the repository constitution (Principle III), `demo-repository` may extend the generated skeleton to demonstrate end-to-end delivery across every plugin. Every divergence from `scala-sbt` at `f1bb53c` is recorded here:

| ID | In `templates-gatling` (`scala-sbt` @ `f1bb53c`) | In `demo-repository` | Location |
| --- | --- | --- | --- |
| `D-1` | Protocols are selected at template generation time and all enabled protocols run on every simulation | Runtime `-Dprotocols` selector (`http` default; `all` = `http,jdbc,kafka,amqp`; `kafka-avro` opt-in) | `showcase.scala`, simulations, `simulation.conf` |
| `D-2` | Kafka and AMQP only publish; JDBC only runs `create table` | Full end-to-end delivery checks: written/sent data is read back and asserted | `cases/`, `scenarios/`, `showcase.scala` |
| `D-3` | `Debug`: zero failed requests and at least 1 successful request overall; limited by `testDuration` | Zero failed requests and at least 1 successful check request per selected protocol; capped at 1 minute | `Debug.scala` |
| `D-4` | Kafka overlay adds a direct `kafka-streams` dependency | Omitted; not needed by the demo scenarios | `project/Dependencies.scala` |
| `D-5` | No Avro support; Confluent resolver appears only in `build.sbt` | `kafka-avro` variant adds `io.confluent` Avro serializers, the Confluent resolver, `schemaRegistryUrl`, `orderSchema`, and `sbt-schema-registry-plugin` 2.x directly in the root `sbt` 2 build | `build.sbt`, `project/plugins.sbt`, `simulation.conf`, `avro/`, `KafkaAvro*` |
| `D-6` | `gatling.conf` includes the deprecated `graphite` writer and default report indicators | Only `console` and `file` writers; explicit report indicators | `src/test/resources/gatling.conf` |
| `D-7` | `simulation.conf` includes `baseAuthUrl` and `wsBaseUrl` | Unused parameters removed | `src/test/resources/simulation.conf` |
| `D-8` | Directories `cases/` and `scenarios/` only | Adds `feeders/` and `data/search-queries.csv` | `feeders/`, `src/test/resources/data/` |
| `D-9` | HTTP scenario performs a single `GET /` status check | Multi-step flow with feeders, echoed JSON checks, and custom headers | `HttpActions.scala`, `HttpScenario.scala`, `showcase.scala` |
| `D-10` | Default parameter values come from template generation inputs | Values tailored to the local Docker Compose stand | `src/test/resources/simulation.conf` |
| `D-11` | `logback.xml` switches between console, rolling file, and Graylog via `<if>` blocks | Console output and Picatinny diagnostics logger only, no `<if>` blocks or Graylog | `src/test/resources/logback.xml` |
| `D-12` | No local stand or handbook | Adds `docker-compose.yml` and Diátaxis `docs/` | repository root |
| `D-13` | No scheduled verification | A `runner` service with the runtime image, `scripts/canary.sh`, and the `canary` workflow | `docker-compose.yml`, `scripts/`, `.github/workflows/canary.yml` |
| `D-14` | `gatling-amqp-plugin` `1.3.0` | `gatling-amqp-plugin` `1.5.0` | `project/Dependencies.scala` |
| `D-15` | `Debug`, `Stability`, and `MaxPerformance` only | Adds `MixedLoad`, which shows the features of Picatinny together, with a Redis and WireMock profile | `MixedLoad.scala`, `Checkout*`, `StockActions.scala`, `storage/`, `profiles/`, `templates/`, `stand/wiremock/` |
| `D-16` | No suppression of deprecation warnings at this revision | `@nowarn` in Scala, `@SuppressWarnings` in Java and `@Suppress` in Kotlin around the plugin calls that newer releases mark as deprecated, until the next major releases | `cases/`, `showcase.scala`, `examples/`, `docs/tutorials/`, `docs/how-to/` |
| `D-17` | `project/build.properties` pins `sbt.version=1.12.15` | Uses `sbt.version=2.1.4` and `.sbtopts` (`--server`) so `sbt-schema-registry-plugin` 2.x runs in the same build; `Gatling / target` stays at `target/gatling`, and `Gatling / javaOptions` is marked `Def.uncached` so sbt 2 does not cache away runtime `-D` overrides | `project/build.properties`, `.sbtopts`, `build.sbt` |

## Files Kept Aligned with `scala-sbt` @ `f1bb53c`

- `.scalafmt.conf`
- `scalacOptions` in `build.sbt` (including `-Xfatal-warnings`)
- `janino` (`3.1.12`)
- `GatlingRunner.scala` (same behavior; carries an educational comment per [teaching-comments.md](teaching-comments.md))

Educational comments explaining non-obvious actions across the stand, build, and scenarios follow constitution Principle X and [This Is a Teaching Project](teaching-comments.md).
