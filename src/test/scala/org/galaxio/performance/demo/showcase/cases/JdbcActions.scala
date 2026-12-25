package org.galaxio.performance.demo.showcase.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.jdbc.Predef._
import org.galaxio.gatling.jdbc.actions.actions.Columns

object JdbcActions {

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

  val selectOrder: ChainBuilder = exec(
    jdbc("JDBC SELECT order")
      .queryP("SELECT sku, quantity FROM demo_orders WHERE order_id = {orderId}")
      .params("orderId" -> "#{orderId}")
      .check(
        simpleCheck { rows =>
          rows.exists { row =>
            Option(row("sku")).map(_.toString).isDefined &&
            Option(row("quantity")).map(_.toString).isDefined
          }
        },
        allResults.saveAs("jdbcRows"),
      ),
  ).exec { session =>
    val expectedSku      = session("sku").as[String]
    val expectedQuantity = session("quantity").as[Int]
    val rows             = session("jdbcRows").as[List[Map[String, Any]]]
    val matched          = rows.exists { row =>
      row.get("sku").exists(_.toString == expectedSku) &&
      row.get("quantity").exists(_.toString == expectedQuantity.toString)
    }
    if (matched) session else session.markAsFailed
  }
}
