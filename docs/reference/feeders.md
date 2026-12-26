# Reference: Feeders

The repository uses three feeders under `src/test/scala/org/galaxio/performance/demo/showcase/feeders/`.

## CSV Search Queries (`HttpFeeders`)

Reads `src/test/resources/data/search-queries.csv` circularly with columns `requestName`, `query`, and `page`.

Source: [src/test/scala/org/galaxio/performance/demo/showcase/feeders/HttpFeeders.scala](../../src/test/scala/org/galaxio/performance/demo/showcase/feeders/HttpFeeders.scala)

```scala
  val searchQueries: BatchableFeederBuilder[String] = csv("data/search-queries.csv").circular
```

The first records:

```text
requestName -> landing-search,    query -> load testing,      page -> 1
requestName -> comparison-search, query -> gatling picatinny, page -> 2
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

One record:

```text
orderId    -> 7059a9ef-d159-4d90-9567-1bd40c890e6e
customerId -> customer-cc187f16-2b5d-42bf-a3c9-b4a19d58b978
sku        -> sku-PfGC73noLd
quantity   -> 3
```

- `orderId` is used as the JDBC primary key, Kafka message key, and AMQP `messageId`.
- `customerId` is used in HTTP order preview payloads.
- `sku` and `quantity` are verified end to end on read-back in every protocol.

## Customer Data (`CheckoutFeeders`)

Extends the order feeder for `MixedLoad` with Faker fields and with values read once per run from external sources.

Source: [src/test/scala/org/galaxio/performance/demo/showcase/feeders/CheckoutFeeders.scala](../../src/test/scala/org/galaxio/performance/demo/showcase/feeders/CheckoutFeeders.scala)

```scala
  val customers: Feeder[Any] =
    OrderFeeder.orders
      .withGenerated(
        "fullName"    -> Faker.person.fullName(),
        "email"       -> Faker.internet.email(),
        "phone"       -> Faker.phone.mobile(Country.US),
        "amount"      -> Faker.finance.amount(BigDecimal(10), BigDecimal(500)),
        "loginCookie" -> Faker.uuid.string.map(id => s"cart=$id; Path=/; HttpOnly"),
      )
      .withDefaults((runId ++ region ++ partnerKey).toSeq: _*)
```

One record, with `DEMO_REGION=eu` and `-DpicatinnyStand=true`:

```text
orderId     -> 00ef190c-f1e3-45c2-b668-5256560b380c
customerId  -> customer-584a93be-5bcb-442a-8b1b-1ee3cd611355
sku         -> sku-Ocfgh7gvk1
quantity    -> 3
fullName    -> Robert Smirnov
email       -> gabriel.garcia.4Y83hr@example.com
phone       -> +16465012368
amount      -> 95.80
loginCookie -> cart=14872529-1d3b-403a-8a14-4f83a2640504; Path=/; HttpOnly
runId       -> 1c9f3c04-0c06-43f6-a4d0-b099b65d58df
region      -> eu
partnerKey  -> partner-key-from-vault
```

The last three fields are the same for every virtual user of a run:

| Field | Source answer | Record | Without the source |
| --- | --- | --- | --- |
| `runId` | `HttpJsonFeeder`: `GET /uuid` answers `{"uuid": "1c9f3c04-…"}` | `runId -> 1c9f3c04-…` | The simulation does not start; nor does it without the field `uuid` |
| `region` | `EnvFeeder`: variable `DEMO_REGION=eu` | `region -> eu` | `region -> local` |
| `partnerKey` | `VaultFeeder`: secret `secret/partner`, only with `picatinnyStand = true` | `partnerKey -> partner-key-from-vault` | The simulation does not start; nor does it without the key. With `picatinnyStand = false` the value is `partner-key-from-defaults` |
