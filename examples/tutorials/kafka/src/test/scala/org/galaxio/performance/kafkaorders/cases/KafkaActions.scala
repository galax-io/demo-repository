package org.galaxio.performance.kafkaorders.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.kafka.Predef._

@scala.annotation.nowarn("cat=deprecation")
object KafkaActions {

  val orderRoundTrip: ChainBuilder = exec(
    kafka("Kafka order round trip").requestReply
      .requestTopic(getStringParam("kafkaTopic"))
      .replyTopic(getStringParam("kafkaTopic"))
      .send[String, String]("#{orderId}", """{"orderId": "#{orderId}", "sku": "#{sku}"}""")
      .check(
        jsonPath("$.orderId").is("#{orderId}"),
        jsonPath("$.sku").is("#{sku}"),
      ),
  )
}
