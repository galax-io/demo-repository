package org.galaxio.performance.shop.cases

import io.gatling.core.Predef._
import io.gatling.http.Predef._
import org.galaxio.gatling.config.SimulationConfig._

object OrdersActions {

  val getOrderNumber = http("GET /uuid")
    .get("/uuid")
    .check(
      status.is(200),
      jsonPath("$.uuid").saveAs("orderId"),
    )

  val createOrder = http("POST /anything/orders")
    .post("/anything/orders")
    .header("Authorization", s"Bearer ${getStringParam("shopToken")}")
    .body(ElFileBody("bodies/createOrder.json"))
    .asJson
    .check(
      status.is(200),
      jsonPath("$.json.orderId").is("#{orderId}"),
      jsonPath("$.json.sku").is("#{sku}"),
    )
}
