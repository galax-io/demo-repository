package org.galaxio.performance.kafkareplies.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.kafka.Predef._

object ReplyByKey {

  val sendOrder: ChainBuilder = exec(
    kafka("Reply by key").requestReply
      .requestTopic("orders.in")
      .replyTopic("orders.out")
      .send[String, String]("#{orderId}", """{"sku": "#{sku}"}""")
      .check(jsonPath("$.sku").is("#{sku}")),
  )
}
