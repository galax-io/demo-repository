package org.galaxio.performance.shop

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.performance.shop.scenarios._

class Stability extends Simulation {
  val injector = Seq(
    rampUsersPerSec(0) to intensity during rampDuration,
    constantUsersPerSec(intensity) during stageDuration,
  )

  org.galaxio.gatling.utils.Utility.banner(injector)

  setUp(
    ShopScenario().inject(
      injector,
    ),
  ).protocols(
    httpProtocol,
  ).maxDuration(testDuration)
    .assertions(
      global.failedRequests.count.lte(0),
      global.successfulRequests.count.gte(1),
    )

}
