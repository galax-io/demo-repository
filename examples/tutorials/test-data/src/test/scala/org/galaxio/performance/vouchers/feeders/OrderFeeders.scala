package org.galaxio.performance.vouchers.feeders

import io.gatling.core.Predef._
import io.gatling.core.feeder.{Feeder, FeederBuilder}
import org.galaxio.gatling.feeders.faker.Predef._
import org.galaxio.gatling.feeders.faker._

object OrderFeeders {
  val orders: Feeder[Any] = GeneratedFeeder(
    "orderId" -> Faker.uuid.string,
    "amount"  -> Faker.finance.amount(BigDecimal(10), BigDecimal(500)),
  )

  val customers: FeederBuilder = csv("data/customers.csv").circular
}
