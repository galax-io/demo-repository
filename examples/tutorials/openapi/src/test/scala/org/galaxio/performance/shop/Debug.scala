package org.galaxio.performance.shop

import io.gatling.core.Predef._
import io.gatling.http.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.performance.shop.scenarios._

class Debug extends Simulation {
  org.galaxio.gatling.utils.Utility.diagnostics()

  setUp(
    ShopScenario().inject(atOnceUsers(1)),
  ).protocols(
    httpProtocol,
  ).maxDuration(testDuration)
    .assertions(
      global.failedRequests.count.lte(0),
      global.successfulRequests.count.gte(1),
    )

}
