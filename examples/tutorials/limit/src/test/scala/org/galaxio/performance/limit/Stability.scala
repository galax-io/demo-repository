package org.galaxio.performance.limit

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.utils.Utility
import org.galaxio.performance.limit.scenarios.CatalogScenario

class Stability extends Simulation {

  private val injector = Seq(
    rampUsersPerSec(0) to intensity during rampDuration,
    constantUsersPerSec(intensity) during stageDuration,
  )

  Utility.banner(injector)

  setUp(
    CatalogScenario().inject(injector),
  ).protocols(httpProtocol)
    .maxDuration(testDuration)
}
