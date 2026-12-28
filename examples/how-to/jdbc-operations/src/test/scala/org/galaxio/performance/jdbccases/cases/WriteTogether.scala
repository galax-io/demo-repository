package org.galaxio.performance.jdbccases.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.jdbc.Predef._
import org.galaxio.gatling.jdbc.actions.actions.Columns

@scala.annotation.nowarn("cat=deprecation")
object WriteTogether {

  val placeOrder: ChainBuilder = exec(
    jdbc("Place order").batch(
      insertInto("shop_orders", Columns("order_id", "customer", "status"))
        .values("order_id"             -> "#{orderId}", "customer" -> "#{customerId}", "status" -> "NEW"),
      insertInto("shop_items", Columns("order_id", "sku", "quantity"))
        .values("order_id"             -> "#{orderId}", "sku"      -> "#{sku}", "quantity"      -> "#{quantity}"),
      update("shop_orders")
        .set("status" -> "CONFIRMED")
        .where("order_id = {id}", "id" -> "#{orderId}"),
    ),
  )
}
