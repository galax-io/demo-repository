package org.galaxio.performance.limit.feeders

import io.gatling.core.feeder.Feeder
import org.galaxio.gatling.feeders.faker.Predef._
import org.galaxio.gatling.feeders.faker._

object ProductFeeder {
  val products: Feeder[Any] = GeneratedFeeder(
    "productId" -> Faker.number.int(1, 1000),
  )
}
