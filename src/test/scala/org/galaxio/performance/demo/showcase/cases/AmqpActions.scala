package org.galaxio.performance.demo.showcase.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.amqp.Predef._
import org.galaxio.performance.demo.showcase.amqpQueue

object AmqpActions {

  val orderRoundTrip: ChainBuilder = exec { session =>
    session.set("amqpPayload", OrderPayload.json(session))
  }.exec(
    amqp("AMQP order round trip").requestReply
      .queueExchange(amqpQueue)
      .replyExchange(amqpQueue)
      .textMessage("#{amqpPayload}")
      .contentType("application/json")
      .contentEncoding("UTF-8")
      .messageId("#{orderId}")
      .check(
        jsonPath("$.orderId").is("#{orderId}"),
        jsonPath("$.sku").is("#{sku}"),
      ),
  )
}
