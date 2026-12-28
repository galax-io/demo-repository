package org.galaxio.performance.jdbccases.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.jdbc.Predef._

@scala.annotation.nowarn("cat=deprecation")
object ReadAndReuse {

  val findOrder: ChainBuilder = exec(
    jdbc("Find order of customer")
      .queryP("SELECT order_id, status FROM shop_orders WHERE customer = {customer}")
      .params("customer" -> "#{customerId}")
      .check(
        simpleCheck(_.size == 1),
        allResults.transform(_.head("status").toString).is("CONFIRMED"),
        allResults.transform(_.head("order_id").toString).saveAs("foundOrder"),
      ),
  )

  val readItems: ChainBuilder = exec(
    jdbc("Read items of found order")
      .queryP("SELECT sku FROM shop_items WHERE order_id = {id}")
      .params("id" -> "#{foundOrder}")
      .check(allResults.transform(_.map(_("sku")).mkString(",")).is("#{sku}")),
  )
}
