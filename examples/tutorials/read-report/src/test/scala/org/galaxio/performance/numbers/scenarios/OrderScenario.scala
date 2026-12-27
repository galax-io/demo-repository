package org.galaxio.performance.numbers.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.numbers.cases.OrderActions
import org.galaxio.performance.numbers.feeders.OrderPathFeeder

object OrderScenario {
  def apply(): ScenarioBuilder = scenario("Customer")
    .feed(OrderPathFeeder.orders)
    .exec(OrderActions.openOrder)
}
