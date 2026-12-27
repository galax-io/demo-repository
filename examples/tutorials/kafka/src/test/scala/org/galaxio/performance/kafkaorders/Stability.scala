package org.galaxio.performance.kafkaorders

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.utils.Utility
import org.galaxio.performance.kafkaorders.scenarios.KafkaScenario

class Stability extends Simulation {

  private val injector = Seq(
    rampUsersPerSec(0) to intensity during rampDuration,
    constantUsersPerSec(intensity) during stageDuration,
  )

  Utility.banner(injector)

  setUp(
    KafkaScenario().inject(injector),
  ).protocols(kafkaProtocol)
    .maxDuration(testDuration)
}
