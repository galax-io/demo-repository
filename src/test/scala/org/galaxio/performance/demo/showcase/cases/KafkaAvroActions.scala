package org.galaxio.performance.demo.showcase.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.apache.avro.Schema
import org.apache.avro.generic.{GenericData, GenericRecord}
import org.galaxio.gatling.kafka.Predef._
import org.galaxio.performance.demo.showcase.{kafkaAvroTopic, orderSchema, schemaRegistryUrl}

import java.nio.file.{Files, Paths}
import scala.jdk.CollectionConverters._

@scala.annotation.nowarn("cat=deprecation")
object KafkaAvroActions {

  private def loadSchema(): Schema = {
    val path = Paths.get(orderSchema)
    if (!Files.exists(path)) {
      throw new IllegalStateException(
        s"Downloaded Avro schema not found at $orderSchema. Run: " +
          "(cd schema-registry-sbt2 && sbt schemaRegistryRegister schemaRegistryDownload)",
      )
    }
    new Schema.Parser().parse(Files.newInputStream(path))
  }

  private lazy val loadedSchema: Schema = loadSchema()

  // auto.register.schemas=false proves the schema was registered by the sbt plugin rather than on the fly.
  private lazy val serdeConfig: java.util.Map[String, Any] =
    Map[String, Any](
      "schema.registry.url"   -> schemaRegistryUrl,
      "auto.register.schemas" -> false,
    ).asJava

  // Configures gatling-kafka-plugin's built-in implicit avroSerde lazily so plain runs never touch Confluent.
  private lazy val configureAvroSerde: Unit =
    avroSerde.configure(serdeConfig, false)

  val orderRoundTrip: ChainBuilder = exec { session =>
    configureAvroSerde
    val record = new GenericData.Record(loadedSchema)
    record.put("orderId", session("orderId").as[String])
    record.put("sku", session("sku").as[String])
    record.put("quantity", session("quantity").as[Int])
    session.set("avroOrder", record)
  }.exec(
    kafka("Kafka Avro order round trip").requestReply
      .requestTopic(kafkaAvroTopic)
      .replyTopic(kafkaAvroTopic)
      .send[String, GenericRecord]("#{orderId}", "#{avroOrder}")
      .check(
        avroBody[GenericRecord].transform(_.get("sku").toString).is("#{sku}"),
      ),
  )
}
