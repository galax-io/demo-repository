package org.galaxio.performance.demo.showcase

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.performance.demo.showcase.scenarios.HttpScenario

class MaxPerformance extends Simulation {
  val injector = Seq(
    incrementUsersPerSec(intensity / stagesNumber)
      .times(stagesNumber)
      .eachLevelLasting(stageDuration)
      .separatedByRampsLasting(rampDuration)
      .startingFrom(0),
  )

  org.galaxio.gatling.utils.Utility.banner(injector)

  setUp(
    HttpScenario().inject(injector),
  ).protocols(
    httpProtocol,
  ).maxDuration(testDuration)
}
