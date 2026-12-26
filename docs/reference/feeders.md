# Reference: Feeders

The repository uses three feeders under `src/test/scala/org/galaxio/performance/demo/showcase/feeders/`.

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

## Customer Data (`CheckoutFeeders`)

Extends the order feeder for `MixedLoad` with Faker fields and with values read once per run from external sources.

Source: [src/test/scala/org/galaxio/performance/demo/showcase/feeders/CheckoutFeeders.scala](../../src/test/scala/org/galaxio/performance/demo/showcase/feeders/CheckoutFeeders.scala)

```scala
  def customers: Feeder[Any] =
    OrderFeeder.orders
      .withGenerated(
        "fullName"    -> Faker.person.fullName(),
        "email"       -> Faker.internet.email(),
        "phone"       -> Faker.phone.mobile(Country.US),
        "amount"      -> Faker.finance.amount(BigDecimal(10), BigDecimal(500)),
        "loginCookie" -> Faker.uuid.string.map(id => s"cart=$id; Path=/; HttpOnly"),
      )
      .withDefaults(runContext.toSeq: _*)
```

| Field | Source | Without the source |
| --- | --- | --- |
| `runId` | `HttpJsonFeeder`, field `uuid` of `GET /uuid` | The simulation does not start |
| `region` | `EnvFeeder`, variable `DEMO_REGION` | `local` |
| `partnerKey` | `VaultFeeder`, secret `secret/partner`, only with `picatinnyStand = true` | `partner-key-from-defaults` |
