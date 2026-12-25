# Reference: Feeders

The repository uses two feeders under `src/test/scala/org/galaxio/performance/demo/showcase/feeders/`.

## CSV Search Queries (`HttpFeeders`)

Reads `src/test/resources/data/search-queries.csv` circularly with columns `requestName`, `query`, and `page`.

Source: [src/test/scala/org/galaxio/performance/demo/showcase/feeders/HttpFeeders.scala](../../src/test/scala/org/galaxio/performance/demo/showcase/feeders/HttpFeeders.scala)

```scala
  val searchQueries: BatchableFeederBuilder[String] = csv("data/search-queries.csv").circular
```

## Generated Order Data (`OrderFeeder`)

Uses Picatinny's `GeneratedFeeder` and `Faker` to produce a unique `orderId` (UUID), `customerId`, `sku`, and `quantity` (`1` to `3`) for every virtual user across HTTP, JDBC, Kafka, Kafka Avro, and AMQP scenarios.

Source: [src/test/scala/org/galaxio/performance/demo/showcase/feeders/OrderFeeder.scala](../../src/test/scala/org/galaxio/performance/demo/showcase/feeders/OrderFeeder.scala)

```scala
  val orders: Feeder[Any] = GeneratedFeeder(
    "orderId"    -> Faker.uuid.string,
    "customerId" -> Faker.uuid.string.map(id => s"customer-$id"),
    "sku"        -> Faker.commerce.sku("sku"),
    "quantity"   -> Faker.number.int(1, 3),
  )
```

- `orderId` is used as the JDBC primary key, Kafka message key, and AMQP `messageId`.
- `customerId` is used in HTTP order preview payloads.
- `sku` and `quantity` are verified end to end on read-back in every protocol.
