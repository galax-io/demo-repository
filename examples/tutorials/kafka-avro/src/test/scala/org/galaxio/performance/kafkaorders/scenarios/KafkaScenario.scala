package org.galaxio.performance.kafkaorders.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.demo.showcase.feeders.OrderFeeder
import org.galaxio.performance.kafkaorders.cases.KafkaActions

object KafkaScenario {
  def apply(): ScenarioBuilder = scenario("Kafka order flow")
    .feed(OrderFeeder.orders)
    .exec(KafkaActions.createOrder)
    .exec(KafkaActions.orderRoundTrip)
}
