package org.galaxio.performance.demo.showcase.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.demo.showcase.cases.KafkaActions
import org.galaxio.performance.demo.showcase.feeders.OrderFeeder

object KafkaScenario {
  def apply(): ScenarioBuilder = new KafkaScenario().scn
}

class KafkaScenario {

  val scn: ScenarioBuilder = scenario("Kafka order flow")
    .feed(OrderFeeder.orders)
    .exec(KafkaActions.orderRoundTrip)
}
