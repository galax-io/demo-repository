package org.galaxio.performance.jdbcorders.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.jdbc.Predef._
import org.galaxio.gatling.jdbc.actions.actions.Columns

import java.sql.Types

object JdbcActions {

  private val giftQuantity = getIntParam("giftQuantity", 1)

  val createTables: ChainBuilder = exec(
    jdbc("JDBC create tables")
      .rawSql(
        """CREATE TABLE IF NOT EXISTS shop_orders (
          |  order_id TEXT PRIMARY KEY,
          |  status   TEXT NOT NULL
          |);
          |CREATE TABLE IF NOT EXISTS shop_items (
          |  order_id TEXT NOT NULL REFERENCES shop_orders,
          |  sku      TEXT NOT NULL,
          |  quantity INTEGER NOT NULL CHECK (quantity > 0)
          |)""".stripMargin,
      ),
  )

  val createProcedure: ChainBuilder = exec(
    jdbc("JDBC create procedure")
      .rawSql(
        """CREATE OR REPLACE PROCEDURE pay_order(IN paid_order TEXT, OUT pieces INTEGER)
          |LANGUAGE plpgsql AS '
          |BEGIN
          |  UPDATE shop_orders SET status = ''PAID'' WHERE order_id = paid_order;
          |  SELECT sum(quantity) INTO pieces FROM shop_items WHERE order_id = paid_order;
          |END'""".stripMargin,
      ),
  )

  val placeOrder: ChainBuilder = exec(
    jdbc("JDBC place order").batch(
      insertInto("shop_orders", Columns("order_id", "status"))
        .values("order_id" -> "#{orderId}", "status" -> "NEW"),
      insertInto("shop_items", Columns("order_id", "sku", "quantity"))
        .values("order_id" -> "#{orderId}", "sku"    -> "#{sku}", "quantity" -> "#{quantity}"),
      insertInto("shop_items", Columns("order_id", "sku", "quantity"))
        .values("order_id" -> "#{orderId}", "sku"    -> "gift", "quantity"   -> giftQuantity),
    ),
  )

  val payOrder: ChainBuilder = exec(
    jdbc("JDBC pay order")
      .call("pay_order")
      .params("paid_order" -> "#{orderId}")
      .outParams("pieces" -> Types.INTEGER),
  )

  val selectPaidOrder: ChainBuilder = exec(
    jdbc("JDBC select paid order")
      .queryP(
        """SELECT o.status, sum(i.quantity) AS pieces
          |FROM shop_orders o JOIN shop_items i ON i.order_id = o.order_id
          |WHERE o.order_id = {id}
          |GROUP BY o.status""".stripMargin,
      )
      .params("id" -> "#{orderId}")
      .check(
        simpleCheck(_.size == 1),
        allResults.transform(_.head("status").toString).is("PAID"),
        allResults.transform(_.head("pieces").toString).is("#{pieces}"),
      ),
  )
}
