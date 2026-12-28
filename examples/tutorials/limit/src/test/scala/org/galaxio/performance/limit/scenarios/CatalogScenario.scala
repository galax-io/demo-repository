package org.galaxio.performance.limit.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.limit.cases.CatalogActions
import org.galaxio.performance.limit.feeders.ProductFeeder

object CatalogScenario {
  def apply(): ScenarioBuilder = scenario("Visitor")
    .feed(ProductFeeder.products)
    .exec(CatalogActions.getProduct)
}
