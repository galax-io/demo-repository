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
