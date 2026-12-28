package org.galaxio.performance.jdbccases.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.jdbc.Predef._

import java.sql.Types

@scala.annotation.nowarn("cat=deprecation")
object CallDatabaseCode {

  val payOrder: ChainBuilder = exec(
    jdbc("Pay order")
      .call("pay_order")
      .params("paid_order" -> "#{orderId}")
      .outParams("pieces" -> Types.INTEGER),
  )

  val countPieces: ChainBuilder = exec(
    jdbc("Count pieces")
      .rawCall("{ {counted} = call order_pieces({id}) }")
      .params("id" -> "#{orderId}")
      .outParams("counted" -> Types.INTEGER),
  )

  val checkPaid: ChainBuilder = exec(
    jdbc("Check paid order")
      .queryP("SELECT status FROM shop_orders WHERE order_id = {id}")
      .params("id" -> "#{orderId}")
      .check(allResults.transform(_.map(_("status")).mkString(",")).is("PAID")),
  )
}
