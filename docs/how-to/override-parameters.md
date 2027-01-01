# How-to: Override Parameters at Runtime

All defaults live in `src/test/resources/simulation.conf` and can be overridden with JVM `-D` system properties without editing files.

## Select Protocols

Run only HTTP (default):

```bash
sbt "Gatling/testOnly org.galaxio.performance.demo.showcase.Debug"
```

Run a subset (comma-separated, duplicates are ignored):

```bash
docker compose --profile jdbc --profile kafka up -d --wait
sbt -Dprotocols=jdbc,kafka "Gatling/testOnly org.galaxio.performance.demo.showcase.Debug"
```

Run all base protocols (`http`, `jdbc`, `kafka`, `amqp`):

```bash
docker compose --profile all up -d --wait
sbt -Dprotocols=all "Gatling/testOnly org.galaxio.performance.demo.showcase.Debug"
```

An empty `-Dprotocols=` or unknown protocol name fails immediately and lists the allowed values (`http`, `jdbc`, `kafka`, `kafka-avro`, `amqp`, `all`).

## Override Target Addresses

When running inside the Docker Compose network (for example via [Run in the Runtime Image](run-in-runtime-image.md)), override the addresses to use Compose service names:

```bash
sbt -Dprotocols=all \
  -DbaseUrl=http://httpbin:8080 \
  -DdbUrl=jdbc:postgresql://postgres:5432/postgres \
  -DkafkaUrl=kafka:19092 \
  -DamqpHost=rabbitmq \
  "Gatling/testOnly org.galaxio.performance.demo.showcase.Debug"
```

## Shorten Load Shape for Quick Checks

`Stability` and `MaxPerformance` read `intensity`, `stagesNumber`, `rampDuration`, `stageDuration`, and `testDuration`:

```bash
sbt -Dintensity="30 rpm" -DrampDuration="5 seconds" -DstageDuration="10 seconds" -DtestDuration="20 seconds" \
  "Gatling/testOnly org.galaxio.performance.demo.showcase.Stability"
```

## Override `schemaRegistryUrl` for Both Build and Simulation

Pass `-DschemaRegistryUrl` to both the schema tasks and `Gatling/testOnly`:

```bash
(cd schema-registry-sbt2 && sbt -DschemaRegistryUrl=http://schema-registry:8081 schemaRegistryRegister schemaRegistryDownload)
sbt -Dprotocols=kafka-avro -DkafkaUrl=kafka:19092 -DschemaRegistryUrl=http://schema-registry:8081 \
  "Gatling/testOnly org.galaxio.performance.demo.showcase.Debug"
```

## Source Configuration

Source: [src/test/resources/simulation.conf](../../src/test/resources/simulation.conf)

```hocon
# Comma-separated protocol selector: http (default), jdbc, kafka, kafka-avro, amqp, all.
protocols = "http"

baseUrl = "http://localhost:8080"
intensity = "60 rpm"
stagesNumber = 3
rampDuration = 15 seconds
stageDuration = 30 seconds
testDuration = 3 minutes
pacing = 1 second
scenarioName = "HTTP showcase flow"
```
