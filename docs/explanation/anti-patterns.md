# Explanation: Anti-Patterns and What to Do Instead

Each pattern below describes a common mistake in Gatling multi-protocol suites in prose and shows the idiomatic approach used in this repository.

## 1. Fire-and-Forget Broker Scenarios

**Anti-pattern:** Sending a Kafka or AMQP message and counting the request as green without reading it back. Brokers accept messages that go to the wrong topic, drop silently when a RabbitMQ queue does not exist, or fail serialization downstream.

**Do this instead:** Use `requestReply` with correlation keys and assert fields in the returned payload.

Source: [src/test/scala/org/galaxio/performance/demo/showcase/cases/KafkaActions.scala](../../src/test/scala/org/galaxio/performance/demo/showcase/cases/KafkaActions.scala)

```scala
    kafka("Kafka order round trip").requestReply
      .requestTopic(kafkaTopic)
      .replyTopic(kafkaTopic)
      .send[String, String]("#{orderId}", "#{kafkaPayload}")
      .check(
        jsonPath("$.orderId").is("#{orderId}"),
        jsonPath("$.sku").is("#{sku}"),
      ),
```

## 2. Relying Only on `global.failedRequests` in `Debug`

**Anti-pattern:** Checking only `global.failedRequests.count.lte(0)` and `global.successfulRequests.count.gte(1)` across the whole run. A protocol that crashes before sending a request or is silently skipped leaves `failedRequests` at zero while another protocol satisfies the global success count.

**Do this instead:** Assert at least one successful check request for every selected protocol.

Source: [src/test/scala/org/galaxio/performance/demo/showcase/Debug.scala](../../src/test/scala/org/galaxio/performance/demo/showcase/Debug.scala)

```scala
  private val checkAssertions = Seq(global.failedRequests.count.lte(0)) ++
    selected.map(entry => details(entry.checkRequest).successfulRequests.count.gte(1))
```

## 3. Leaving AMQP Queues with `autoDelete = true`

**Anti-pattern:** Declaring a RabbitMQ queue with the plugin default `autoDelete = true`. The broker deletes the queue as soon as the last consumer disconnects between runs.

**Do this instead:** Declare a durable, non-auto-delete queue explicitly on the protocol.

Source: [src/test/scala/org/galaxio/performance/demo/showcase/showcase.scala](../../src/test/scala/org/galaxio/performance/demo/showcase/showcase.scala)

```scala
    .declare(queue(amqpQueue, durable = true, exclusive = false, autoDelete = false))
```

## 4. Writing Custom Random Data Generators

**Anti-pattern:** Building ad-hoc feeders with `scala.util.Random` or deprecated `Random*Feeder` helpers that trigger warnings under `-Xfatal-warnings`.

**Do this instead:** Use Picatinny's `GeneratedFeeder` and `Faker`.

Source: [src/test/scala/org/galaxio/performance/demo/showcase/feeders/OrderFeeder.scala](../../src/test/scala/org/galaxio/performance/demo/showcase/feeders/OrderFeeder.scala)

```scala
  val orders: Feeder[Any] = GeneratedFeeder(
    "orderId"    -> Faker.uuid.string,
    "customerId" -> Faker.uuid.string.map(id => s"customer-$id"),
    "sku"        -> Faker.commerce.sku("sku"),
    "quantity"   -> Faker.number.int(1, 3),
  )
```

## 5. Keeping Deprecated Graphite Writers or Unused Parameters

**Anti-pattern:** Retaining the removed OSS `graphite` DataWriter in `gatling.conf` on Gatling `3.13+`, or leaving dead keys such as `baseAuthUrl` and `wsBaseUrl` in `simulation.conf`.

**Do this instead:** Use Gatling's `console` and `file` writers together with `galaxio report gatling`, and keep only parameters read by code or build settings.

Source: [src/test/resources/gatling.conf](../../src/test/resources/gatling.conf)

```hocon
  data {
    # Only console and file writers are enabled: Gatling 3.12+ removed the legacy OSS metrics writer.
    # simulation.log produced by `file` feeds both the HTML report and `galaxio report gatling`.
    writers = [console, file]
  }
```

## 6. Hard-Coding Target Addresses or Publishing Ports on `0.0.0.0`

**Anti-pattern:** Hard-coding `localhost` URLs inside scenario code (preventing container runs) or exposing demo credentials on all network interfaces.

**Do this instead:** Read addresses from `SimulationConfig` / `-D` overrides and bind Compose ports strictly to `127.0.0.1`.

Source: [docker-compose.yml](../../docker-compose.yml)

```yaml
    ports:
      - "127.0.0.1:5432:5432"
```
