package org.galaxio.performance.limit

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.performance.limit.scenarios.CatalogScenario

class Debug extends Simulation {

  setUp(
    CatalogScenario().inject(atOnceUsers(1)),
  ).protocols(httpProtocol)
    .maxDuration(testDuration)
    .assertions(
      global.failedRequests.count.lte(0),
      global.successfulRequests.count.gte(1),
    )
}
