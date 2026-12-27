package org.galaxio.performance.shop.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.shop.cases._
import org.galaxio.performance.shop.feeders._

object ShopScenario {
  def apply(): ScenarioBuilder = new ShopScenario().scn
}

class ShopScenario {

  val scn: ScenarioBuilder = scenario("Shop Scenario")
    .feed(ProductFeeder.products)
    .exec(ShopActions.searchProducts)
    .exec(ShopActions.newOrderId)
    .exec(ShopActions.createOrder)
    .exec(ShopActions.getOrder)
    .exec(ShopActions.cancelOrder)

}
