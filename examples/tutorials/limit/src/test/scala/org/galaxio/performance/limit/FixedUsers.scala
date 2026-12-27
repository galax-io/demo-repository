package org.galaxio.performance.limit

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.performance.limit.scenarios.CatalogScenario

class FixedUsers extends Simulation {

  setUp(
    CatalogScenario().inject(
      constantConcurrentUsers(getIntParam("users")).during(stageDuration),
    ),
  ).protocols(httpProtocol)
    .maxDuration(testDuration)
}
