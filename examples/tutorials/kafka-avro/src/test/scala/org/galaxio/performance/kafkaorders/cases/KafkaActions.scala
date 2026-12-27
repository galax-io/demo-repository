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
