package org.galaxio.performance.demo.showcase.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.kafka.Predef._
import org.galaxio.performance.demo.showcase.kafkaTopic

object KafkaActions {

  val orderRoundTrip: ChainBuilder = exec { session =>
    session.set("kafkaPayload", OrderPayload.json(session))
  }.exec(
    kafka("Kafka order round trip").requestReply
      .requestTopic(kafkaTopic)
      .replyTopic(kafkaTopic)
      .send[String, String]("#{orderId}", "#{kafkaPayload}")
      .check(
        jsonPath("$.orderId").is("#{orderId}"),
        jsonPath("$.sku").is("#{sku}"),
      ),
  )
}
