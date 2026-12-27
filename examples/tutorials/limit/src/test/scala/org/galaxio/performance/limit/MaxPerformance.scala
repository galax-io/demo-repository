package org.galaxio.performance.limit

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.utils.Utility
import org.galaxio.performance.limit.scenarios.CatalogScenario

class MaxPerformance extends Simulation {

  private val injector = Seq(
    incrementUsersPerSec(intensity / stagesNumber)
      .times(stagesNumber)
      .eachLevelLasting(stageDuration)
      .separatedByRampsLasting(rampDuration)
      .startingFrom(0),
  )

  Utility.banner(injector)

  setUp(
    CatalogScenario().inject(injector),
  ).protocols(httpProtocol)
    .maxDuration(testDuration)
}
