# How to Load-Test from Java or Kotlin

Use the examples when your team writes Java or Kotlin and your system has an HTTP API, a database, or queues. Both send one order over HTTP and through PostgreSQL, Kafka, and RabbitMQ, and check that it arrives. You need Docker with Compose v2 and JDK 17; Maven and Gradle come with the wrappers.

## Run the Example of Your Build Tool

Start the stand from the root of the repository:

```bash
docker compose --profile all up -d --wait
```

If you use Java with Maven:

```bash
cd examples/java-maven
./mvnw gatling:test -Dgatling.simulationClass=org.galaxio.performance.demo.orders.Debug
```

If you use Kotlin with Gradle:

```bash
cd examples/kotlin-gradle
./gradlew gatlingRun --simulation org.galaxio.performance.demo.orders.Debug
```

`Debug` places one order and passes when all seven requests succeed:

```text
Global: count of failed events is 0.0 : true (actual : 0.0)
Global: count of successful events is 7.0 : true (actual : 7.0)
```

To send a steady stream of orders, run `Stability` in place of `Debug`. The HTML report is in `target/gatling/` with Maven and in `build/reports/gatling/` with Gradle.

## Point It at Your System

To run against another address, replace the defaults of `simulation.conf`:

```bash
./mvnw gatling:test -Dgatling.simulationClass=org.galaxio.performance.demo.orders.Stability \
  -DbaseUrl=https://api.example.com -Dintensity="120 rpm"
```

To change what is sent, edit these files; the Kotlin project has the same ones:

- the requests, in `cases/`;
- the body of the order, in `cases/OrderPayload`;
- the generated data, in `feeders/OrderFeeder`;
- the order of the steps, in `scenarios/OrderScenario`.

If your system lacks one of the protocols, remove its step from `OrderScenario`, its protocol from `Debug` and `Stability`, and its dependency from the build file. The seven of the assertion in `Debug` changes with the steps.

## Start Your Own Project

If your system has a database or queues, copy the example directory out of this repository: it is a complete project.

If you need only HTTP, or another pair of language and build tool, create a project with [`galaxio`](https://github.com/galax-io/galaxio-cli):

```bash
galaxio template init gatling/java-gradle --set Name=orders-api -d ./perf-tests
```

The templates are `java-maven`, `java-gradle`, `kotlin-maven`, `kotlin-gradle`, `scala-sbt`, and `scala-gradle`.

## Stop the Stand

```bash
docker compose --profile all down -v
```

Some Picatinny features have no Java or Kotlin API; [Picatinny Integration](../reference/picatinny.md) names them.
