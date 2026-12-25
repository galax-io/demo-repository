package org.galaxio.performance.demo.showcase.cases

import io.gatling.core.session.Session

object OrderPayload {

  def json(session: Session): String = {
    val orderId  = session("orderId").as[String]
    val sku      = session("sku").as[String]
    val quantity = session("quantity").as[Int]
    s"""{"orderId":"$orderId","sku":"$sku","quantity":$quantity}"""
  }
}
