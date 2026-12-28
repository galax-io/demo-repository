package org.galaxio.performance.kafkareplies

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.kafka.Predef._
import org.galaxio.performance.kafkareplies.scenarios.ReplyScenarios

class Debug extends Simulation {

  setUp(
    ReplyScenarios.byKey.inject(atOnceUsers(5)).protocols(matchByKey),
    ReplyScenarios.byValue.inject(atOnceUsers(5)).protocols(matchByValue),
    ReplyScenarios.byHeader.inject(atOnceUsers(5)).protocols(matchByHeader),
    ReplyScenarios.noReply.inject(atOnceUsers(5)).protocols(matchByKey),
  ).maxDuration(testDuration)
    .assertions(global.failedRequests.count.is(0))
}
