# Tutorial: Load-Test Kafka with Avro and a Schema Registry

In this tutorial our load test will send orders in Avro instead of JSON. The schema of the order lives in a Schema Registry: `sbt-schema-registry-plugin` puts it there and brings it back, and `gatling-kafka-plugin` sends the messages. At the end we will try to break the schema and see who stops us.

We continue where [Load-Test Kafka with `gatling-kafka-plugin`](kafka.md) ended: the package `kafkaorders` is in `demo-repository`, and the systems are running. The simulations run in the Galaxio runtime image; [your own image or `sbt`](setup.md#use-your-own-tools) works as well.

## 1. Put the Schema into the Registry

An Avro message is only bytes: without its schema nobody can read it. The schema of our order is already in the project, in `src/test/resources/avro/order.avsc`: an `orderId`, a `sku`, and a `quantity`. The file `build.sbt` says under which name it goes to the registry, `myTopic.avro-value`: values in the topic `myTopic.avro`.

We register the schema, and then download it the way a team does that did not write it:

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DschemaRegistryUrl=http://schema-registry:8081 "Compile / schemaRegistryRegister" "Compile / schemaRegistryDownload"'
```

```bash
ls target/schemas
```

```text
myTopic.avro-value-1.avsc
```

Notice the `1` in the name of the file: the registry keeps versions, and the project asks for this one.

## 2. Send an Order in Avro

We replace `src/test/scala/org/galaxio/performance/kafkaorders/cases/KafkaActions.scala`:

```scala
package org.galaxio.performance.kafkaorders.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.apache.avro.Schema
import org.apache.avro.generic.{GenericData, GenericRecord}
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.kafka.Predef._

import java.io.File
import scala.jdk.CollectionConverters._

object KafkaActions {

  private val topic  = s"${getStringParam("kafkaTopic")}.avro"
  private val schema = new Schema.Parser().parse(new File(getStringParam("orderSchema")))

  avroSerde.configure(
    Map[String, Any](
      "schema.registry.url"   -> getStringParam("schemaRegistryUrl"),
      "auto.register.schemas" -> false,
    ).asJava,
    false,
  )

  val createOrder: ChainBuilder = exec { session =>
    val order = new GenericData.Record(schema)
    order.put("orderId", session("orderId").as[String])
    order.put("sku", session("sku").as[String])
    order.put("quantity", session("quantity").as[Int])
    session.set("order", order)
  }

  val orderRoundTrip: ChainBuilder = exec(
    kafka("Kafka Avro order round trip").requestReply
      .requestTopic(topic)
      .replyTopic(topic)
      .send[String, GenericRecord]("#{orderId}", "#{order}")
      .check(
        avroBody[GenericRecord].transform(_.get("orderId").toString).is("#{orderId}"),
        avroBody[GenericRecord].transform(_.get("sku").toString).is("#{sku}"),
      ),
  )
}
```

What is new here:

- `schema` is read from the downloaded file; the parameter `orderSchema` in `src/test/resources/simulation.conf` holds its path.
- `avroSerde` comes with the plugin and turns a record into bytes and back. With `auto.register.schemas` set to `false`, it only uses schemas that are in the registry and never adds one by accident.
- `createOrder` fills a record from the data of the user and keeps it in the session, and `send` takes it from there.
- `avroBody` gives the reply to a check as a record, so we compare its fields.

We build the order before we send it. We replace `src/test/scala/org/galaxio/performance/kafkaorders/scenarios/KafkaScenario.scala`:

```scala
package org.galaxio.performance.kafkaorders.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.demo.showcase.feeders.OrderFeeder
import org.galaxio.performance.kafkaorders.cases.KafkaActions

object KafkaScenario {
  def apply(): ScenarioBuilder = scenario("Kafka order flow")
    .feed(OrderFeeder.orders)
    .exec(KafkaActions.createOrder)
    .exec(KafkaActions.orderRoundTrip)
}
```

The connection and `Debug` from the previous lesson stay as they are:

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DschemaRegistryUrl=http://schema-registry:8081 -DkafkaUrl=kafka:19092 "Gatling/testOnly org.galaxio.performance.kafkaorders.Debug" && galaxio report gatling'
```

```text
> Kafka Avro order round trip |    1 |    1 |    0
[info] Simulation Debug successful.
requests    1 (1 ok, 0 failed)
```

Notice that the time of this request includes the work with Avro: if the registry is slow, the first messages show it.

## 3. Try to Break the Schema

Somebody decides that a quantity should be text. We replace `src/test/resources/avro/order.avsc`:

```json
{
  "type": "record",
  "name": "DemoOrder",
  "namespace": "org.galaxio.performance.demo",
  "fields": [
    { "name": "orderId", "type": "string" },
    { "name": "sku", "type": "string" },
    { "name": "quantity", "type": "string" }
  ]
}
```

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DschemaRegistryUrl=http://schema-registry:8081 "Compile / schemaRegistryRegister"'
```

```text
[error] (Compile / schemaRegistryRegister) 1 registration(s) failed
```

```bash
echo $?
```

```text
1
```

The registry refused, and a longer line above says why: `TYPE_MISMATCH`, the new type is not compatible with the old one. A consumer with the new schema could not read the orders that are already in the topic.

A new field with a default value does no harm: whoever reads an old order gets the default. We replace `src/test/resources/avro/order.avsc` once more:

```json
{
  "type": "record",
  "name": "DemoOrder",
  "namespace": "org.galaxio.performance.demo",
  "fields": [
    { "name": "orderId", "type": "string" },
    { "name": "sku", "type": "string" },
    { "name": "quantity", "type": "int" },
    { "name": "comment", "type": "string", "default": "" }
  ]
}
```

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DschemaRegistryUrl=http://schema-registry:8081 "Compile / schemaRegistryRegister"'
```

```text
[info] Registered myTopic.avro-value → schema ID 2
```

The registry has two versions now, and our test still works with the first. This is what happens in real life, when one service moves on earlier than another. We check it under load, with `Stability` from the previous lesson:

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DschemaRegistryUrl=http://schema-registry:8081 -DkafkaUrl=kafka:19092 "Gatling/testOnly org.galaxio.performance.kafkaorders.Stability" && galaxio report gatling'
```

```text
> Kafka Avro order round trip |   37 |   37 |    0
[info] Simulation Stability successful.
requests    37 (37 ok, 0 failed)
```

## What We Have Now

We have a load test that speaks Avro, takes its schema from the registry, and keeps working when the schema moves on. The finished code is in [`examples/tutorials/kafka-avro`](../../examples/tutorials/kafka-avro): we can compare it with ours.

To move the test itself to version 2, see [Register, Download, and Evolve Avro Schemas](../how-to/avro-schema-registry.md). Everything about the two plugins is in the documentation of [`sbt-schema-registry-plugin`](https://github.com/galax-io/sbt-schema-registry-plugin) and [`gatling-kafka-plugin`](https://github.com/galax-io/gatling-kafka-plugin).
