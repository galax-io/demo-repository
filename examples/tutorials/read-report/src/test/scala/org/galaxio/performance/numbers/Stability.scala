package org.galaxio.performance.numbers

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.performance.numbers.scenarios.OrderScenario

class Stability extends Simulation {

  setUp(
    OrderScenario().inject(constantUsersPerSec(intensity) during stageDuration),
  ).protocols(httpProtocol)
    .maxDuration(testDuration)
}
