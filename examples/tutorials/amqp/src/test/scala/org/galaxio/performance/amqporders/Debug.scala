package org.galaxio.performance.amqporders

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.performance.amqporders.scenarios.AmqpScenario

class Debug extends Simulation {

  setUp(
    AmqpScenario().inject(atOnceUsers(1)),
  ).protocols(amqpProtocol)
    .maxDuration(testDuration)
    .assertions(
      global.failedRequests.count.lte(0),
      global.successfulRequests.count.gte(1),
    )
}
