package org.galaxio.performance.demo.showcase.feeders

import io.gatling.core.feeder.Feeder
import org.galaxio.gatling.feeders.faker.Predef._
import org.galaxio.gatling.feeders.faker._

object OrderFeeder {

  // Uses Picatinny's GeneratedFeeder and Faker instead of deprecated Random*Feeder helpers or ad-hoc RNG code.
  // Each generated orderId is unique (UUID) so it works safely as a JDBC primary key, Kafka key, and AMQP messageId.
  val orders: Feeder[Any] = GeneratedFeeder(
    "orderId"    -> Faker.uuid.string,
    "customerId" -> Faker.uuid.string.map(id => s"customer-$id"),
    "sku"        -> Faker.commerce.sku("sku"),
    "quantity"   -> Faker.number.int(1, 3),
  )
}
