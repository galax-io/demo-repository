package org.galaxio.performance.checkout.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import io.gatling.http.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.templates.HttpBodyExt._
import org.galaxio.gatling.templates.Syntax._
import org.galaxio.gatling.utils.jwt._

import scala.concurrent.duration.DurationInt

object CheckoutActions {

  private val customerToken = jwt("HS256", getStringParam("jwtSecret")).defaultHeader
    .claims(
      ClaimsBuilder()
        .issuer("demo-repository")
        .subject("#{email}")
        .expiresIn(5.minutes)
        .issuedAtNow,
    )

  val signIn: ChainBuilder = exec(_.setJwtAsBearer(customerToken))
    .exec(
      http("Sign in")
        .get("/bearer")
        .header("Authorization", "#{Authorization}")
        .check(status.is(200))
        .check(jsonPath("$.authenticated").is("true")),
    )

  val placeOrder: ChainBuilder = exec(
    http("Place order")
      .post(getStringParam("orderPath", "/anything/orders"))
      .header("Authorization", "#{Authorization}")
      .jsonBody(
        "orderId" ~ "orderId",
        "sku" ~ "sku",
        "customer" - (
          "name" ~ "fullName",
          "email" ~ "email",
        ),
      )
      .check(status.is(200))
      .check(jsonPath("$.json.orderId").is("#{orderId}"))
      .check(jsonPath("$.json.sku").is("#{sku}"))
      .check(jsonPath("$.json.customer.name").is("#{fullName}"))
      .check(jsonPath("$.json.customer.email").is("#{email}")),
  )

  val payForOrder: ChainBuilder = exec(
    http("Pay for order")
      .post("/anything/payments")
      .header("Authorization", "#{Authorization}")
      .jsonBody(
        "orderId" ~ "orderId",
        "amount" ~ "amount",
      )
      .check(status.is(200))
      .check(jsonPath("$.json.orderId").is("#{orderId}"))
      .check(jsonPath("$.json.amount").is("#{amount}")),
  )
}
