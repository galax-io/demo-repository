package org.galaxio.performance.shop.feeders

import io.gatling.core.feeder.Feeder
import org.galaxio.gatling.feeders.faker.Predef._
import org.galaxio.gatling.feeders.faker._

object ProductFeeder {

  private val catalog: Seq[Map[String, Any]] = Seq(
    Map("query" -> "coffee", "sku" -> "COFFEE-250"),
    Map("query" -> "tea", "sku"    -> "TEA-100"),
    Map("query" -> "sugar", "sku"  -> "SUGAR-500"),
  )

  val products: Feeder[Any] = GeneratedFeeder
    .records(Faker.oneOf(catalog))
    .withGenerated("quantity", Faker.number.int(1, 5))
}
