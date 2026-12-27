package org.galaxio.performance.checkout

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.transactions.Predef._
import org.galaxio.performance.checkout.scenarios.CheckoutScenario

class Debug extends SimulationWithTransactions {

  setUp(
    CheckoutScenario().inject(atOnceUsers(1)),
  ).protocols(httpProtocol)
    .maxDuration(testDuration)
    .assertions(
      global.failedRequests.count.lte(0),
      global.successfulRequests.count.gte(1),
    )
}
