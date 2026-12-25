package org.galaxio.performance.demo.showcase.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.demo.showcase.cases.KafkaAvroActions
import org.galaxio.performance.demo.showcase.feeders.OrderFeeder

object KafkaAvroScenario {
  def apply(): ScenarioBuilder = new KafkaAvroScenario().scn
}

class KafkaAvroScenario {

  val scn: ScenarioBuilder = scenario("Kafka Avro order flow")
    .feed(OrderFeeder.orders)
    .exec(KafkaAvroActions.orderRoundTrip)
}
