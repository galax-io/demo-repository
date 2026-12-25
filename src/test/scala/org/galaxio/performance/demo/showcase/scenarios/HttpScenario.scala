package org.galaxio.performance.demo.showcase.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.demo.showcase._
import org.galaxio.performance.demo.showcase.cases.HttpActions
import org.galaxio.performance.demo.showcase.feeders.{HttpFeeders, OrderFeeder}

object HttpScenario {
  def apply(): ScenarioBuilder = new HttpScenario().scn
}

class HttpScenario {

  val scn: ScenarioBuilder = scenario(scenarioName)
    .feed(HttpFeeders.searchQueries)
    .feed(OrderFeeder.orders)
    .exec(HttpActions.fetchReferencePayload)
    .pause(pacing)
    .repeat(2) {
      feed(HttpFeeders.searchQueries)
        .exec(HttpActions.searchCatalog)
        .pause(pacing)
        .exec(HttpActions.inspectHeaders)
        .pause(pacing)
    }
    .exec(HttpActions.previewOrder)
    .pause(pacing)
    .exec(HttpActions.checkStatus)
}
