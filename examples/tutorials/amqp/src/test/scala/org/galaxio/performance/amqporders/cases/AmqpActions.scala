package org.galaxio.performance.amqporders.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.amqp.Predef._
import org.galaxio.gatling.config.SimulationConfig._

object AmqpActions {

  val orderRoundTrip: ChainBuilder = exec(
    amqp("AMQP order round trip").requestReply
      .queueExchange(getStringParam("amqpQueue"))
      .replyExchange(getStringParam("amqpQueue"))
      .textMessage("""{"orderId": "#{orderId}", "sku": "#{sku}"}""")
      .contentType("application/json")
      .messageId("#{orderId}")
      .check(
        jsonPath("$.orderId").is("#{orderId}"),
        jsonPath("$.sku").is("#{sku}"),
      ),
  )
}
