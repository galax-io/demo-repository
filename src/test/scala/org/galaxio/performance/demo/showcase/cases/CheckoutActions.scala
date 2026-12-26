package org.galaxio.performance.demo.showcase.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import io.gatling.http.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.templates.HttpBodyExt._
import org.galaxio.gatling.templates.Syntax._
import org.galaxio.gatling.templates.Templates
import org.galaxio.gatling.utils.jwt._

import java.nio.charset.StandardCharsets.UTF_8
import java.util.Base64
import scala.concurrent.duration.DurationInt

object CheckoutActions extends Templates {

  // The claims take the subject from the session, so every virtual user signs a token of its own.
  private val customerToken = jwt("HS256", getStringParam("jwtSecret")).defaultHeader
    .claims(
      ClaimsBuilder()
        .issuer("demo-repository")
        .subject("#{customerId}")
        .expiresIn(5.minutes)
        .issuedAtNow
        .claimFromSession("region", "#{region}"),
    )

  // setJwtAsBearer signs once per user and keeps "Bearer <token>" in the session attribute `Authorization`.
  val signIn: ChainBuilder = exec(_.setJwtAsBearer(customerToken))

  val openAccount: ChainBuilder = exec(
    http("GET /bearer")
      .get("/bearer")
      .header("Authorization", "#{Authorization}")
      .check(status.is(200))
      .check(jsonPath("$.authenticated").is("true")),
  )

  val checkCartCookie: ChainBuilder = exec(
    http("GET /cookies")
      .get("/cookies")
      .check(status.is(200))
      .check(jsonPath("$.cookies.cart").is("#{cart}")),
  )

  // Picatinny's body DSL: `~` takes a value from the session, `-` is a literal or a nested object, `>` is an array.
  val placeOrder: ChainBuilder = exec(
    http("POST /anything/orders")
      .post("/anything/orders")
      .jsonBody(
        "orderId" ~ "orderId",
        "runId" ~ "runId",
        "customer" - (
          "id" ~ "customerId",
          "email" ~ "email",
        ),
        "sku" ~ "sku",
        "tags" > ("mixed-load", "checkout"),
      )
      .check(status.is(200))
      .check(jsonPath("$.json.orderId").is("#{orderId}"))
      .check(jsonPath("$.json.customer.email").is("#{email}")),
  )

  // The same DSL renders XML. The content type is repeated because the one of the HTTP protocol wins over the one
  // xmlBody sets. go-httpbin returns a body that is not JSON as a base64 data URL.
  val requestInvoice: ChainBuilder = exec(
    http("POST /anything/invoices")
      .post("/anything/invoices")
      .xmlBody(
        "invoice" - (
          "orderId" ~ "orderId",
          "amount" ~ "amount",
        ),
      )
      .header("Content-Type", "application/xml")
      .check(status.is(200))
      .check(
        jsonPath("$.data")
          .transform(data => new String(Base64.getUrlDecoder.decode(data.split(",").last), UTF_8))
          .is("<invoice><orderId>#{orderId}</orderId><amount>#{amount}</amount></invoice>"),
      ),
  )

  // postTemplate sends src/test/resources/templates/shipment.json; the file name is also the request name.
  val bookShipment: ChainBuilder = exec(
    postTemplate("shipment", "/anything/shipments").asJson
      .header("X-Partner-Key", "#{partnerKey}")
      .check(status.is(200))
      .check(jsonPath("$.json.orderId").is("#{orderId}"))
      .check(jsonPath("$.headers['X-Partner-Key'][0]").is("#{partnerKey}")),
  )
}
