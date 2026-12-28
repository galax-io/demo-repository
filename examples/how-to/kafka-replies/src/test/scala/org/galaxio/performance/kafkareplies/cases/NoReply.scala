package org.galaxio.performance.kafkareplies.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.kafka.Predef._

@scala.annotation.nowarn("cat=deprecation")
object NoReply {

  val sendOrder: ChainBuilder = exec(
    kafka("No reply")
      .topic("orders.events")
      .send[String, String]("#{orderId}", """{"sku": "#{sku}"}"""),
  )
}
