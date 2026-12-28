package org.galaxio.performance.jdbccases

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.performance.jdbccases.scenarios.ShopScenarios

class Debug extends Simulation {

  setUp(
    ShopScenarios.setup.inject(atOnceUsers(1)).andThen(ShopScenarios.order.inject(atOnceUsers(5))),
  ).protocols(jdbcProtocol)
    .maxDuration(testDuration)
    .assertions(global.failedRequests.count.is(0))
}
