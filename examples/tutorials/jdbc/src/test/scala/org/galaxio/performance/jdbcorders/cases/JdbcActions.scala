package org.galaxio.performance.jdbcorders.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.jdbc.Predef._
import org.galaxio.gatling.jdbc.actions.actions.Columns

@scala.annotation.nowarn("cat=deprecation")
object JdbcActions {

  val createTable: ChainBuilder = exec(
    jdbc("JDBC create table")
      .rawSql(
        """CREATE TABLE IF NOT EXISTS tutorial_orders (
          |  order_id TEXT PRIMARY KEY,
          |  sku      TEXT NOT NULL,
          |  quantity INTEGER NOT NULL
          |)""".stripMargin,
      ),
  )

  val insertOrder: ChainBuilder = exec(
    jdbc("JDBC insert order")
      .insertInto("tutorial_orders", Columns("order_id", "sku", "quantity"))
      .values(
        "order_id" -> "#{orderId}",
        "sku"      -> "#{sku}",
        "quantity" -> "#{quantity}",
      ),
  )

  val selectOrder: ChainBuilder = exec(
    jdbc("JDBC select order")
      .queryP("SELECT sku, quantity FROM tutorial_orders WHERE order_id = {id}")
      .params("id" -> "#{orderId}")
      .check(
        simpleCheck(_.size == 1),
        allResults.transform(_.head("sku").toString).is("#{sku}"),
      ),
  )
}
