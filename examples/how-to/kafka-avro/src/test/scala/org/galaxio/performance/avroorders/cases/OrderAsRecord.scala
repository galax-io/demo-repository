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
