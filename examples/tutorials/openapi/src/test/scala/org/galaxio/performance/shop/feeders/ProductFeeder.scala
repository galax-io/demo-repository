package org.galaxio.performance.shop.feeders

import io.gatling.core.Predef._

object ProductFeeder {

  val products = Array(
    Map("query" -> "coffee", "sku" -> "COFFEE-250", "quantity" -> 2),
    Map("query" -> "tea", "sku"    -> "TEA-100", "quantity"    -> 1),
    Map("query" -> "sugar", "sku"  -> "SUGAR-500", "quantity"  -> 3),
  ).circular
}
