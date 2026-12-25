package org.galaxio.performance.demo.showcase.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.demo.showcase.cases.AmqpActions
import org.galaxio.performance.demo.showcase.feeders.OrderFeeder

object AmqpScenario {
  def apply(): ScenarioBuilder = new AmqpScenario().scn
}

class AmqpScenario {

  val scn: ScenarioBuilder = scenario("AMQP order flow")
    .feed(OrderFeeder.orders)
    .exec(AmqpActions.orderRoundTrip)
}
