# Reference: Assertions

`Debug` is the gate simulation. It enforces zero failed requests globally and at least one successful check request for every selected protocol.

Source: [src/test/scala/org/galaxio/performance/demo/showcase/Debug.scala](../../src/test/scala/org/galaxio/performance/demo/showcase/Debug.scala)

```scala
  private val checkAssertions = Seq(global.failedRequests.count.lte(0)) ++
    selected.map(entry => details(entry.checkRequest).successfulRequests.count.gte(1))

  setUp(
    selected.map(_.debugPopulation()): _*,
  ).maxDuration(1.minute)
    .assertions(checkAssertions: _*)
```

## Per-Protocol Check Requests

| Protocol | `checkRequest` asserted in `Debug` |
| --- | --- |
| `http` | `POST /anything/orders/preview` |
| `jdbc` | `JDBC SELECT order` |
| `kafka` | `Kafka order round trip` |
| `kafka-avro` | `Kafka Avro order round trip` |
| `amqp` | `AMQP order round trip` |

## Exit Codes

`sbt "Gatling/testOnly org.galaxio.performance.demo.showcase.Debug"` exits non-zero when:

- Any request fails (`KO`).
- Any selected protocol records zero successful check requests (even if a crash produced zero `KO` entries).
- A selected service is unreachable or does not return a reply within timeout.
- `-Dprotocols` is empty or contains an unknown protocol name.
- `-Dprotocols=kafka-avro` is selected without the downloaded schema file at `orderSchema`.

`Stability` and `MaxPerformance` intentionally define no assertions, matching `templates-gatling`.
