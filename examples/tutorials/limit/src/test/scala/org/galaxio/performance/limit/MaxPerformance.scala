package org.galaxio.performance.limit

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.utils.Utility
import org.galaxio.performance.limit.scenarios.CatalogScenario

class MaxPerformance extends Simulation {

  Utility.banner(Injectors.stairs)

  setUp(
    CatalogScenario().inject(Injectors.stairs),
  ).protocols(httpProtocol)
    .maxDuration(testDuration)
}
