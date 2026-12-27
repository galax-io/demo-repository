package org.galaxio.performance.jdbcorders

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.performance.jdbcorders.scenarios.JdbcScenario

class Debug extends Simulation {

  setUp(
    JdbcScenario
      .setup()
      .inject(atOnceUsers(1))
      .andThen(JdbcScenario().inject(atOnceUsers(1))),
  ).protocols(jdbcProtocol)
    .maxDuration(testDuration)
    .assertions(
      global.failedRequests.count.lte(0),
      global.successfulRequests.count.gte(1),
    )
}
