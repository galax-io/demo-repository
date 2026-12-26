# Reference: Checks

Every request in this stand asserts both transport success and payload/delivery integrity.

| Protocol | Request name | Check |
| --- | --- | --- |
| HTTP | `GET /json` | `status.is(200)`, `jsonPath("$.slideshow.title").is("Sample Slide Show")`, saves `slideshowAuthor` |
| HTTP | `GET /get` | `status.is(200)`, echoed `query`, `page`, and `requestName` |
| HTTP | `GET /headers` | `status.is(200)`, `jsonPath("$.headers.Host").exists` |
| HTTP | `POST /anything/orders/preview` | `status.is(200)`, echoed `customerId`, `items[0].sku`, `searchContext.query` |
| HTTP | `GET /status/200` | `status.is(200)` |
| JDBC | `JDBC SELECT order` | `allResults.transform(...)` verifies exact `sku:quantity` read back from PostgreSQL |
| Kafka | `Kafka order round trip` | `jsonPath("$.orderId").is("#{orderId}")`, `jsonPath("$.sku").is("#{sku}")` |
| Kafka Avro | `Kafka Avro order round trip` | `avroBody[GenericRecord].transform(_.get("sku").toString).is("#{sku}")` |
| AMQP | `AMQP order round trip` | `jsonPath("$.orderId").is("#{orderId}")`, `jsonPath("$.sku").is("#{sku}")` |

## Example: HTTP Echo Check

Source: [src/test/scala/org/galaxio/performance/demo/showcase/cases/HttpActions.scala](../../src/test/scala/org/galaxio/performance/demo/showcase/cases/HttpActions.scala)

```scala
      .check(status.is(200))
      .check(jsonPath("$.json.customerId").is("#{customerId}"))
      .check(jsonPath("$.json.items[0].sku").is("#{sku}"))
      .check(jsonPath("$.json.searchContext.query").is("#{query}")),
```

## Example: Kafka Avro Check

Source: [src/test/scala/org/galaxio/performance/demo/showcase/cases/KafkaAvroActions.scala](../../src/test/scala/org/galaxio/performance/demo/showcase/cases/KafkaAvroActions.scala)

```scala
      .check(
        avroBody[GenericRecord].transform(_.get("sku").toString).is("#{sku}"),
      ),
```
