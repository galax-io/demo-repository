package org.galaxio.performance.demo.showcase

import io.gatling.core.Predef._
import org.galaxio.performance.demo.showcase.scenarios.HttpScenario

import scala.concurrent.duration.DurationInt

class Debug extends Simulation {
  org.galaxio.gatling.utils.Utility.diagnostics()

  setUp(
    HttpScenario().inject(atOnceUsers(1)),
  ).protocols(
    httpProtocol,
  ).maxDuration(1.minute)
}
