package org.galaxio.performance.kafkareplies.cases

import io.gatling.core.Predef._
import io.gatling.core.session.Expression
import io.gatling.core.structure.ChainBuilder
import org.apache.kafka.common.header.Headers
import org.apache.kafka.common.header.internals.RecordHeaders
import org.galaxio.gatling.kafka.Predef._

@scala.annotation.nowarn("cat=deprecation")
object ReplyByHeader {

  private val headers: Expression[Headers] =
    session => session("orderId").validate[String].map(id => new RecordHeaders().add("correlation-id", id.getBytes))

  val sendOrder: ChainBuilder = exec(
    kafka("Reply by header").requestReply
      .requestTopic("orders.in")
      .replyTopic("orders.out")
      .send[String, String]("#{customerId}", """{"sku": "#{sku}"}""", headers)
      .check(jsonPath("$.sku").is("#{sku}")),
  )
}
