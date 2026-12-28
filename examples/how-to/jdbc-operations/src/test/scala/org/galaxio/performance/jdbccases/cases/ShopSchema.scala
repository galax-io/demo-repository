package org.galaxio.performance.jdbccases.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.jdbc.Predef._

@scala.annotation.nowarn("cat=deprecation")
object ShopSchema {

  val create: ChainBuilder = exec(
    jdbc("Create schema").rawSql(
      """CREATE TABLE IF NOT EXISTS shop_orders (
        |  order_id TEXT PRIMARY KEY,
        |  customer TEXT NOT NULL,
        |  status   TEXT NOT NULL
        |);
        |CREATE TABLE IF NOT EXISTS shop_items (
        |  order_id TEXT NOT NULL REFERENCES shop_orders,
        |  sku      TEXT NOT NULL,
        |  quantity INTEGER NOT NULL CHECK (quantity > 0)
        |);
        |CREATE OR REPLACE PROCEDURE pay_order(IN paid_order TEXT, OUT pieces INTEGER)
        |LANGUAGE plpgsql AS '
        |BEGIN
        |  UPDATE shop_orders SET status = ''PAID'' WHERE order_id = paid_order;
        |  SELECT sum(quantity) INTO pieces FROM shop_items WHERE order_id = paid_order;
        |END';
        |CREATE OR REPLACE FUNCTION order_pieces(counted_order TEXT) RETURNS INTEGER
        |LANGUAGE sql AS 'SELECT sum(quantity)::INTEGER FROM shop_items WHERE order_id = counted_order'
        |""".stripMargin,
    ),
  )
}
