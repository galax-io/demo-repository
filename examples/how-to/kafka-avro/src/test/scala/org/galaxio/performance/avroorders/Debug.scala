package org.galaxio.performance.avroorders

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.kafka.Predef._
import org.galaxio.performance.avroorders.scenarios.AvroScenarios

class Debug extends Simulation {

  setUp(
    AvroScenarios.asRecord.inject(atOnceUsers(5)),
    AvroScenarios.asClass.inject(atOnceUsers(5)),
  ).protocols(kafkaProtocol)
    .maxDuration(testDuration)
    .assertions(global.failedRequests.count.is(0))
}
