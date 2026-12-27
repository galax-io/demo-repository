package org.galaxio.performance.demo.showcase.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import io.gatling.http.Predef._
import org.galaxio.gatling.templates.HttpBodyExt._
import org.galaxio.gatling.templates.Syntax._
import org.galaxio.gatling.templates.Templates
import org.galaxio.gatling.utils.jwt._
import org.galaxio.performance.demo.showcase.{invoiceUrl, jwtSecret}

import scala.concurrent.duration.DurationInt

object CheckoutActions extends Templates {

  /** Claims of the token. The subject and the region come from the session, so every virtual user signs a token of its own.
    *
    * {{{
    * {"iss": "demo-repository", "sub": "customer-584a93be-...", "region": "eu", "iat": 1798329600, "exp": 1798329900}
    * }}}
    */
  private val customerToken = jwt("HS256", jwtSecret).defaultHeader
    .claims(
      ClaimsBuilder()
        .issuer("demo-repository")
        .subject("#{customerId}")
        .expiresIn(5.minutes)
        .issuedAtNow
        .claimFromSession("region", "#{region}"),
    )

  /** `setJwtAsBearer` signs the token once per user and keeps it in the session: `Authorization = Bearer eyJhbGciOi...`. */
  val signIn: ChainBuilder = exec(_.setJwtAsBearer(customerToken))

  /** go-httpbin accepts any bearer token and returns it: `{"authenticated": true, "token": "eyJhbGciOi..."}`. New and returning
    * customers give the request different names, so the report shows them apart.
    */
  def openAccount(requestName: String): ChainBuilder = exec(
    http(requestName)
      .get("/bearer")
      .header("Authorization", "#{Authorization}")
      .check(status.is(200))
      .check(jsonPath("$.authenticated").is("true"))
      .check(jsonPath("$.token").transform(token => s"Bearer $token").is("#{Authorization}")),
  )

  val checkCartCookie: ChainBuilder = exec(
    http("GET /cookies")
      .get("/cookies")
      .check(status.is(200))
      .check(jsonPath("$.cookies.cart").is("#{cart}")),
  )

  /** Picatinny's body DSL: `~` takes a value from the session, `-` is a literal or a nested object, `>` is an array.
    *
    * {{{
    * {
    *   "orderId": "00ef190c-f1e3-45c2-b668-5256560b380c",
    *   "runId": "1c9f3c04-0c06-43f6-a4d0-b099b65d58df",
    *   "customer": {
    *     "id": "customer-584a93be-5bcb-442a-8b1b-1ee3cd611355",
    *     "email": "gabriel.garcia.4Y83hr@example.com"
    *   },
    *   "sku": "sku-Ocfgh7gvk1",
    *   "tags": ["mixed-load", "checkout"]
    * }
    * }}}
    */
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
      .check(jsonPath("$.json.runId").is("#{runId}"))
      .check(jsonPath("$.json.customer.id").is("#{customerId}"))
      .check(jsonPath("$.json.customer.email").is("#{email}"))
      .check(jsonPath("$.json.sku").is("#{sku}"))
      .check(jsonPath("$.json.tags[*]").findAll.is(Seq("mixed-load", "checkout"))),
  )

  /** The same DSL renders XML, and the WireMock stub of the invoice service answers in XML too.
    *
    * {{{
    * request  ->  <invoice><orderId>00ef190c-f1e3-45c2-b668-5256560b380c</orderId><amount>95.80</amount></invoice>
    * answer   ->  <invoice><orderId>00ef190c-f1e3-45c2-b668-5256560b380c</orderId><amount>95.80</amount><status>issued</status></invoice>
    * }}}
    *
    * The content type is set again after `xmlBody`, because the one of the HTTP protocol wins over the one `xmlBody` sets.
    */
  val requestInvoice: ChainBuilder = exec(
    http("POST /invoices")
      .post(s"$invoiceUrl/invoices")
      .xmlBody(
        "invoice" - (
          "orderId" ~ "orderId",
          "amount" ~ "amount",
        ),
      )
      .header("Content-Type", "application/xml")
      .check(status.is(200))
      .check(xpath("/invoice/orderId").is("#{orderId}"))
      .check(xpath("/invoice/amount").is("#{amount}"))
      .check(xpath("/invoice/status").is("issued")),
  )

  /** `postTemplate` fills `src/test/resources/templates/shipment.json` from the session and sends it. The file name is also the
    * request name in the report: `shipment`.
    *
    * {{{
    * {
    *   "orderId": "00ef190c-f1e3-45c2-b668-5256560b380c",
    *   "recipient": "Robert Smirnov",
    *   "phone": "+16465012368",
    *   "region": "eu"
    * }
    * }}}
    */
  val bookShipment: ChainBuilder = exec(
    postTemplate("shipment", "/anything/shipments").asJson
      .header("X-Partner-Key", "#{partnerKey}")
      .check(status.is(200))
      .check(jsonPath("$.json.orderId").is("#{orderId}"))
      .check(jsonPath("$.json.recipient").is("#{fullName}"))
      .check(jsonPath("$.json.phone").is("#{phone}"))
      .check(jsonPath("$.json.region").is("#{region}"))
      .check(jsonPath("$.headers['X-Partner-Key'][0]").is("#{partnerKey}")),
  )
}
