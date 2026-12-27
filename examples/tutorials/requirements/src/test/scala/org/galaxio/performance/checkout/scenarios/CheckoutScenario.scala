package org.galaxio.performance.checkout.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.transactions.Predef._
import org.galaxio.performance.checkout.cases.CheckoutActions
import org.galaxio.performance.checkout.feeders.CustomerFeeder

object CheckoutScenario {
  def apply(): ScenarioBuilder = scenario("Customer")
    .feed(CustomerFeeder.customers)
    .exec(CheckoutActions.signIn)
    .exitHereIfFailed
    .startTransaction("Checkout")
    .exec(CheckoutActions.placeOrder)
    .pause(getDurationParam("pacing"))
    .exec(CheckoutActions.payForOrder)
    .endTransaction("Checkout")
}
