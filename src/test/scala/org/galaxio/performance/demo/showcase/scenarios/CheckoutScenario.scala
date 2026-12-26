package org.galaxio.performance.demo.showcase.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.{ChainBuilder, ScenarioBuilder}
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.storage.SessionStorage
import org.galaxio.gatling.transactions.Predef._
import org.galaxio.performance.demo.showcase._
import org.galaxio.performance.demo.showcase.cases.CheckoutActions
import org.galaxio.performance.demo.showcase.feeders.CheckoutFeeders

import java.net.URI

object CheckoutScenario {

  // A Picatinny transaction is reported as a request of its own and its time includes the pauses inside it,
  // which a Gatling group leaves out. Picatinny 1.31.0 does not keep the transactions of different users apart, so the
  // time is right only while one customer is in the checkout; the count and the failures are right in any case.
  def newCustomer(sessions: SessionStorage, reserveStock: ChainBuilder): ScenarioBuilder =
    scenario("New customer")
      .feed(CheckoutFeeders.customers)
      .exec(CheckoutActions.signIn)
      .exec(CheckoutActions.openAccount)
      // Puts the cookies of a stored Set-Cookie value into the cookie jar and into the session.
      .exec(sessions.restoreCookies("loginCookie", new URI(baseUrl).getHost))
      .exec(CheckoutActions.checkCartCookie)
      .startTransaction("Checkout")
      .exec(reserveStock)
      .exec(CheckoutActions.placeOrder)
      .pause(pacing)
      .exec(CheckoutActions.requestInvoice)
      .exec(CheckoutActions.bookShipment)
      .endTransaction("Checkout")
      .exec(sessions.save("customerId", "Authorization"))

  def returningCustomer(sessions: SessionStorage): ScenarioBuilder =
    scenario("Returning customer")
      .feed(sessions.toFeeder.circular)
      .exec(CheckoutActions.openAccount)
}
