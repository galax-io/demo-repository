# How to Send Avro Messages with a Schema Registry

Use this guide when your topics hold Avro and the schemas live in a Schema Registry. Choose how to write the message in your test:

| Your situation | Use |
| --- | --- |
| the schema belongs to another team, or you test many topics | [a record](#send-a-record): fields by name, no class to maintain |
| many scenarios work with the same message | [a case class](#send-a-case-class): the compiler checks the fields |
| there is no registry | [`avro4s`](https://github.com/galax-io/gatling-kafka-plugin/blob/main/docs/how-to/use-avro-and-schema-registry.md#option-1-scala-case-classes-with-avro4s): the schema comes from the case class; it needs one more dependency |

Two Galaxio plugins share the work. `gatling-kafka-plugin` writes and reads Avro while the test runs. `sbt-schema-registry-plugin` works before the test: it downloads the schema in the version you choose. If you keep the schema file in your project by hand, you can do without the second.

You need the demo project with its systems running: [Set Up the Demo Project](../tutorials/setup.md). The simulations run in the Galaxio runtime image; [your own image or `sbt`](../tutorials/setup.md#use-your-own-tools) works as well.

## Get the Schema

Name the schema and its version in the build. The demo project already has these lines:

```scala
schemaRegistrySubjects := Seq(
  RegistrySubject("myTopic.avro-value", 1),
)
```

The registry of the stand is empty at first, so register the schema of the demo project, and then download it. With your own registry, only download:

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DschemaRegistryUrl=http://schema-registry:8081 "Compile / schemaRegistryRegister" "Compile / schemaRegistryDownload"'
```

The schema is now in `target/schemas/myTopic.avro-value-1.avsc`. The parameter `orderSchema` in `src/test/resources/simulation.conf` points to it.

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

`build()` fails if a field without a default value is missing, so a mistake shows before the message is sent.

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
