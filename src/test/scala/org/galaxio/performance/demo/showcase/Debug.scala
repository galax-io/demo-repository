package org.galaxio.performance.demo.showcase

import io.gatling.core.Predef._

import scala.concurrent.duration.DurationInt

class Debug extends Simulation {
  org.galaxio.gatling.utils.Utility.diagnostics()

  private val selected = selectedProtocols

  // Besides checking zero failed requests globally, assert at least one OK on each selected protocol's
  // checkRequest so a protocol that crashes before sending a request cannot silently pass.
  private val checkAssertions = Seq(global.failedRequests.count.lte(0)) ++
    selected.map(entry => details(entry.checkRequest).successfulRequests.count.gte(1))

  setUp(
    selected.map(_.debugPopulation()): _*,
  ).maxDuration(1.minute)
    .assertions(checkAssertions: _*)
}
