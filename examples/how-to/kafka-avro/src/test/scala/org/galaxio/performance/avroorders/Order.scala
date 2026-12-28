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
