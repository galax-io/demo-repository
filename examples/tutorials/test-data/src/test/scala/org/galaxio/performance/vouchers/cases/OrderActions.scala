package org.galaxio.performance.vouchers.cases

import io.gatling.core.Predef._
import io.gatling.http.Predef._
import io.gatling.http.request.builder.HttpRequestBuilder

object OrderActions {

  val placeOrder: HttpRequestBuilder = http("Place order")
    .post("/anything/orders")
    .body(
      StringBody(
        """{"orderId": "#{orderId}", "customerId": "#{customerId}", "amount": "#{amount}", "voucher": "#{voucher}"}""",
      ),
    )
    .check(status.is(200))
    .check(jsonPath("$.json.orderId").is("#{orderId}"))
    .check(jsonPath("$.json.customerId").is("#{customerId}"))
    .check(jsonPath("$.json.voucher").is("#{voucher}"))
}
