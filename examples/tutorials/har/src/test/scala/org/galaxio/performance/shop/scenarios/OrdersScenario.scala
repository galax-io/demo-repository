package org.galaxio.performance.shop.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.shop.cases._
import org.galaxio.performance.shop.feeders._

object OrdersScenario {
  def apply(): ScenarioBuilder = scenario("Orders Scenario")
    .feed(OrdersFeeder.orders)
    .exec(AuthActions.authorize)
    .exec(AccountActions.signIn)
    .exec(OrdersActions.searchProducts)
    .exec(OrdersActions.getOrderNumber)
    .exec(OrdersActions.createOrder)
}
