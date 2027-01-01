# Reference: Project Layout

The repository preserves the `templates-gatling` (`scala-sbt`) layout and adds `feeders/`, `docker-compose.yml`, and `docs/`.

```text
.
├── build.sbt                          # dependencies, Confluent resolver
├── catalog-info.yaml                  # Backstage component metadata and galaxio.io/uses.* links
├── docker-compose.yml                 # local stand (httpbin default + jdbc/kafka/amqp/picatinny/all profiles)
├── docs/                              # English Diátaxis handbook
├── examples/
│   ├── how-to/                        # code of the guides in docs/how-to/ that have some
│   ├── java-maven/                    # one order through all four protocols, in Java with Maven
│   ├── kotlin-gradle/                 # the same scenario in Kotlin with Gradle
│   └── tutorials/                     # finished code of each lesson in docs/tutorials/
├── project/
│   ├── build.properties               # pinned sbt 1.12.15
│   ├── Dependencies.scala             # pinned Gatling, Picatinny, plugins, PostgreSQL, Confluent Avro
│   └── plugins.sbt                    # gatling-sbt, sbt-scalafmt
├── schema-registry-sbt2/              # sbt 2 project: registers and downloads the Avro schema
├── stand/catalog/mappings/             # answer of the service with a known limit
├── stand/wiremock/mappings/            # answers of the Vault and invoice service stubs
├── src/test/resources/
│   ├── avro/order.avsc                # DemoOrder Avro schema
│   ├── data/search-queries.csv        # deterministic CSV feeder data
│   ├── gatling.conf                   # console and file writers, report thresholds
│   ├── profiles/storefront.yaml       # Picatinny load profile of MixedLoad
│   ├── templates/shipment.json        # request body sent with postTemplate
│   ├── logback.xml                    # console appender and Picatinny diagnostics banner
│   └── simulation.conf                # default parameters and load profile values
└── src/test/scala/org/galaxio/performance/demo/showcase/
    ├── Debug.scala                    # 1 user per selected protocol, strict assertions
    ├── GatlingRunner.scala            # IDE entry point launching Debug
    ├── MaxPerformance.scala           # stepped load simulation using SimulationConfig
    ├── MixedLoad.scala                # browsing, checkout, and returning customers at once
    ├── Stability.scala                # ramp + constant load simulation using SimulationConfig
    ├── showcase.scala                 # protocol catalog, lazy protocols, -Dprotocols parser
    ├── cases/
    │   ├── AmqpActions.scala          # AMQP request-reply JSON delivery check
    │   ├── CheckoutActions.scala      # JWT, JSON and XML bodies, file template
    │   ├── HttpActions.scala          # HTTP status and echoed JSON checks
    │   ├── JdbcActions.scala          # CREATE TABLE, INSERT, parameterized SELECT check
    │   ├── KafkaActions.scala         # Kafka plain JSON request-reply check
    │   ├── KafkaAvroActions.scala     # Kafka Avro GenericRecord request-reply check
    │   ├── OrderPayload.scala         # shared JSON order payload formatter
    │   └── StockActions.scala         # Redis commands as scenario steps
    ├── feeders/
    │   ├── CheckoutFeeders.scala      # Faker, HTTP, environment, and Vault data in one record
    │   ├── HttpFeeders.scala          # circular CSV feeder
    │   └── OrderFeeder.scala          # Picatinny GeneratedFeeder / Faker order generator
    ├── storage/
    │   └── CustomerSessions.scala     # sessions kept between runs, choice of the storage backend
    └── scenarios/
        ├── AmqpScenario.scala
        ├── CheckoutScenario.scala
        ├── HttpScenario.scala
        ├── JdbcScenario.scala
        ├── KafkaAvroScenario.scala
        └── KafkaScenario.scala
```

## Build Settings

Source: [project/plugins.sbt](../../project/plugins.sbt)

```scala
addSbtPlugin("io.gatling"    % "gatling-sbt"  % "4.19.1")
addSbtPlugin("org.scalameta" % "sbt-scalafmt" % "2.6.2")
```

The schema registry plugin is in a build of its own, which runs on `sbt` 2:

Source: [schema-registry-sbt2/project/plugins.sbt](../../schema-registry-sbt2/project/plugins.sbt)

```scala
addSbtPlugin("org.galaxio" % "sbt-schema-registry-plugin" % "2.0.0")

resolvers += "Confluent" at "https://packages.confluent.io/maven/"
```
