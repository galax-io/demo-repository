# Reference: Project Layout

The repository preserves the `templates-gatling` (`scala-sbt`) layout and adds `feeders/`, `docker-compose.yml`, and `docs/`.

```text
.
├── build.sbt                          # dependencies, Confluent resolver, Schema Registry settings
├── catalog-info.yaml                  # Backstage component metadata and galaxio.io/uses.* links
├── docker-compose.yml                 # local stand (httpbin default + jdbc/kafka/amqp/all profiles)
├── docs/                              # English Diátaxis handbook
├── project/
│   ├── build.properties               # pinned sbt 1.12.15
│   ├── Dependencies.scala             # pinned Gatling, Picatinny, plugins, PostgreSQL, Confluent Avro
│   └── plugins.sbt                    # gatling-sbt, sbt-scalafmt, sbt-schema-registry-plugin
├── src/test/resources/
│   ├── avro/order.avsc                # DemoOrder Avro schema
│   ├── data/search-queries.csv        # deterministic CSV feeder data
│   ├── gatling.conf                   # console and file writers, report thresholds
│   ├── logback.xml                    # console appender and Picatinny diagnostics banner
│   └── simulation.conf                # default parameters and load profile values
└── src/test/scala/org/galaxio/performance/demo/showcase/
    ├── Debug.scala                    # 1 user per selected protocol, strict assertions
    ├── GatlingRunner.scala            # IDE entry point launching Debug
    ├── MaxPerformance.scala           # stepped load simulation using SimulationConfig
    ├── Stability.scala                # ramp + constant load simulation using SimulationConfig
    ├── showcase.scala                 # protocol catalog, lazy protocols, -Dprotocols parser
    ├── cases/
    │   ├── AmqpActions.scala          # AMQP request-reply JSON delivery check
    │   ├── HttpActions.scala          # HTTP status and echoed JSON checks
    │   ├── JdbcActions.scala          # CREATE TABLE, INSERT, parameterized SELECT check
    │   ├── KafkaActions.scala         # Kafka plain JSON request-reply check
    │   ├── KafkaAvroActions.scala     # Kafka Avro GenericRecord request-reply check
    │   └── OrderPayload.scala         # shared JSON order payload formatter
    ├── feeders/
    │   ├── HttpFeeders.scala          # circular CSV feeder
    │   └── OrderFeeder.scala          # Picatinny GeneratedFeeder / Faker order generator
    └── scenarios/
        ├── AmqpScenario.scala
        ├── HttpScenario.scala
        ├── JdbcScenario.scala
        ├── KafkaAvroScenario.scala
        └── KafkaScenario.scala
```

## Build Settings

Source: [project/plugins.sbt](../../project/plugins.sbt)

```scala
// Confluent resolver is required here because sbt-schema-registry-plugin resolves Confluent client artifacts at build time.
resolvers ++= Seq(
  "Confluent" at "https://packages.confluent.io/maven/",
)

addSbtPlugin("io.gatling"    % "gatling-sbt"                % "4.19.1")
addSbtPlugin("org.scalameta" % "sbt-scalafmt"               % "2.6.2")
addSbtPlugin("org.galaxio"   % "sbt-schema-registry-plugin" % "1.12.0")
```
