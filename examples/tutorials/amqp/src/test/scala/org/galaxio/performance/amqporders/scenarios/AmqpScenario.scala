package org.galaxio.performance.amqporders.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.demo.showcase.feeders.OrderFeeder
import org.galaxio.performance.amqporders.cases.AmqpActions

object AmqpScenario {
  def apply(): ScenarioBuilder = scenario("AMQP order flow")
    .feed(OrderFeeder.orders)
    .exec(AmqpActions.orderRoundTrip)
}
