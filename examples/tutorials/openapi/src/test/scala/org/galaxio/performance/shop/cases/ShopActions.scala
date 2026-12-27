package org.galaxio.performance.shop.cases

import io.gatling.core.Predef._
import io.gatling.http.Predef._

object ShopActions {

  val searchProducts = http("GET /get")
    .get("/get")
    .queryParam("query", "#{query}")
    .check(
      status.is(200),
      jsonPath("$.args.query[0]").is("#{query}"),
    )

  val newOrderId = http("GET /uuid")
    .get("/uuid")
    .check(
      status.is(200),
      jsonPath("$.uuid").saveAs("orderId"),
    )

  val createOrder = http("POST /anything/orders")
    .post("/anything/orders")
    .body(ElFileBody("bodies/createOrder.json"))
    .asJson
    .check(
      status.is(200),
      jsonPath("$.json.orderId").is("#{orderId}"),
      jsonPath("$.json.sku").is("#{sku}"),
    )

  val getOrder = http("GET /anything/orders/{orderId}")
    .get("/anything/orders/#{orderId}")
    .check(
      status.is(200),
      jsonPath("$.url").transform(_.split('/').last).is("#{orderId}"),
    )

  val cancelOrder = http("DELETE /anything/orders/{orderId}")
    .delete("/anything/orders/#{orderId}")
    .check(
      status.is(200),
      jsonPath("$.method").is("DELETE"),
      jsonPath("$.url").transform(_.split('/').last).is("#{orderId}"),
    )
}
