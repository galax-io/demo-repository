package org.galaxio.performance.demo.showcase.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.jdbc.Predef._
import org.galaxio.gatling.jdbc.actions.actions.Columns

@scala.annotation.nowarn("cat=deprecation")
object JdbcActions {

  // `IF NOT EXISTS` keeps repeated Debug runs on the same stand idempotent without external init SQL.
  val createTable: ChainBuilder = exec(
    jdbc("JDBC CREATE TABLE")
      .rawSql(
        """CREATE TABLE IF NOT EXISTS demo_orders (
          |  order_id TEXT PRIMARY KEY,
          |  sku      TEXT NOT NULL,
          |  quantity INTEGER NOT NULL
          |)""".stripMargin,
      ),
  )

  val insertOrder: ChainBuilder = exec(
    jdbc("JDBC INSERT order")
      .insertInto("demo_orders", Columns("order_id", "sku", "quantity"))
      .values(
        "order_id" -> "#{orderId}",
        "sku"      -> "#{sku}",
        "quantity" -> "#{quantity}",
      ),
  )

  // Reads the inserted row back with a parameterized query and checks `sku:quantity` inside `.check(...)`.
  // Using a Gatling check (rather than session.markAsFailed in an exec block) ensures a missing row or
  // mismatched value records a failed JDBC request (KO) that trips Debug's assertions.
  val selectOrder: ChainBuilder = exec(
    jdbc("JDBC SELECT order")
      .queryP("SELECT sku, quantity FROM demo_orders WHERE order_id = {orderId}")
      .params("orderId" -> "#{orderId}")
      .check(
        allResults
          .transform(_.headOption.map(row => s"${row("sku")}:${row("quantity")}").getOrElse(""))
          .is("#{sku}:#{quantity}"),
      ),
  )
}
