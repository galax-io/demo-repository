package org.galaxio.performance.kafkaorders

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.performance.kafkaorders.scenarios.KafkaScenario

class Debug extends Simulation {

  setUp(
    KafkaScenario().inject(atOnceUsers(1)),
  ).protocols(kafkaProtocol)
    .maxDuration(testDuration)
    .assertions(
      global.failedRequests.count.lte(0),
      global.successfulRequests.count.gte(1),
    )
}
