# How to Send Avro Messages with a Schema Registry

Use this guide when your topics hold Avro and the schemas live in a Schema Registry. Choose how to write the message in your test:

| Your situation | Use |
| --- | --- |
| the schema belongs to another team, or you test many topics | [a record](#send-a-record): fields by name, no class to maintain |
| many scenarios work with the same message | [a case class](#send-a-case-class): the compiler checks the fields |
| there is no registry | [`avro4s`](https://github.com/galax-io/gatling-kafka-plugin/blob/main/docs/how-to/use-avro-and-schema-registry.md#option-1-scala-case-classes-with-avro4s): the schema comes from the case class; it needs one more dependency |

## Why Download the Schema with `sbt-schema-registry-plugin`

`gatling-kafka-plugin` writes and reads Avro while the test runs, but your code needs the schema to build a message. You can copy the `.avsc` file into the project by hand. Then somebody has to notice when the owner of the topic changes it. `sbt-schema-registry-plugin` takes the schema from the registry, the same one your services use:

| By hand | With the plugin |
| --- | --- |
| you copy the file from the registry or from another team | one command downloads it |
| nobody can tell which version the copy is | the version is written in `build.sbt` and in the file name |
| schemas that the schema refers to are copied one by one | they are downloaded too |
| a change that breaks consumers shows after it is registered | [one command checks it before](avro-schema-registry.md#check-that-a-new-schema-breaks-nobody) |

It runs before the test, as an `sbt` task, and sends no messages.

You need the demo project with its systems running: [Set Up the Demo Project](../tutorials/setup.md). The simulations run in the Galaxio runtime image; [your own image or `sbt`](../tutorials/setup.md#use-your-own-tools) works as well.

## Get the Schema

### 1. Add the Plugin

The demo project has it already. In your own project, add these lines:

Source: [project/plugins.sbt](../../project/plugins.sbt)

```scala
resolvers ++= Seq(
  "Confluent" at "https://packages.confluent.io/maven/",
)
```

```scala
addSbtPlugin("org.galaxio"   % "sbt-schema-registry-plugin" % "1.12.0")
```

Then tell it where the registry is, with the setting `schemaRegistryUrl` in `build.sbt`. The default is `http://localhost:8081`. A registry with a password also needs `schemaRegistryAuth`, see [Connect to a Secured Registry](https://github.com/galax-io/sbt-schema-registry-plugin/blob/main/docs/how-to/connect-secured-registry.md).

### 2. Find the Subject

A registry keeps every schema under a subject, usually the name of the topic with `-value` or `-key`. Ask which subjects there are. The registry of the stand is empty at first, so register the schema of the demo project before; skip that with your own registry:

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DschemaRegistryUrl=http://schema-registry:8081 "Compile / schemaRegistryRegister" "Compile / schemaRegistryListSubjects"'
```

```text
[info] Found 1 subject(s):
[info]   myTopic.avro-value  (versions: 1, compat: (default))
```

### 3. Name the Subject and Its Version

Source: [build.sbt](../../build.sbt)

```scala
    schemaRegistrySubjects      := Seq(
      RegistrySubject("myTopic.avro-value", 1),
    ),
```

Name a version that your services use. A fixed version keeps two runs comparable.

### 4. Download and Use It

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DschemaRegistryUrl=http://schema-registry:8081 "Compile / schemaRegistryDownload"'
```

The schema is now in `target/schemas/myTopic.avro-value-1.avsc`: the subject, then the version. The parameter `orderSchema` in `src/test/resources/simulation.conf` points to this file, and the code below reads it. When you move to a new version, change the number in `build.sbt` and in `orderSchema`, and download again.

In CI, run `schemaRegistryDownload` before the simulation. The test still needs the registry while it runs, to find the id of the schema.

### With sbt 2: Download with Plugin 2.0

Version 2.0 of the plugin runs on sbt 2 only, and the simulations of the demo project run on sbt 1. So it has a project of its own in [`schema-registry-sbt2/`](../../schema-registry-sbt2/build.sbt). 2.0.0-M1 is a pre-release: it downloads schemas and does not register them yet.

It asks the same registry for the same subject and version, and writes the same file, so the rest of this guide stays as it is. A file that is already there is kept, so remove it to see 2.0 download:

```bash
docker compose run --rm runner \
  'umask 000 && rm -rf target/schemas && cd schema-registry-sbt2 && sbt -batch -DschemaRegistryUrl=http://schema-registry:8081 schemaRegistryDownload'
```

## Connect to Kafka and the Registry

Create `src/test/scala/org/galaxio/performance/avroorders/avroorders.scala`:

```scala
package org.galaxio.performance

import org.apache.kafka.clients.consumer.ConsumerConfig
import org.apache.kafka.clients.producer.ProducerConfig
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.kafka.Predef._
import org.galaxio.gatling.kafka.protocol.KafkaProtocolBuilder

import scala.concurrent.duration.DurationInt

package object avroorders {

  @scala.annotation.nowarn("cat=deprecation")
  val kafkaProtocol: KafkaProtocolBuilder = kafka
    .producerSettings(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG -> getStringParam("kafkaUrl"))
    .consumeSettings(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG -> getStringParam("kafkaUrl"))
    .timeout(10.seconds)
}
```

Create `src/test/scala/org/galaxio/performance/avroorders/OrderAvro.scala`:

```scala
package org.galaxio.performance.avroorders

import org.apache.avro.Schema
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.kafka.Predef._

import java.io.File
import scala.jdk.CollectionConverters._

@scala.annotation.nowarn("cat=deprecation")
object OrderAvro {

  val topic: String = "myTopic.avro"

  val schema: Schema = new Schema.Parser().parse(new File(getStringParam("orderSchema")))

  avroSerde.configure(
    Map(
      "schema.registry.url"   -> getStringParam("schemaRegistryUrl"),
      "auto.register.schemas" -> "false",
    ).asJava,
    false,
  )
}
```

Newer releases of the plugin mark these calls as deprecated, and the project treats a warning as an error. `@scala.annotation.nowarn` keeps it building until the next major release replaces the calls.

`avroSerde` comes with the plugin and has to know the registry before the first message. Leave `auto.register.schemas` at `false`: a load test should never add a schema to a shared registry by accident.

## Send a Record

Create `src/test/scala/org/galaxio/performance/avroorders/cases/OrderAsRecord.scala`:

```scala
package org.galaxio.performance.avroorders.cases

import io.gatling.core.Predef._
import io.gatling.core.session.Expression
import io.gatling.core.structure.ChainBuilder
import org.apache.avro.generic.{GenericRecord, GenericRecordBuilder}
import org.galaxio.gatling.kafka.Predef._
import org.galaxio.performance.avroorders.OrderAvro

@scala.annotation.nowarn("cat=deprecation")
object OrderAsRecord {

  private val order: Expression[GenericRecord] = session =>
    new GenericRecordBuilder(OrderAvro.schema)
      .set("orderId", session("orderId").as[String])
      .set("sku", session("sku").as[String])
      .set("quantity", session("quantity").as[Int])
      .build()

  val sendOrder: ChainBuilder = exec(
    kafka("Order as a record").requestReply
      .requestTopic(OrderAvro.topic)
      .replyTopic(OrderAvro.topic)
      .send[String, GenericRecord]("#{orderId}", order)
      .check(avroBody[GenericRecord].transform(_.get("sku").toString).is("#{sku}")),
  )
}
```

`build()` fails if a field without a default value is missing. Nothing is sent then, and Gatling lists an error that it does not count as a failed request. Require a number of requests as well as no failures, or such a mistake can pass unnoticed.

## Send a Case Class

Tell the plugin once how your class becomes a record and back. Create `src/test/scala/org/galaxio/performance/avroorders/Order.scala`:

```scala
package org.galaxio.performance.avroorders

import org.apache.avro.generic.{GenericRecord, GenericRecordBuilder}
import org.apache.kafka.common.serialization.{Deserializer, Serde, Serdes, Serializer}
import org.galaxio.gatling.kafka.Predef.avroSerde

case class Order(orderId: String, sku: String, quantity: Int)

@scala.annotation.nowarn("cat=deprecation")
object Order {

  private val serializer: Serializer[Order] = (topic, order) =>
    avroSerde
      .serializer()
      .serialize(
        topic,
        new GenericRecordBuilder(OrderAvro.schema)
          .set("orderId", order.orderId)
          .set("sku", order.sku)
          .set("quantity", order.quantity)
          .build(),
      )

  private val deserializer: Deserializer[Order] = (topic, bytes) => {
    val record: GenericRecord = avroSerde.deserializer().deserialize(topic, bytes)
    Order(record.get("orderId").toString, record.get("sku").toString, record.get("quantity").asInstanceOf[Int])
  }

  implicit val orderSerde: Serde[Order] = Serdes.serdeFrom(serializer, deserializer)
}
```

After that, requests and checks work with the class. Create `src/test/scala/org/galaxio/performance/avroorders/cases/OrderAsClass.scala`:

```scala
package org.galaxio.performance.avroorders.cases

import io.gatling.core.Predef._
import io.gatling.core.session.Expression
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.kafka.Predef._
import org.galaxio.performance.avroorders.{Order, OrderAvro}

@scala.annotation.nowarn("cat=deprecation")
object OrderAsClass {

  private val order: Expression[Order] = session =>
    Order(session("orderId").as[String], session("sku").as[String], session("quantity").as[Int])

  val sendOrder: ChainBuilder = exec(
    kafka("Order as a class").requestReply
      .requestTopic(OrderAvro.topic)
      .replyTopic(OrderAvro.topic)
      .send[String, Order]("#{orderId}", order)
      .check(avroBody[Order].is(order)),
  )
}
```

## Run It

Create `src/test/scala/org/galaxio/performance/avroorders/scenarios/AvroScenarios.scala`:

```scala
package org.galaxio.performance.avroorders.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.avroorders.cases._
import org.galaxio.performance.demo.showcase.feeders.OrderFeeder

object AvroScenarios {
  val asRecord: ScenarioBuilder = scenario("As a record").feed(OrderFeeder.orders).exec(OrderAsRecord.sendOrder)
  val asClass: ScenarioBuilder  = scenario("As a class").feed(OrderFeeder.orders).exec(OrderAsClass.sendOrder)
}
```

Create `src/test/scala/org/galaxio/performance/avroorders/Debug.scala`:

```scala
package org.galaxio.performance.avroorders

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.kafka.Predef._
import org.galaxio.performance.avroorders.scenarios.AvroScenarios

class Debug extends Simulation {

  setUp(
    AvroScenarios.asRecord.inject(atOnceUsers(5)),
    AvroScenarios.asClass.inject(atOnceUsers(5)),
  ).protocols(kafkaProtocol)
    .maxDuration(testDuration)
    .assertions(global.failedRequests.count.is(0))
}
```

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DkafkaUrl=kafka:19092 -DschemaRegistryUrl=http://schema-registry:8081 "Gatling/testOnly org.galaxio.performance.avroorders.Debug" && galaxio report gatling'
```

```text
> Order as a record |    5 |    5 |    0
> Order as a class  |    5 |    5 |    0
[info] Simulation Debug successful.
```

The stand has no service that answers in Avro, so here one topic serves for both, and every message is its own reply. If your service answers in another topic, or changes the key, see [How to Match Kafka Replies to Requests](kafka-replies.md).

The finished code is in [`examples/how-to/kafka-avro`](../../examples/how-to/kafka-avro). To move to a new version of a schema, and to see whether it breaks anybody, see [Register, Download, and Evolve Avro Schemas](avro-schema-registry.md).
