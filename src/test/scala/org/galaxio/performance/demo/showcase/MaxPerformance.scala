package org.galaxio.performance.demo.showcase

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._

class MaxPerformance extends Simulation {
  val injector = Seq(
    incrementUsersPerSec(intensity / stagesNumber)
      .times(stagesNumber)
      .eachLevelLasting(stageDuration)
      .separatedByRampsLasting(rampDuration)
      .startingFrom(0),
  )

  private val selected = selectedProtocols

  // Prints Picatinny's ASCII load profile to the console via the BANNER logger in logback.xml.
  org.galaxio.gatling.utils.Utility.banner(injector)

  setUp(
    selected.map(_.loadPopulation(injector)): _*,
  ).maxDuration(testDuration)
}
