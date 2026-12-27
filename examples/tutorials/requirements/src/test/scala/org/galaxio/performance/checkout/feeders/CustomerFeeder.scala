package org.galaxio.performance.checkout.feeders

import io.gatling.core.feeder.Feeder
import org.galaxio.gatling.feeders.faker.Predef._
import org.galaxio.gatling.feeders.faker._

object CustomerFeeder {

  val customers: Feeder[Any] = GeneratedFeeder(
    "orderId"  -> Faker.uuid.string,
    "sku"      -> Faker.commerce.sku("sku"),
    "fullName" -> Faker.person.fullName(),
    "email"    -> Faker.internet.email(),
    "amount"   -> Faker.finance.amount(BigDecimal(10), BigDecimal(500)),
  )
}
