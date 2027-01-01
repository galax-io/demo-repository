package org.galaxio.performance.demo.showcase.scenarios

import com.redis.RedisClientPool
import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.gatling.storage.SessionStorage
import org.galaxio.gatling.transactions.Predef._
import org.galaxio.performance.demo.showcase._
import org.galaxio.performance.demo.showcase.cases.{CheckoutActions, StockActions}
import org.galaxio.performance.demo.showcase.feeders.CheckoutFeeders

object CheckoutScenario {

  /** Signs in, restores the cart cookie, checks out, and saves the session for the next run.
    *
    * `restoreCookies` parses a stored `Set-Cookie` value and puts the cookie into the cookie jar and into the session:
    *
    * {{{
    * loginCookie = cart=14872529-1d3b-403a-8a14-4f83a2640504; Path=/; HttpOnly
    *
    * next request  ->  Cookie: cart=14872529-1d3b-403a-8a14-4f83a2640504
    * session       ->  cart = 14872529-1d3b-403a-8a14-4f83a2640504
    * }}}
    *
    * The report shows the transaction `Checkout` as a request of its own. Its time includes the pause, which a Gatling group
    * leaves out. Picatinny 1.32.0 does not keep the transactions of different users apart, so the time is right only while one
    * customer is in the checkout; the count and the failures are right in any case.
    *
    * A transaction fails when the user has already failed before it, so `exitHereIfFailed` stops such a user first. The one
    * after the transaction keeps failed customers out of the saved sessions.
    */
  def newCustomer(sessions: SessionStorage, redis: RedisClientPool): ScenarioBuilder =
    scenario("New customer")
      .feed(CheckoutFeeders.customers)
      .exec(CheckoutActions.signIn)
      .exec(CheckoutActions.openAccount("GET /bearer"))
      .exec(sessions.restoreCookies("loginCookie", baseHost))
      .exec(CheckoutActions.checkCartCookie)
      .exitHereIfFailed
      .startTransaction("Checkout")
      .doIf(picatinnyStand)(StockActions.reserveStock(redis))
      .exec(CheckoutActions.placeOrder)
      .pause(pacing)
      .doIf(picatinnyStand)(CheckoutActions.requestInvoice)
      .exec(CheckoutActions.bookShipment)
      .endTransaction("Checkout")
      .exitHereIfFailed
      .exec(sessions.save("customerId", "Authorization"))

  /** Opens the account with the token a previous run saved, without signing in. */
  def returningCustomer(sessions: SessionStorage): ScenarioBuilder =
    scenario("Returning customer")
      .feed(sessions.toFeeder.circular)
      .exec(CheckoutActions.openAccount("GET /bearer with a saved token"))
}
