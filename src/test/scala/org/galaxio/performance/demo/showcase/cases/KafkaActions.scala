package org.galaxio.performance.demo.showcase.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.kafka.Predef._
import org.galaxio.performance.demo.showcase.kafkaTopic

@scala.annotation.nowarn("cat=deprecation")
object KafkaActions {

  // gatling-kafka-plugin verifies delivery via requestReply on the same topic (no separate echo service needed):
  // the consumer correlates replies by the orderId key and asserts the returned JSON fields match what was sent.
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
