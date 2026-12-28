package org.galaxio.performance.jdbccases.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.jdbc.Predef._

@scala.annotation.nowarn("cat=deprecation")
object ReadMany {

  val latestOrders: ChainBuilder = exec(
    jdbc("Read a page of orders")
      .query("SELECT order_id, status FROM shop_orders ORDER BY order_id LIMIT 50")
      .maxRows(50)
      .check(simpleCheck(_.nonEmpty)),
  )
}
