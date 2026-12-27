package org.galaxio.performance.jdbcorders

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.utils.Utility
import org.galaxio.performance.jdbcorders.scenarios.JdbcScenario

class Stability extends Simulation {

  private val injector = Seq(
    rampUsersPerSec(0) to intensity during rampDuration,
    constantUsersPerSec(intensity) during stageDuration,
  )

  Utility.banner(injector)

  setUp(
    JdbcScenario
      .setup()
      .inject(atOnceUsers(1))
      .andThen(JdbcScenario().inject(injector)),
  ).protocols(jdbcProtocol)
    .maxDuration(testDuration)
}
