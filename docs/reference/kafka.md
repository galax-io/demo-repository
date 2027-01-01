# Reference: Kafka Protocol

The `kafka` and `kafka-avro` protocols use `gatling-kafka-plugin` `2.2.0` against Apache Kafka `3.9.2` in KRaft mode (Compose profile `kafka` or `all`).

## Dual Listeners

`docker-compose.yml` configures two plaintext listeners so the same broker works from both the host and Compose containers:

- Host: `localhost:9092` (`HOST://localhost:9092`)
- Compose network: `kafka:19092` (`INTERNAL://kafka:19092`)

Source: [docker-compose.yml](../../docker-compose.yml)

```yaml
      KAFKA_LISTENERS: HOST://0.0.0.0:9092,INTERNAL://0.0.0.0:19092,CONTROLLER://0.0.0.0:9093
      KAFKA_ADVERTISED_LISTENERS: HOST://localhost:9092,INTERNAL://kafka:19092
      KAFKA_LISTENER_SECURITY_PROTOCOL_MAP: HOST:PLAINTEXT,INTERNAL:PLAINTEXT,CONTROLLER:PLAINTEXT
```

## Protocol Definition

Source: [src/test/scala/org/galaxio/performance/demo/showcase/showcase.scala](../../src/test/scala/org/galaxio/performance/demo/showcase/showcase.scala)

```scala
  lazy val kafkaProtocol: Protocol = kafka
    .producerSettings(
      Map(
        ProducerConfig.ACKS_CONFIG              -> "1",
        ProducerConfig.BOOTSTRAP_SERVERS_CONFIG -> kafkaUrl,
      ),
    )
    .consumeSettings(
      Map(
        ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG -> kafkaUrl,
        ConsumerConfig.AUTO_OFFSET_RESET_CONFIG -> "latest",
      ),
    )
    .timeout(10.seconds)
```

## Plain JSON Request-Reply

The broker auto-creates `myTopic` (`kafkaTopic`). `requestReply` publishes and consumes on the same topic using `orderId` as the key, asserting the echoed `orderId` and `sku`.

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

## Avro with Schema Registry

The `kafka-avro` variant uses `sbt-schema-registry-plugin` `2.0.0`, in the `sbt` 2 project `schema-registry-sbt2/`, and Confluent Schema Registry `7.9.5` with `auto.register.schemas = false`. See [Register, Download, and Evolve Avro Schemas](../how-to/avro-schema-registry.md).

## Parameters

| Property | Default | Compose network |
| --- | --- | --- |
| `kafkaUrl` | `localhost:9092` | `kafka:19092` |
| `kafkaTopic` | `myTopic` | — |
| `schemaRegistryUrl` | `http://localhost:8081` | `http://schema-registry:8081` |
| `orderSchema` | `target/schemas/myTopic.avro-value-1.avsc` | — |
