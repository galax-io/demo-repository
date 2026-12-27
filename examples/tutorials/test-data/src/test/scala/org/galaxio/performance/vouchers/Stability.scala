package org.galaxio.performance.vouchers

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.performance.vouchers.scenarios.OrderScenario

class Stability extends Simulation {

  setUp(
    OrderScenario().inject(constantUsersPerSec(intensity) during stageDuration),
  ).protocols(httpProtocol)
    .maxDuration(testDuration)
    .assertions(
      global.failedRequests.count.lte(0),
      global.successfulRequests.count.gte(1),
    )
}
