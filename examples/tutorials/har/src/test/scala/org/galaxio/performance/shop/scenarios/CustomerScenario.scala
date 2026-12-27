package org.galaxio.performance.shop.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.shop.cases._

object CustomerScenario {

  private val products = csv("products.csv").circular

  def apply(): ScenarioBuilder = scenario("Customer")
    .feed(products)
    .exec(AccountActions.signIn)
    .exec(CatalogActions.searchProducts)
    .exec(OrdersActions.getOrderNumber)
    .exec(OrdersActions.createOrder)
}
