package org.galaxio.performance.demo.showcase

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._

class Stability extends Simulation {
  val injector = Seq(
    rampUsersPerSec(0) to intensity during rampDuration,
    constantUsersPerSec(intensity) during stageDuration,
  )

  private val selected = selectedProtocols

  // Prints Picatinny's ASCII load profile to the console via the BANNER logger in logback.xml.
  org.galaxio.gatling.utils.Utility.banner(injector)

  setUp(
    selected.map(_.loadPopulation(injector)): _*,
  ).maxDuration(testDuration)
}
