package org.galaxio.performance.amqporders

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.utils.Utility
import org.galaxio.performance.amqporders.scenarios.AmqpScenario

class Stability extends Simulation {

  private val injector = Seq(
    rampUsersPerSec(0) to intensity during rampDuration,
    constantUsersPerSec(intensity) during stageDuration,
  )

  Utility.banner(injector)

  setUp(
    AmqpScenario().inject(injector),
  ).protocols(amqpProtocol)
    .maxDuration(testDuration)
}
